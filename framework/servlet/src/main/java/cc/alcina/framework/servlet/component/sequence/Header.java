package cc.alcina.framework.servlet.component.sequence;

import com.google.gwt.user.client.Window;

import cc.alcina.framework.common.client.domain.search.BindableSearchDefinition;
import cc.alcina.framework.common.client.reflection.Property;
import cc.alcina.framework.common.client.reflection.TypedProperties;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.gwt.client.dirndl.annotation.Directed;
import cc.alcina.framework.gwt.client.dirndl.cmp.help.Help;
import cc.alcina.framework.gwt.client.dirndl.cmp.sequence.Sequence;
import cc.alcina.framework.gwt.client.dirndl.cmp.sequence.SequenceEvents;
import cc.alcina.framework.gwt.client.dirndl.cmp.sequence.SequenceEvents.SequenceChanged;
import cc.alcina.framework.gwt.client.dirndl.cmp.sequence.SequencePlace;
import cc.alcina.framework.gwt.client.dirndl.cmp.sequence.SequenceSearchDefinitionAspect;
import cc.alcina.framework.gwt.client.dirndl.event.LayoutEvents.NodeContext;
import cc.alcina.framework.gwt.client.dirndl.layout.ModelTransform;
import cc.alcina.framework.gwt.client.dirndl.model.Link;
import cc.alcina.framework.gwt.client.dirndl.model.Model;
import cc.alcina.framework.gwt.client.dirndl.model.search.SearchDefinitionEditor;
import cc.alcina.framework.gwt.client.dirndl.model.search.SearchDefinitionEditor.Submit;

@TypedProperties
class Header extends Model.All {
	PackageProperties._Header.InstanceProperties properties() {
		return PackageProperties.header.instance(this);
	}

	@TypedProperties
	static class Left extends Model.All {
		PackageProperties._Header_Left.InstanceProperties properties() {
			return PackageProperties.header_left.instance(this);
		}

		@Directed.Transform(NameTransform.class)
		String name;

		static class NameTransform implements ModelTransform<String, Link> {
			@Override
			public Link apply(String t) {
				return new Link().withHref(Window.Location.getPath())
						.withText(t).withClassName("name");
			}
		}

		String filter;

		String highlight;

		Left(Header header) {
			Page page = header.page;
			from(page.ui.settings.properties().sequenceKey())
					.map(key -> Ax.format("Sequence: %s", key))
					.to(properties().name()).oneWay();
			from(page.ui.subtypeProperties().place())
					.map(place -> Ax.isBlank(place.filter) ? ""
							: Ax.format("Filter: '%s'", place.filter))
					.to(properties().filter()).oneWay();
			from(page.ui.subtypeProperties().place())
					.map(place -> Ax.isBlank(place.highlight) ? ""
							: Ax.format("Highlight: '%s' [%s/%s]",
									place.highlight,
									Math.max(0, place.highlightIdx),
									page.sequenceArea
											.getHighlightMatchesCount()))
					.to(properties().highlight()).oneWay();
		}
	}

	@TypedProperties
	class Mid extends Model.All {
		AppSuggestorSequence suggestor;

		Mid() {
			suggestor = new AppSuggestorSequence();
		}
	}

	class Right extends Model.All {
		Help.HeaderButton helpButton = new Help.HeaderButton();

		Dotburger dotburger = new Dotburger();
	}

	Left left;

	Mid mid;

	Right right;

	Search search;

	@TypedProperties
	class Search extends Model.All
			implements SequenceEvents.SequenceChanged.Handler,
			SearchDefinitionEditor.Submit.Handler {
		void updateSearchDefinitionFromPlace(SequencePlace place) {
			if (place.search != null) {
				properties().searchDefinition().set(place.search);
			}
		}

		PackageProperties._Header_Search.InstanceProperties properties() {
			return PackageProperties.header_search.instance(this);
		}

		Search() {
			from(page.ui.subtypeProperties().place())
					.accept(this::updateSearchDefinitionFromPlace);
		}

		@Directed.Transform(
			value = SearchDefinitionEditor.class,
			transformsNull = false)
		BindableSearchDefinition searchDefinition;

		@Override
		public void onSequenceChanged(SequenceChanged event) {
			Sequence sequence = event.getModel();
			if (sequence == null) {
				properties().searchDefinition().set(null);
				return;
			}
			if (sequence instanceof Sequence.Blank
					&& this.searchDefinition != null) {
				// out-of-order init
				return;
			}
			if (searchDefinition != null
					&& ((SequenceSearchDefinitionAspect) searchDefinition)
							.sequenceClass() != sequence.getClass()) {
				properties().searchDefinition().set(null);
				return;
			}
			BindableSearchDefinition defaultSearchDefinition = sequence
					.getDefaultSearchDefinition();
			if (defaultSearchDefinition != null) {
				boolean set = searchDefinition == null || searchDefinition
						.getClass() != defaultSearchDefinition.getClass();
				if (set) {
					properties().searchDefinition()
							.set(defaultSearchDefinition);
				}
			}
		}

		@Override
		public void onSubmit(Submit event) {
			SequencePlace place = page.ui.subtypeProperties().place().get()
					.copy();
			place.search = event.getModel();
			place.go();
		}
	}

	@Property.Not
	Page page;

	Header(Page page) {
		this.page = page;
		mid = new Mid();
		right = new Right();
		search = new Search();
	}

	@Override
	public void onNodeContext(NodeContext event) {
		from(page.sequenceArea.properties().sequence()).nonNull().value(this)
				.map(Left::new).to(properties().left()).oneWay();
	}
}