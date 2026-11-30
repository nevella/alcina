package cc.alcina.framework.gwt.client.dirndl.model.edit;

import java.util.function.Consumer;

import com.google.gwt.dom.client.DomRect;

import cc.alcina.framework.common.client.reflection.Property;
import cc.alcina.framework.gwt.client.dirndl.annotation.Directed;
import cc.alcina.framework.gwt.client.dirndl.event.LayoutEvents.NodeContext;
import cc.alcina.framework.gwt.client.dirndl.event.ModelEvents;
import cc.alcina.framework.gwt.client.dirndl.event.ModelEvents.Commit;
import cc.alcina.framework.gwt.client.dirndl.event.ValueChange;
import cc.alcina.framework.gwt.client.dirndl.model.Model;
import cc.alcina.framework.gwt.client.dirndl.overlay.Overlay;
import cc.alcina.framework.gwt.client.dirndl.overlay.OverlayPosition;

public class InputDialog {
	public static Attributes attributes() {
		return new Attributes();
	}

	public static class Attributes {
		String heading;

		Consumer<String> onCommit;

		DomRect rect;

		Model model;

		public void show() {
			InputArea inputArea = new InputArea(this);
			Overlay.attributes().dropdown(OverlayPosition.Position.START, rect,
					model, inputArea).create().open();
		}

		public Attributes heading(String heading) {
			this.heading = heading;
			return this;
		}

		public Attributes fromRect(DomRect rect) {
			this.rect = rect;
			return this;
		}

		public Attributes fromModel(Model model) {
			this.model = model;
			return this;
		}

		public Attributes onCommit(Consumer<String> onCommit) {
			this.onCommit = onCommit;
			return this;
		}
	}

	@Directed(tag = "input-string-area")
	static class InputArea extends Model.All
			implements ValueChange.Container, ModelEvents.Commit.Handler {
		@Property.Not
		Attributes attributes;

		InputArea(Attributes attributes) {
			this.attributes = attributes;
			this.heading = attributes.heading;
		}

		@Override
		public void onNodeContext(NodeContext event) {
			event.registerService(StringInput.Service.class,
					new StringInput.Service.True());
		}

		String heading;

		@Directed.Transform(StringInput.To.class)
		@FocusOnBindMarker
		String value = "";

		@Override
		public void onCommit(Commit event) {
			attributes.onCommit.accept(value);
			event.reemitAs(this, ModelEvents.Close.class);
		}
	}
}
