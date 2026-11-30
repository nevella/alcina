package cc.alcina.framework.gwt.client.dirndl.cmp.sequence;

import java.util.ArrayList;
import java.util.List;

import cc.alcina.framework.common.client.csobjects.Bindable;
import cc.alcina.framework.common.client.domain.search.BindableSearchDefinition;
import cc.alcina.framework.common.client.logic.reflection.Registration;
import cc.alcina.framework.common.client.logic.reflection.reachability.Reflected;
import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.process.GlobalObservable;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.common.client.serializer.TypeSerialization;
import cc.alcina.framework.common.client.service.InstanceOracle.Query;
import cc.alcina.framework.common.client.service.InstanceProvider;
import cc.alcina.framework.common.client.service.InstanceQuery;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.NestedName;
import cc.alcina.framework.gwt.client.dirndl.cmp.sequence.Sequence.Loader.LoaderLocation;
import cc.alcina.framework.gwt.client.dirndl.cmp.sequence.Sequence.Loader.LoaderType;
import cc.alcina.framework.gwt.client.dirndl.layout.LeafModel;
import cc.alcina.framework.gwt.client.dirndl.layout.ModelTransform;
import cc.alcina.framework.gwt.client.dirndl.model.Model;

/**
 * <p>
 * Note that this is not really a totally abstract sequence, it's a sequence
 * _plus_ UI generation support
 * 
 * <p>
 * The two could be teased apart via the registry, but I don't see any
 * application for that (yet)
 * <p>
 * Currently the sequence specifies the sequence elements, and three transforms:
 * element to row, element to detail (properties) and element to detail
 * (additional). It also allows the specification of additional css/sass to
 * support the transform models
 */
@TypeSerialization("sequence.intf")
@Reflected
public interface Sequence<T> {
	List<T> getElements();

	String getName();

	ModelTransform<T, ? extends Model> getRowTransform();

	ModelTransform<T, ? extends Model> getDetailTransform();

	default ModelTransform<T, ? extends Model> getDetailTransformAdditional() {
		return t -> null;
	}

	default Class<? extends Bindable> getRowType() {
		Class<T> elementType = Reflections.at(this).firstGenericBound();
		Model rowType = getRowTransform()
				.apply(Reflections.newInstance(elementType));
		return rowType.getClass();
	}

	default String getCss() {
		return null;
	}

	default BindableSearchDefinition getDefaultSearchDefinition() {
		return null;
	}

	public abstract static class Abstract<T> implements Sequence<T> {
		public List<T> elements;

		public List<T> getElements() {
			return elements;
		}

		public <SQ extends Abstract<T>> SQ withElements(List<T> elements) {
			this.elements = elements;
			return (SQ) this;
		}

		public String name;

		public String getName() {
			return name;
		}

		public abstract static class Passthrough<T> extends Abstract<T> {
			@Override
			public ModelTransform<T, ? extends Model> getRowTransform() {
				return t -> (Model) t;
			}

			@Override
			public ModelTransform<T, ? extends Model> getDetailTransform() {
				return t -> (Model) t;
			}
		}
	}

	public static class Blank extends Abstract<String> {
		@Override
		public ModelTransform<String, ? extends Model> getRowTransform() {
			return new LeafModel.HtmlBlock.To();
		}

		@Override
		public ModelTransform<String, ? extends Model> getDetailTransform() {
			return new LeafModel.HtmlBlock.To();
		}

		public static Blank createInstance() {
			Blank blank = new Blank();
			blank.name = "No sequence specified";
			blank.elements = new ArrayList<>();
			return blank;
		}

		public static class LoaderImpl implements Loader {
			@Override
			public boolean handlesSequenceLocation(String location) {
				return Ax.isBlank(location);
			}

			@Override
			public Sequence<?> load(String location) {
				return Blank.createInstance();
			}
		}
	}

	@Registration(Loader.class)
	public interface Loader {
		@TypeSerialization("loadertype")
		public static class LoaderType
				extends InstanceQuery.Parameter<Class<? extends Loader>> {
		}

		@TypeSerialization("loaderlocation")
		public static class LoaderLocation
				extends InstanceQuery.Parameter<String> {
		}

		// this can be a name, or a name+parameters
		boolean handlesSequenceLocation(String location);

		Sequence<?> load(String location);

		static Loader getLoader(String sequenceKey) {
			Loader loader = Registry.query(Sequence.Loader.class)
					.implementations()
					.filter(l -> l.handlesSequenceLocation(sequenceKey))
					.findFirst().orElse(new Blank.LoaderImpl());
			return loader;
		}

		default InstanceQuery getQuery() {
			return new InstanceQuery().withType(Sequence.class).addParameters(
					new Loader.LoaderType().withValue(getClass()));
		}
	}

	public static class SequenceGenerationComplete implements GlobalObservable {
		public Sequence sequence;

		public SequenceGenerationComplete(Sequence sequence) {
			this.sequence = sequence;
		}
	}

	class SequenceProvider implements InstanceProvider<Sequence> {
		@Override
		public Sequence provide(Query<Sequence> query) throws Exception {
			LoaderType loaderType = query.typedParameter(LoaderType.class);
			String location = query.optionalParameter(LoaderLocation.class)
					.map(LoaderLocation::getValue).orElse(null);
			String threadName = Ax.format("%s-%s", NestedName.get(this),
					NestedName.get(loaderType.value));
			Loader loader = Reflections.newInstance(loaderType.value);
			return loader.load(location);
		}
	}

	default String getUid() {
		return getName();
	}
}
