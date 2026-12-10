package cc.alcina.framework.gwt.client.dirndl.layout;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Date;
import java.util.List;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.csobjects.Bindable;
import cc.alcina.framework.common.client.logic.domain.HasValue;
import cc.alcina.framework.common.client.logic.reflection.Display;
import cc.alcina.framework.common.client.logic.reflection.reachability.ClientVisible;
import cc.alcina.framework.common.client.reflection.TypedProperties;
import cc.alcina.framework.common.client.serializer.ReflectiveSerializer;
import cc.alcina.framework.common.client.serializer.TypeSerialization;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.CommonUtils;
import cc.alcina.framework.gwt.client.dirndl.annotation.Binding;
import cc.alcina.framework.gwt.client.dirndl.annotation.Binding.Type;
import cc.alcina.framework.gwt.client.dirndl.annotation.Directed;
import cc.alcina.framework.gwt.client.dirndl.event.DomEvents;
import cc.alcina.framework.gwt.client.dirndl.event.DomEvents.Click;
import cc.alcina.framework.gwt.client.dirndl.event.ModelEvents;
import cc.alcina.framework.gwt.client.dirndl.layout.LeafRenderer.HasDisplayNameRenderer;
import cc.alcina.framework.gwt.client.dirndl.layout.ModelTransform.AbstractContextSensitiveModelTransform;
import cc.alcina.framework.gwt.client.dirndl.model.Heading;
import cc.alcina.framework.gwt.client.dirndl.model.Model;
import cc.alcina.framework.gwt.client.dirndl.model.TitleAttribute;
import cc.alcina.framework.gwt.client.gwittir.validator.ShortIso8601DateValidator;
import cc.alcina.framework.gwt.client.logic.reflection.Validator;

// LeafModel itself is just a naming container
public interface LeafModel {
	@Directed(tag = "div")
	public static class HtmlBlock extends Model implements HasValue<String> {
		public static class To implements ModelTransform<String, HtmlBlock> {
			@Override
			public HtmlBlock apply(String t) {
				return new HtmlBlock(t);
			}
		}

		public String value;

		public HtmlBlock() {
		}

		public HtmlBlock(String html) {
			setValue(html);
		}

		public HtmlBlock(String template, Object... args) {
			this(Ax.format(template, args));
		}

		@Override
		@Binding(type = Type.INNER_HTML)
		public String getValue() {
			return value;
		}

		@Override
		public void setValue(String value) {
			set("value", this.value, value, () -> this.value = value);
		}
	}

	/*
	 * A null tag is permitted (see HasTag)
	 */
	@Directed
	public static class TagMarkup extends Model.Fields implements HasTag {
		@Binding(type = Type.INNER_HTML)
		public String markup;

		String tag;

		public TagMarkup() {
		}

		public TagMarkup(String tag, String markup) {
			Preconditions.checkArgument(
					tag == null || tag.matches("[a-zA-Z\\-0-9_]+"));
			this.tag = tag;
			this.markup = markup;
		}

		@Override
		public String provideTag() {
			return tag;
		}
	}

	public static class Svg extends Model.Fields {
		@Binding(type = Type.PROPERTY, to = "viewBox")
		String viewBox;

		@Binding(type = Type.INNER_HTML)
		String markup;

		public Svg() {
		}

		public Svg(String viewBox, String markup) {
			this.viewBox = viewBox;
			this.markup = markup;
		}
	}

	public static class Img extends Model {
		private String src;

		public Img() {
		}

		public Img(String src) {
			this.src = src;
		}

		@Binding(type = Type.PROPERTY)
		public String getSrc() {
			return this.src;
		}

		public void setSrc(String src) {
			String old_src = this.src;
			this.src = src;
			propertyChangeSupport().firePropertyChange("src", old_src, src);
		}
	}

	public static class StringListModel extends Model {
		private List<String> strings;

		public StringListModel() {
		}

		public StringListModel(List<String> strings) {
			this.strings = strings;
		}

		@Directed
		public List<String> getString() {
			return this.strings;
		}

