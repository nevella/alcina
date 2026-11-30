package cc.alcina.framework.common.client.domain.search;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import javax.xml.bind.annotation.XmlTransient;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.csobjects.Bindable;
import cc.alcina.framework.common.client.domain.search.SearchOrders.SpecificIdOrder;
import cc.alcina.framework.common.client.domain.search.criterion.PropertyOrderCriterion;
import cc.alcina.framework.common.client.logic.domain.Entity;
import cc.alcina.framework.common.client.logic.reflection.Registration;
import cc.alcina.framework.common.client.logic.reflection.TypedProperty;
import cc.alcina.framework.common.client.logic.reflection.reachability.Reflected;
import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.reflection.Property;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.common.client.search.CriteriaGroup;
import cc.alcina.framework.common.client.search.EntityCriterion;
import cc.alcina.framework.common.client.search.OrderGroup;
import cc.alcina.framework.common.client.search.SearchCriterion;
import cc.alcina.framework.common.client.search.SearchDefinition;
import cc.alcina.framework.common.client.search.SearchUtils;
import cc.alcina.framework.common.client.search.TextCriterion;
import cc.alcina.framework.common.client.serializer.PropertySerialization;
import cc.alcina.framework.common.client.serializer.TypeSerialization;
import cc.alcina.framework.common.client.service.InstanceQuery;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.FormatBuilder;

/**
 *
 * Uses 'searchorders' rather than 'order groups'
 */
