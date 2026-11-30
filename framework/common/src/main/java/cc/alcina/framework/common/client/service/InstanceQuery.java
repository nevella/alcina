package cc.alcina.framework.common.client.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import cc.alcina.framework.common.client.logic.reflection.AlcinaTransient;
import cc.alcina.framework.common.client.logic.reflection.Registration;
import cc.alcina.framework.common.client.logic.reflection.reachability.Bean;
import cc.alcina.framework.common.client.logic.reflection.reachability.Bean.PropertySource;
import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.reflection.Property;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.common.client.serializer.PropertySerialization;
import cc.alcina.framework.common.client.serializer.PropertySerialization.TypesProvider_Registry;
import cc.alcina.framework.common.client.serializer.ReflectiveSerializer;
import cc.alcina.framework.common.client.serializer.TreeSerializable;
import cc.alcina.framework.common.client.serializer.TypeSerialization;
import cc.alcina.framework.common.client.util.AlcinaCollections;
import cc.alcina.framework.common.client.util.CommonUtils;

/**
 * Specifies an instance that will be produced by an InstanceProvider - this can
 * be used by UIs to define their source (often a process) and ensure that the
 * process is executed
 */
@Bean(PropertySource.FIELDS)
@ReflectiveSerializer.Checks(ignore = true)
public final class InstanceQuery implements TreeSerializable {
	@TypeSerialization(flatSerializable = false, reflectiveSerializable = false)
	public abstract static class TransientParameter<V> extends Parameter<V> {
	}

	/**
	 * Note for serialization (from the FlatTreeSerializer doc):
	 * 
	 * <p>
	 * * Objects - particularly generic objects such as InstanceQuery.Parameter
	 * with a complex type parameter - must have en empty value set in the
	 * constructor for deserialization and copying to work
	 * 
	 * <p>
	 * Where the object itself may be have an empty default def - such as a
	 * searchdefinition - set some harmless parameter (such as
	 * searchdefinition.name) - for the moment
	 * 
	 */
	@Bean(PropertySource.FIELDS)
	@Registration.Self
	@ReflectiveSerializer.Checks(ignore = true)
	public abstract static class Parameter<V>
			implements TreeSerializable, Registration.AllSubtypes {
		public static class BooleanParameter
				extends InstanceQuery.Parameter<Boolean> {
		}

		/**
		 * When comparing queries, this parameter may be ignored (if it is
		 * essentially empty)
		 */
		public interface HasQueryResultIgnorable {
			boolean provideIsQueryResultIgnorable();

			static List<Parameter<?>>
					filterForQueryEquivalence(List<Parameter<?>> parameters) {
				return parameters.stream().filter(p -> {
					if (p instanceof HasQueryResultIgnorable) {
						return !((HasQueryResultIgnorable) p)
								.provideIsQueryResultIgnorable();
					}
					return true;
				}).toList();
			}
		}

		public static class Support {
			static volatile Map<Class<?>, Class<? extends Parameter>> valueTypeParameterType;

			public static synchronized Parameter
					getSoleParameterOfType(Class clazz) {
				if (valueTypeParameterType == null) {
					valueTypeParameterType = AlcinaCollections.newUniqueMap();
				}
				Class<? extends Parameter> parameterClass = valueTypeParameterType
						.get(clazz);
				if (parameterClass == null) {
					List<Class<? extends Parameter>> candidates = Registry
							.query(Parameter.class).registrations()
							.filter(t -> !Reflections.at(t).isAbstract())
							.filter(t -> Reflections.isAssignableFrom(
									Reflections.at(t).firstGenericBound(),
									clazz))
							.toList();
					if (candidates.size() == 1) {
						parameterClass = candidates.get(0);
						valueTypeParameterType.put(clazz, parameterClass);
					}
				}
				return Reflections.newInstance(parameterClass);
			}
		}

		public V value;

		public Parameter() {
		}

		public Parameter(V value) {
			this.value = value;
		}

		@PropertySerialization(defaultProperty = true)
		public V getValue() {
			return value;
		}

		public void setValue(V value) {
			this.value = value;
		}

		@Override
		public int hashCode() {
			return getClass().hashCode() ^ Objects.hashCode(value);
		}

		@Override
		public boolean equals(Object obj) {
			if (obj != null && obj.getClass() == getClass()) {
				return Objects.equals(((Parameter) obj).getValue(), getValue());
			} else {
				return false;
			}
		}

		public Parameter<V> withValue(V value) {
			this.value = value;
			return this;
		}

		public String name() {
			return getClass().getSimpleName().toLowerCase();
		}
	}

	/**
	 * The result type. Unbounded, so problematic for reflective data pruning
	 * (GWT)..probably a FIXME
	 */
	@PropertySerialization(path = "querytype")
	public Class type;

	@PropertySerialization(
		defaultProperty = true,
		typesProvider = { TypesProvider_Registry.class,
				InstanceQuery.Parameter.class })
	public List<Parameter<?>> parameters = new ArrayList<>();

	@AlcinaTransient
	public transient List<Parameter<?>> transientParameters = new ArrayList<>();

	@Property.Not
	public boolean isBlank() {
		return type == null;
	}

	public <T> InstanceOracle.Query<T> toOracleQuery() {
		return new InstanceOracle.Query<>(type).addParameters(parameters)
				.addParameters(transientParameters);
	}

	public <T extends Parameter> T typedParameter(Class<T> clazz) {
		return (T) parameters.stream().filter(p -> p.getClass() == clazz)
				.findFirst().orElse(null);
	}

	public InstanceQuery withType(Class type) {
		this.type = type;
		return this;
	}

	public InstanceQuery addParameters(Parameter<?>... parameters) {
		Arrays.stream(parameters).forEach(this.parameters::add);
		return this;
	}

	@Override
	public boolean equals(Object obj) {
		if (obj instanceof InstanceQuery) {
			InstanceQuery o = (InstanceQuery) obj;
			return CommonUtils.equals(type, o.type,
					Parameter.HasQueryResultIgnorable
							.filterForQueryEquivalence(parameters),
					Parameter.HasQueryResultIgnorable
							.filterForQueryEquivalence(o.parameters));
		} else {
			return false;
		}
	}

	@Override
	public int hashCode() {
		return type.hashCode() ^ parameters.hashCode();
	}

	public <T extends Parameter> T ensureParameter(Class<T> type) {
		T parameter = typedParameter(type);
		if (parameter == null) {
		}
		return parameter;
	}

	public <T> Parameter<T> typeAssignableParameter(Class<T> clazz) {
		return (Parameter<T>) parameters.stream().filter(p -> {
			return Reflections.isAssignableFrom(clazz,
					Reflections.at(p).firstGenericBound());
		}).findFirst().orElse(null);
	}
}