		public void setList(List<String> strings) {
			this.strings = strings;
		}
	}

	@TypeSerialization(reflectiveSerializable = false)
	public static class Pair extends Model.All {
		public Object left;

		public Object right;

		public Pair() {
		}

		public Pair(Object left, Object right) {
			this.left = left;
			this.right = right;
		}
	}

	@Directed(
		bindings = @Binding(from = "className", type = Type.CLASS_PROPERTY))
	public static class TagClass extends Model implements HasTag {
		private String className;

		private String tag;

		private Object model;

		public TagClass() {
		}

		public TagClass(String tag, String className) {
			this.tag = tag;
			this.className = className;
		}

		@Directed
		@ReflectiveSerializer.Checks(ignore = true)
		public Object getModel() {
			return model;
		}

		public void setModel(Object model) {
			this.model = model;
		}

		public String getClassName() {
			return this.className;
		}

		public String getTag() {
			return this.tag;
		}

		@Override
		public String provideTag() {
			return getTag();
		}

		public void setClassName(String className) {
			this.className = className;
		}

		public void setTag(String tag) {
			this.tag = tag;
		}
	}

	/**
	 * An utterly simple dialog
	 */
	@Directed
	public static class PreText extends Model.All {
		class Inner extends Model.All {
			@Binding(type = Type.INNER_TEXT)
			final String text;

			Inner(String text) {
				this.text = text;
			}
		}

		Heading heading;

		Inner inner;

		public PreText(String caption, String text) {
			heading = new Heading(caption);
			this.inner = new Inner(text);
		}
	}

	@Directed(renderer = LeafRenderer.TextNode.class)
	public static class TextNode extends Model {
		public static class To implements ModelTransform<String, TextNode> {
			@Override
			public TextNode apply(String t) {
				return new TextNode(t);
			}
		}

		private String value;

		public TextNode() {
		}

		public TextNode(String value) {
			this.value = value;
		}

		@Binding(type = Type.INNER_TEXT)
		public String getValue() {
			return this.value;
		}

		public void setValue(String value) {
			set("value", this.value, value, () -> this.value = value);
		}
	}

	@Directed(renderer = LeafRenderer.Text.class)
	public static class Text extends Model {
		String text;

		public Text() {
		}

		public Text(String text) {
			this.text = text;
		}

		/*
		 * used by the renderer
		 */
		@Override
		public String toString() {
			return text;
		}
	}

	@Directed(renderer = LeafRenderer.Text.class)
	public static class ToString extends Model {
		public static class To implements ModelTransform<Object, ToString> {
			@Override
			public ToString apply(Object model) {
				return new ToString(model);
			}
		}

		String text;

		public ToString() {
		}

		public ToString(Object model) {
			this.text = CommonUtils.nullSafeToString(model);
		}

		/*
		 * used by the renderer
		 */
		@Override
		public String toString() {
			return text;
		}
	}

