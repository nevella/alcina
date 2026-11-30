package cc.alcina.framework.gwt.client.dirndl.model.fragment;

import cc.alcina.framework.common.client.logic.reflection.reachability.Reflected;
import cc.alcina.framework.common.client.logic.reflection.resolution.AnnotationLocation;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.common.client.util.Al;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.NestedName;
import cc.alcina.framework.gwt.client.dirndl.annotation.Directed;
import cc.alcina.framework.gwt.client.dirndl.layout.DirectedLayout;
import cc.alcina.framework.gwt.client.dirndl.layout.DirectedRenderer;
import cc.alcina.framework.gwt.client.dirndl.model.Model;
import cc.alcina.framework.gwt.client.dirndl.model.fragment.doc.FragmentDocumentNode.Mapping;
import cc.alcina.framework.gwt.client.dirndl.model.fragment.doc.FragmentDocumentRoot;
import cc.alcina.framework.gwtpeer.client.dom.DomNode;
import cc.alcina.framework.gwtpeer.client.dom.DomNode.TypeTag;
import cc.alcina.framework.gwtpeer.client.dom.DomNode.TypeTagClassName;
import cc.alcina.framework.gwtpeer.client.dom.DomNodeType;

/**
 * Transforms a dom node (including attr/text) to a model
 *
 *
 *
 */
@Reflected
public interface NodeTransformer {
	boolean appliesTo(DomNode node);

	/**
	 * Transform the dom node to a directed layout model node (via model
	 * creation)
	 */
	void apply(DirectedLayout.Node parentNode);

	default NodeTransformer createChildTransformer(DomNode domNode) {
		return provider().createNodeTransformer(domNode);
	}

	Class<? extends FragmentNode> getFragmentNodeType();

	DirectedLayout.Node getLayoutNode();

	Model getModel();

	default Provider provider() {
		return (Provider) getLayoutNode().getResolver();
	}

	void refreshBindings();

	void setFragmentModel(FragmentModel fragmentModel);

	void setFragmentNodeType(Class<? extends FragmentNode> fragmentNodeType);

	void setLayoutNode(DirectedLayout.Node node);

	void setNode(DomNode node);

	/*
	 * return the node tag + specific classname that this transformer matches
	 * (priority: 0)
	 */
	default DomNode.TypeTagClassName getTypeTagClassName() {
		return null;
	}

	/*
	 * return the node tag that this transformer matches, irrespective of
	 * classname (priority: 1)
	 */
	default DomNode.TypeTag getTypeTag() {
		return null;
	}

	/*
	 * return the node type that this transformer matches (priority: 2)
	 */
	DomNodeType getType();

	public abstract static class AbstractNodeTransformer
			implements NodeTransformer {
		protected DirectedLayout.Node layoutNode;

		protected Class<? extends FragmentNode> fragmentNodeType;

		protected DomNode node;

		protected FragmentModel fragmentModel;

		@Override
		public void apply(DirectedLayout.Node parentNode) {
			throw new UnsupportedOperationException();
		}

		@Override
		public Class<? extends FragmentNode> getFragmentNodeType() {
			return fragmentNodeType;
		}

		@Override
		public DirectedLayout.Node getLayoutNode() {
			return this.layoutNode;
		}

		@Override
		public Model getModel() {
			return layoutNode.getModel();
		}

		@Override
		public void refreshBindings() {
			layoutNode.applyReverseBindings();
		}

		@Override
		public void setFragmentModel(FragmentModel fragmentModel) {
			this.fragmentModel = fragmentModel;
		}

		@Override
		public void setFragmentNodeType(
				Class<? extends FragmentNode> fragmentNodeType) {
			this.fragmentNodeType = fragmentNodeType;
		}

		@Override
		public void setLayoutNode(DirectedLayout.Node layoutNode) {
			this.layoutNode = layoutNode;
		}

		@Override
		public void setNode(DomNode node) {
			this.node = node;
		}
	}

	/**
	 * Use directed annotations to reverse transform
	 */
	public static class DirectedTransformer extends AbstractNodeTransformer {
		@Override
		public boolean appliesTo(DomNode node) {
			DomNodeType domNodeType = node.getDomNodeType();
			Directed directed = getDirected();
			if (domNodeType != DomNodeType.ELEMENT) {
				return Reflections.at(directed.renderer()).templateInstance()
						.rendersAsType() == domNodeType;
			}
			String tagName = Ax.blankTo(directed.tag(),
					DirectedRenderer.tagName(fragmentNodeType));
			if (node.tagAndClassIs(tagName, directed.className())) {
				return true;
			}
			if (node.tagIs(tagName) && directed.className().isEmpty()) {
				return true;
			}
			return false;
		}

		@Override
		public TypeTagClassName getTypeTagClassName() {
			Directed directed = getDirected();
			String nodeClassname = directed.className();
			if (Ax.isBlank(nodeClassname)) {
				return null;
			}
			DomNodeType rendersAsType = Reflections.at(directed.renderer())
					.templateInstance().rendersAsType();
			String nodeName = Ax.blankTo(directed.tag(),
					DirectedRenderer.tagName(fragmentNodeType));
			return new TypeTagClassName(rendersAsType, nodeName, nodeClassname);
		}

