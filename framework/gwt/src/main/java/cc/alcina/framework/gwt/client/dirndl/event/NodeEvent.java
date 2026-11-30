package cc.alcina.framework.gwt.client.dirndl.event;

import java.lang.annotation.Annotation;

import com.google.gwt.dom.client.DomRect;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.event.dom.client.DomEvent;
import com.google.gwt.event.dom.client.HasNativeEvent;
import com.google.gwt.event.shared.EventHandler;
import com.google.gwt.event.shared.GwtEvent;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.context.LooseContext;
import cc.alcina.framework.common.client.logic.reflection.Registration;
import cc.alcina.framework.common.client.logic.reflection.reachability.Reflected;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.FormatBuilder;
import cc.alcina.framework.gwt.client.dirndl.layout.DirectedLayout.Node;
import cc.alcina.framework.gwt.client.dirndl.model.Model;
import cc.alcina.framework.gwt.client.dirndl.model.StreamBinding;

/**
 * <p>
 * See dirndl-events.md in this folder for the Dirndl event system overview
 *
 * @formatter:on
 *
 */
@Reflected
@Registration(NodeEvent.class)
public abstract class NodeEvent<H extends NodeEvent.Handler>
		extends GwtEvent<H> {
	public interface BindingLocation {
		<E extends NodeEvent> StreamBinding<E> on(Class<E> nodeEventClass);
	}

	//
	public static class Context {
		/**
		 * Utility methods for the event
		 */
		public class Util {
			/**
			 * Should only be called if its known that the NodeEvent was caused
			 * by a NativeEvent
			 * 
			 * @return true if a modifier key is being held down
			 */
			public boolean hasKeyboardModifier() {
				NativeEvent nativeEvent = ((DomEvent) getOriginatingGwtEvent())
						.getNativeEvent();
				return nativeEvent.getShiftKey() || nativeEvent.getCtrlKey()
						|| nativeEvent.getMetaKey() || nativeEvent.getAltKey();
			}
		}

		public static LooseContext.Key<?> CONTEXT_ALLOW_NULL_NODE = LooseContext
				.key(Context.class, "CONTEXT_ALLOW_NULL_NODE");

		public static Context fromContext(Context previous, Node node) {
			Context context = new Context(node == null ? previous.node : node);
			context.previous = previous;
			return context;
		}

		public static Context fromEvent(GwtEvent event, Node node) {
			Context context = new Context(node);
			if (event instanceof NodeEvent
					&& ((NodeEvent) event).context != null) {
				context.previous = ((NodeEvent) event).context;
			} else {
				context.gwtEvent = event;
			}
			return context;
		}

		public static Context fromNode(Node node) {
			Context context = new Context(node);
			return context;
		}

		private Context previous;

		public final Node node;

		private NodeEvent nodeEvent;

		private GwtEvent gwtEvent;

		Node reemission;

		public Context(Node node) {
			this.node = node;
			Preconditions.checkArgument(
					node != null || CONTEXT_ALLOW_NULL_NODE.is());
		}

		public Util util() {
			return new Util();
		}

		public <A extends Annotation> A annotation(Class<A> clazz) {
			return node.annotation(clazz);
		}

		/*
		 * Mark the event causing this one as not handled - which causes it to
		 * fire on ancestor handlers
		 */
		public void bubble() {
			if (!(getNodeEvent() instanceof ModelEvent)) {
				throw new IllegalArgumentException(
						"Dom events bubble via DOM bubbling, and are not stopped at the first handler. Remove this bubble!");
			}
			((ModelEvent) getPrevious().getNodeEvent()).setHandled(false);
		}

		public void dispatch(Class<? extends ModelEvent> modelEventClass,
				Object model) {
			ModelEvent.dispatch(this, modelEventClass, model);
		}

		public GwtEvent getGwtEvent() {
			return gwtEvent;
		}

		public NodeEvent getNodeEvent() {
			return nodeEvent;
		}

		public GwtEvent getOriginatingGwtEvent() {
			return getOriginatingContext().gwtEvent;
		}

		public Context getOriginatingContext() {
			Context cursor = this;
			while (cursor.previous != null) {
				cursor = cursor.previous;
			}
			return cursor;
		}

		public NativeEvent getOriginatingNativeEvent() {
			return ((HasNativeEvent) getOriginatingGwtEvent()).getNativeEvent();
		}

		/**
		 * A dispatched event (dispatched to a model) is a copy of the bubbling
		 * event, so the first call to getPrevious() within a handler will
		 * return that bubbling event. Subsequent calls will return the prior
		 * event(s) causal events
		 */
		public Context getPrevious() {
			return previous;
		}

		public <E extends NodeEvent> E getPreviousEvent(Class<E> eventClass) {
			Context cursor = this;
			while (cursor != null) {
				if (eventClass == cursor.nodeEvent.getClass()) {
					return (E) cursor.getNodeEvent();
				}
				cursor = cursor.getPrevious();
			}
			return null;
		}

		public boolean hasPrevious(Class<? extends NodeEvent> eventClass) {
			return getPreviousEvent(eventClass) != null;
		}

		public void setNodeEvent(NodeEvent nodeEvent) {
			Preconditions.checkState(this.nodeEvent == null);
			this.nodeEvent = nodeEvent;
			nodeEvent.context = this;
		}

		void reemit() {
			Context newContext = fromContext(this, node);
			newContext.reemission = node;
			ModelEvent modelEvent = (ModelEvent) nodeEvent;
			newContext.dispatch(modelEvent.getClass(), modelEvent.getModel());
		}

		@Override
		public String toString() {
			Object event = gwtEvent != null ? gwtEvent : nodeEvent;
			return Ax.format("%s :: %s", event, node);
		}

		public String toHistoryString() {
			FormatBuilder format = new FormatBuilder();
			Context cursor = this;
			while (cursor != null) {
				format.appendIfBuilderNonEmpty(" => ");
				format.line(cursor);
				cursor = cursor.previous;
			}
			return format.toString();
		}

		public DomRect getBoundingClientRect() {
			return getOriginatingNativeEvent().getEventTarget().asElement()
					.getBoundingClientRect();
		}
	}

	// Omit from Event binding
	public interface DirectlyInvoked {
	}

	/**
	 * Subtypes handle events via on[hanslermethod] overrides
	 */
	public interface Handler extends EventHandler {
	}

	/**
	 * Subtypes handle events via on([eventclass]) in their constructor
	 */
	public interface TypeBinding extends Handler {
	}

	public static class Type<H extends EventHandler> extends GwtEvent.Type<H> {
		private Class<H> handlerClass;

		public Type(Class<H> handlerClass) {
			super();
			this.handlerClass = handlerClass;
		}

		public Class<H> getHandlerClass() {
			return this.handlerClass;
		}
	}

	// Marker interface - otherwise a Registry-supplied DomBinding is expected
	public interface WithoutDomBinding {
	}

	private Context context;

	protected Object model;

	@Override
	public NodeEvent clone() {
		return (NodeEvent) Reflections.newInstance(getClass());
	}

	@Override
	public abstract void dispatch(H handler);

	@Override
	public final Type<H> getAssociatedType() {
		throw new UnsupportedOperationException();
	}

	public Context getContext() {
		return this.context;
	}

	/*
	 * If a subclass overrides this, it must also have a no-args constructor
	 */
	public Class<H> getHandlerClass() {
		return Reflections.at(getClass()).firstGenericBound();
	}

	// special case when re-emitting an event from its handler - marks the event
	// as reemitted (from the node) so as to not loop
	public void reemit() {
		context.reemit();
	}

	public <O extends ModelEvent> void reemitAs(Model from,
			Class<O> eventClass) {
		reemitAs(from, eventClass, null);
	}

	public <O extends ModelEvent> void reemitAs(Model from, Class<O> eventClass,
			Object eventModel) {
		Node node = from.provideNode();
		NodeEvent.Context.fromEvent(this, node).dispatch(eventClass,
				eventModel);
	}

	public void setContext(Context context) {
		this.context = context;
	}

	public void setModel(Object model) {
		this.model = model;
	}

	public Model sourceModel() {
		return context.getPrevious().node.getModel();
	}

	public Model firingModel() {
		return context.node.getModel();
	}

	@Override
	public String toString() {
		return Ax.format("%s : %s", getClass().getSimpleName(), model);
	}
}