@Registration(BindableSearchDefinition.class)
public abstract class BindableSearchDefinition extends SearchDefinition
		implements InstanceQuery.Parameter.HasQueryResultIgnorable {
	@Reflected
	@TypeSerialization(flatSerializable = false)
	public static class DataNullSearchDefinition
			extends EntitySearchDefinition {
		@Override
		public boolean provideHasNoCriteria() {
			return true;
		}

		@Override
		public <C extends Entity> Class<C> queriedEntityClass() {
			throw new UnsupportedOperationException();
		}
	}

	public interface SearchPerformer {
		ModelSearchResults<?> search(BindableSearchDefinition def);
	}

	private GroupingParameters groupingParameters;

	private SearchOrders searchOrders = new SearchOrders<>();

	// return editable dataobjects (either the entity class or a dataobject
	// extending it)
	private boolean returnSingleDataObjectImplementations;

	/**
	 * Note that the subclass constructor must call init() immediately after
	 * super - this classes constructor does not. That can possibly be improved
	 */
	public BindableSearchDefinition() {
		super();
	}

	public boolean isReturnSingleDataObjectImplementations() {
		return this.returnSingleDataObjectImplementations;
	}

	@Override
	public boolean provideIsQueryResultIgnorable() {
		return provideHasNoCriteria();
	}

	public boolean provideIsDefaultSortOrder() {
		return getSearchOrders().isEmpty();
	}

	public void orderBy(TypedProperty property, boolean ascending) {
		removeFromSoleCriteriaGroup(PropertyOrderCriterion.class);
		PropertyOrderCriterion.of(property, ascending)
				.addToSoleCriteriaGroup(this);
	}

	public void addIdsCriterion(Collection<Long> ids) {
		addCriterionToSoleCriteriaGroup(new TextCriterion(
				Ax.format("ids: %s", ids.stream().map(String::valueOf)
						.collect(Collectors.joining(", ")))));
	}

	public CriteriaGroup dataCriteriaGroup() {
		return (CriteriaGroup) getCriteriaGroups().iterator().next();
	}

	@XmlTransient
	public GroupingParameters getGroupingParameters() {
		return groupingParameters;
	}

	public boolean permitsCriterionType(
			Class<? extends SearchCriterion> criterionType) {
		return getCriteriaTypes().contains(criterionType);
	}

	@Override
	@PropertySerialization(ignore = true)
	public Set<OrderGroup> getOrderGroups() {
		return super.getOrderGroups();
	}

	@PropertySerialization(path = "o")
	public SearchOrders getSearchOrders() {
		return this.searchOrders;
	}

	public boolean provideHasNoCriteria() {
		assert getCriteriaGroups().size() == 1;
		return getCriteriaGroups().iterator().next().provideIsEmpty();
	}

	public Optional<SearchOrders> provideIdSearchOrder() {
		TextCriterion tx = firstCriterion(TextCriterion.class);
		if (tx != null && Ax.blankToEmpty(tx.getValue())
				.matches(SearchUtils.IDS_REGEX)) {
			SearchOrders result = new SearchOrders<>();
			result.addOrder(new SpecificIdOrder(
					SearchUtils.idsTextToSet(tx.getValue())), true);
			return Optional.of(result);
		} else {
			return Optional.empty();
		}
	}

	public boolean provideIsSimpleTextSearch() {
		return provideSimpleTextSearchCriterion() != null;
	}

	public TextCriterion provideSimpleTextSearchCriterion() {
		TextCriterion tx = firstCriterion(TextCriterion.class);
		if (tx != null && Ax.notBlank(tx.getValue())) {
			return tx;
		} else {
			return null;
		}
	}

	public Optional<EntityCriterion> provideEntityCriterion(Class clazz) {
		return allCriteria().stream()
				.filter(sc -> sc instanceof EntityCriterion)
				.map(sc -> (EntityCriterion) sc).filter(toc -> toc.getId() != 0
						&& toc.getObjectClass() == clazz)
				.findFirst();
	}

	public abstract Class<? extends Bindable> queriedBindableClass();

	/**
	 * For server-side searching
	 */
	public ModelSearchResults<?> search() {
		return Registry.impl(SearchPerformer.class, getClass()).search(this);
	}

	public void setGroupingParameters(GroupingParameters groupingParameters) {
		this.groupingParameters = groupingParameters;
	}

	@Override
	public void setOrderGroups(Set<OrderGroup> orderGroups) {
		Preconditions.checkArgument(orderGroups.size() == 0);
	}

	public void setSearchOrders(SearchOrders searchOrders) {
		this.searchOrders = searchOrders;
	}

	@Override
	public String toString() {
		return new FormatBuilder().separator(" :: ").appendIfNotBlank(
				super.toString(), searchOrders, groupingParameters).toString();
	}

	public void toTextSearch(String text) {
		SearchUtils.toTextSearch(this, text);
	}

	public <G extends GroupingParameters> G typedGroupingParameters() {
		return (G) groupingParameters;
	}

	protected void init() {
		Class<? extends CriteriaGroup> soleCriteriaGroupType = getSoleCriteriaGroupType();
		getCriteriaGroups().add(Reflections.newInstance(soleCriteriaGroupType));
		setResultsPerPage(50);
	}

	@Property.Not
	List<Class<? extends SearchCriterion>> getCriteriaTypes() {
		Class<? extends BindableCriteriaGroup> cgClass = getSoleCriteriaGroupType();
		TypeSerialization typeSerialization = Reflections.at(cgClass)
				.annotation(TypeSerialization.class);
		List<Class<? extends SearchCriterion>> criteriaTypes = Arrays
				.asList(Arrays.stream(typeSerialization.properties())
						.filter(ps -> ps.name()
								.equals(CriteriaGroup.PROPERTY_CRITERIA))
						.findFirst().get().types());
		return criteriaTypes;
	}

	@Property.Not
	@XmlTransient
	Class<? extends BindableCriteriaGroup> getSoleCriteriaGroupType() {
		TypeSerialization typeSerialization = Reflections.at(getClass())
				.annotation(TypeSerialization.class);
		Class<? extends BindableCriteriaGroup> cgClass = Arrays
				.stream(typeSerialization.properties())
				.filter(ps -> ps.name()
						.equals(SearchDefinition.PROPERTY_CRITERIA_GROUPS))
				.findFirst().get().types()[0];
		return cgClass;
	}
}