	@Directed
	public static class TagText extends Model.Fields implements HasTag {
		@ClientVisible
		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.METHOD, ElementType.FIELD })
		public @interface Tag {
			String value();
		}

		public static class To extends
				AbstractContextSensitiveModelTransform<String, TagText> {
			@Override
			public TagText apply(String text) {
				Tag tag = node.annotation(Tag.class);
				return new TagText(tag.value(), text);
			}
		}

		@Binding(type = Type.INNER_TEXT)
		public final String text;

		public final String tag;

		@Binding(type = Type.PROPERTY)
		public String title;

		public TagText(String tag, String text) {
			this(tag, text, null);
		}

		public TagText(String tag, String text, String title) {
			this.tag = tag;
			this.text = text;
			this.title = title;
		}

		@Override
		public String provideTag() {
			return tag;
		}
	}

	@Directed
	public static class TextTitle extends Model.Fields {
		public static class To implements ModelTransform<Object, TextTitle> {
			@Override
			public TextTitle apply(Object t) {
				String text = CommonUtils.nullSafeToString(t);
				return new TextTitle(text, text);
			}
		}

		public static class WithTitleAttribute extends
				AbstractContextSensitiveModelTransform<Object, TextTitle> {
			@Override
			public TextTitle apply(Object t) {
				String text = CommonUtils.nullSafeToString(t);
				String hint = node.annotation(TitleAttribute.class).value();
				return new TextTitle(text, hint);
			}
		}

		@Binding(type = Type.INNER_TEXT)
		public final String text;

		@Binding(type = Type.PROPERTY)
		public String title;

		public TextTitle(String text) {
			this(text, text);
		}

		public TextTitle(String text, String title) {
			this.text = text;
			this.title = title;
		}
	}

	/*
	 * Simple fixed-width *without* sass/classnames - for use when the code
	 * can't easily manipulate the sass (sequence browser detail, e.g.)
	 */
	@Directed(tag = "div")
	@TypeSerialization(flatSerializable = false, reflectiveSerializable = false)
	public static class DivLabel extends Model.Fields {
		@Directed(
			tag = "span",
			bindings = @Binding(
				to = "style",
				type = Type.PROPERTY,
				literal = "display: inline-block; width: 15em"))
		public String label;

		@Directed(
			tag = "span",
			bindings = @Binding(
				to = "style",
				type = Type.PROPERTY,
				literal = "display: inline-block; width: 15em"))
		@Directed
		public Object model;

		public DivLabel(String label, Object model) {
			this.label = label;
			this.model = model;
		}
	}

	@Directed
	public static class Button extends Model.Fields {
		public static class To<T> implements ModelTransform<T, Button> {
			@Override
			public Button apply(T t) {
				Button button = new Button();
				button.text = new HasDisplayNameRenderer().getModelText(t);
				return button;
			}
		}

		@Binding(type = Type.PROPERTY)
		public String title;

		@Binding(type = Type.CLASS_PROPERTY)
		public String className;

		@Binding(type = Type.PROPERTY)
		public String type = "button";

		@Binding(type = Type.INNER_TEXT)
		public String text;

		public Button() {
		}

		public Button(String text) {
			this.text = text;
		}
	}

	public static class EditableDateModel extends Bindable.Fields.All {
		@Display
		@Validator(ShortIso8601DateValidator.class)
		public Date date;

		public EditableDateModel() {
		}

		public EditableDateModel(Date date) {
			this.date = date;
		}
	}

	@TypedProperties
	@TypeSerialization(reflectiveSerializable = false)
	public static class Toggle extends Model.All
			implements DomEvents.Click.Handler {
		@Binding(type = Type.CSS_CLASS)
		public boolean selected;

		public Object model;

		public Toggle(Object model) {
			this.model = model;
		}

		public PackageProperties._LeafModel_Toggle.InstanceProperties
				properties() {
			return PackageProperties.leafModel_toggle.instance(this);
		}

		public void setSelected(boolean selected) {
			set("selected", this.selected, selected,
					() -> this.selected = selected);
		}

		@Override
		public void onClick(Click event) {
			properties().selected().set(!selected);
			event.reemitAs(this, ModelEvents.Toggle.class);
		}
	}

	@TypeSerialization(reflectiveSerializable = false)
	public static class ToggleDown extends Model.All {
		public static Toggle of(Object model) {
			ToggleDown body = new ToggleDown();
			body.model = model;
			return new Toggle(body);
		}

		public Object model;

		public Svg chevron = new Svg("0 0 24 24",
				"<polyline points=\"6 9 12 15 18 9\"></polyline>");
	}

	public static class LabelText extends Model.All
			implements Directed.NonClassTag {
		public static class To extends
				AbstractContextSensitiveModelTransform<String, LabelText> {
			@Override
			public LabelText apply(String text) {
				String label = node.annotationLocation.property.name();
				return new LabelText(CommonUtils.deInfix(label), text);
			}
		}

		public String label;

		public String text;

		public LabelText(String label, String text) {
			this.label = label;
			this.text = text;
		}
	}

	public static class ListArea extends Model.All {
		public List<? extends Model> list;

		public ListArea(List<? extends Model> list) {
			this.list = list;
		}
	}
}
