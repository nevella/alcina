package cc.alcina.framework.common.client.domain.search.criterion;

import cc.alcina.framework.common.client.csobjects.Bindable;
import cc.alcina.framework.common.client.domain.BindableFilter;
import cc.alcina.framework.common.client.domain.search.DomainCriterionFilter;
import cc.alcina.framework.common.client.domain.search.SearchContext;
import cc.alcina.framework.common.client.logic.domain.HasValue;
import cc.alcina.framework.common.client.logic.reflection.reachability.Bean;
import cc.alcina.framework.common.client.logic.reflection.reachability.Bean.PropertySource;
import cc.alcina.framework.common.client.reflection.Property;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.common.client.search.SearchCriterion;
import cc.alcina.framework.common.client.search.StandardSearchOperator;
import cc.alcina.framework.common.client.serializer.TypeSerialization;

/**
 * Models the limit clause
 */
@TypeSerialization("limit")
@Bean(PropertySource.FIELDS)
public class LimitCriterion extends SearchCriterion
		implements HasValue<Integer> {
	Integer value;

	public interface Handler extends DomainCriterionFilter<PropertyCriterion> {
		@Override
		default BindableFilter getFilter(PropertyCriterion criterion) {
			Class<? extends Bindable> type = SearchContext.get()
					.getPostTransformBindableClass();
			Property property = Reflections.at(type)
					.property(criterion.value.propertyName);
			return property == null ? null
					: BindableFilter.ofSearchProperty(property,
							criterion.getOperator().toFilterOperator(),
							criterion.value.filterValue);
		}
	}

	@Override
	public boolean provideIsFilteringCriterion() {
		return false;
	}

	public LimitCriterion() {
		setDisplayName("Limit");
		setOperator(StandardSearchOperator.EQUALS);
	}

	public Integer getValue() {
		return value;
	}

	public void setValue(Integer value) {
		set("value", this.value, value, () -> this.value = value);
	}
}