		@Override
		public TypeTag getTypeTag() {
			Directed directed = getDirected();
			String nodeClassname = directed.className();
			if (Ax.notBlank(nodeClassname)) {
				return null;
			}
			DomNodeType rendersAsType = Reflections.at(directed.renderer())
					.templateInstance().rendersAsType();
			String nodeName = Ax.blankTo(directed.tag(),
					DirectedRenderer.tagName(fragmentNodeType));
			return new TypeTag(rendersAsType, nodeName);
		}

		@Override
		public void apply(DirectedLayout.Node parentNode) {
			Model model = (Model) Reflections.newInstance(fragmentNodeType);
			if (model instanceof FragmentDocumentRoot) {
				FragmentDocumentRoot fdModel = (FragmentDocumentRoot) model;
				Object parentModel = parentNode.getModel();
				if (parentModel instanceof FragmentModel.Has) {
					FragmentModel fragmentModel = ((FragmentModel.Has) parentModel)
							.provideFragmentModel();
					fdModel.setFragmentModel(fragmentModel);
				} else if (parentModel instanceof FragmentNode) {
					FragmentNode fragmentNode = (FragmentNode) parentModel;
					fdModel.setFragmentModel(fragmentNode.fragmentModel);
				} else {
					int debug = 3;
				}
			}
			setLayoutNode(
					parentNode.insertFragmentChild(model, node.w3cNode()));
		}

		@Override
		public DomNodeType getType() {
			return null;
		}

		Directed directed = null;

		protected Directed getDirected() {
			if (directed == null) {
				AnnotationLocation annotationLocation = new AnnotationLocation(
						fragmentNodeType, null,
						fragmentModel.provideResolver());
				if (Al.isClient()) {
					// #fixme #dirndl #fragmentdoc - use a resolver, as per
					// server
					Mapping mapping = annotationLocation
							.getAnnotation(Mapping.class);
					if (mapping != null) {
						directed = mapping.directed();
					}
				}
				if (directed == null) {
					directed = annotationLocation.getAnnotation(Directed.class);
				}
			}
			return directed;
		}

		@Override
		public String toString() {
			Directed directed = getDirected();
			String classNameSuffix = Ax.isBlank(directed.className()) ? ""
					: Ax.format(" class=\"%s\"", directed.className());
			return Ax.format("Directed %s :: matches <%s%s>",
					NestedName.get(fragmentNodeType), directed.tag(),
					classNameSuffix);
		}
	}

	/**
	 * The root of a FragmentModel (Node is already determined)
	 */
	public static class FragmentRootTransformer extends DirectedTransformer {
		public FragmentRootTransformer(DirectedLayout.Node layoutNode) {
			super();
			setNode(layoutNode.getRendered().asDomNode());
			setLayoutNode(layoutNode);
		}

		@Override
		public boolean appliesTo(DomNode node) {
			throw new UnsupportedOperationException();
		}

		@Override
		public TypeTagClassName getTypeTagClassName() {
			throw new UnsupportedOperationException();
		}

		@Override
		public void refreshBindings() {
			// NOOP (fragment root does not bind via mutations)
		}
	}

	/**
	 * Default, catchall comment transform (to a GenericDomModel)
	 */
	public static class GenericComment extends AbstractNodeTransformer {
		@Override
		public boolean appliesTo(DomNode node) {
			return node.isComment();
		}

		@Override
		public void apply(DirectedLayout.Node parentNode) {
			FragmentNode.GenericComment model = new FragmentNode.GenericComment();
			setLayoutNode(
					parentNode.insertFragmentChild(model, node.w3cNode()));
		}

		@Override
		public DomNodeType getType() {
			return DomNodeType.COMMENT;
		}
	}

	/**
	 * Default, catchall element transform (to a GenericDomModel)
	 */
	public static class GenericElementTransformer
			extends AbstractNodeTransformer {
		@Override
		public boolean appliesTo(DomNode node) {
			return node.isElement();
		}

		@Override
		public void apply(DirectedLayout.Node parentNode) {
			GenericElement model = new GenericElement();
			model.tag = node.w3cElement().getTagName();
			setLayoutNode(
					parentNode.insertFragmentChild(model, node.w3cNode()));
		}

		@Override
		public DomNodeType getType() {
			return DomNodeType.ELEMENT;
		}
	}

	/**
	 * Default, catchall pi transform
	 */
	public static class GenericProcessingInstruction
			extends AbstractNodeTransformer {
		@Override
		public boolean appliesTo(DomNode node) {
			return node.isProcessingInstruction();
		}

		@Override
		public void apply(DirectedLayout.Node parentNode) {
			FragmentNode.GenericProcessingInstruction model = new FragmentNode.GenericProcessingInstruction();
			setLayoutNode(
					parentNode.insertFragmentChild(model, node.w3cNode()));
		}

		@Override
		public DomNodeType getType() {
			return DomNodeType.PROCESSING_INSTRUCTION;
		}
	}

	public interface Provider {
		NodeTransformer createNodeTransformer(DomNode domNode);
	}

	/**
	 * Models a w3c text node
	 */
	public static class Text extends AbstractNodeTransformer {
		@Override
		public boolean appliesTo(DomNode node) {
			return node.isText();
		}

		@Override
		public void apply(DirectedLayout.Node parentNode) {
			Model model = new TextNode();
			setLayoutNode(
					parentNode.insertFragmentChild(model, node.w3cNode()));
		}

		@Override
		public DomNodeType getType() {
			return DomNodeType.TEXT;
		}
	}
}
