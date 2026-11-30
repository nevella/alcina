package cc.alcina.framework.common.client.domain.search;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import cc.alcina.framework.common.client.context.LooseContext;
import cc.alcina.framework.common.client.domain.BindableFilter;
import cc.alcina.framework.common.client.domain.CompositeFilter;
import cc.alcina.framework.common.client.domain.search.BindableSearcher.BindableSearcherFilter;
import cc.alcina.framework.common.client.domain.search.criterion.PropertyOrderCriterion;
import cc.alcina.framework.common.client.domain.search.criterion.PropertyOrderCriterion.PropertyOrderComparator;
import cc.alcina.framework.common.client.logic.FilterCombinator;
import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.search.CriteriaGroup;
import cc.alcina.framework.common.client.search.SearchCriterion;
import cc.alcina.framework.common.client.search.SearchDefinition;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.UnsortedMultikeyMap;

public class SearchHandlers {
	public static LooseContext.Key<SearchDefinition> CONTEXT_DEFINITION = LooseContext
			.key(SearchHandlers.class, "CONTEXT_DEFINITION");

	// immutable post-setup
	static UnsortedMultikeyMap<DomainCriterionHandler> handlers = new UnsortedMultikeyMap<DomainCriterionHandler>(
			2);

	static Map<Class, DomainDefinitionHandler> definitionHandlers = new LinkedHashMap<>();

	static synchronized void ensureHandlers() {
		Logger logger = LoggerFactory.getLogger(BindableSearcher.class);
		if (handlers.isEmpty()) {
			List<DomainCriterionHandler> impls = Registry
					.query(DomainCriterionHandler.class).implementations()
					.collect(Collectors.toList());
			for (DomainCriterionHandler handler : impls) {
				handlers.put(handler.handlesSearchDefinition(),
						handler.handlesSearchCriterion(), handler);
				logger.debug(
						"registering search criterion handler: \n{} => {} :: {}",
						handler.getClass().getName(),
						handler.handlesSearchDefinition() == null
								? "(null defs)"
								: handler.handlesSearchDefinition()
										.getSimpleName(),
						handler.handlesSearchCriterion().getSimpleName());
			}
			List<DomainDefinitionHandler> defImpls = Registry
					.query(DomainDefinitionHandler.class).implementations()
					.collect(Collectors.toList());
			for (DomainDefinitionHandler handler : defImpls) {
				definitionHandlers.put(handler.handlesSearchDefinition(),
						handler);
				logger.debug(
						"registering search definition handler: \n{} => {} ",
						handler.getClass().getName(),
						handler.handlesSearchDefinition() == null ? "(null)"
								: handler.handlesSearchDefinition()
										.getSimpleName());
			}
		}
	}

	public static DomainCriterionHandler
			getCriterionHandler(SearchDefinition def, SearchCriterion sc) {
		DomainCriterionHandler handler = SearchHandlers.handlers
				.get(def.getClass(), sc.getClass());
		if (handler == null) {
			handler = SearchHandlers.handlers.get(SearchDefinition.class,
					sc.getClass());
		}
		return handler;
	}

	static void processDefinitionHandler(SearchDefinition def,
			Consumer<BindableFilter> filterConsumer) {
		DomainDefinitionHandler handler = SearchHandlers.definitionHandlers
				.get(def.getClass());
		if (handler != null) {
			filterConsumer.accept(handler.getFilter(def));
		}
	}

	static Comparator computeComparator(SearchDefinition def) {
		List<PropertyOrderCriterion> propertyOrders = def
				.allCriteria(PropertyOrderCriterion.class);
		if (propertyOrders.size() > 0) {
			return new PropertyOrderComparator(def, propertyOrders);
		} else {
			return null;
		}
	}

	static void processHandlers(SearchDefinition def,
			Consumer<BindableFilter> filterConsumer) {
		CONTEXT_DEFINITION.runWithValue(() -> {
			processHandlers(def, filterConsumer, 0);
			processHandlers(def, filterConsumer, 1);
		}, def);
	}

	/*
	 * The pass parameter is a very simple weighting - initially only ex-graph
	 * filters will be 1, all others zero
	 */
	private static void processHandlers(SearchDefinition def,
			Consumer<BindableFilter> filterConsumer, int pass) {
		Set<CriteriaGroup> criteriaGroups = def.getCriteriaGroups();
		for (CriteriaGroup cg : criteriaGroups) {
			if (!cg.provideIsEmpty()) {
				boolean or = cg.getCombinator() == FilterCombinator.OR;
				CompositeFilter orFilter = new CompositeFilter(or);
				boolean added = false;
				for (SearchCriterion sc : (Set<SearchCriterion>) cg
						.getCriteria()) {
					if (!sc.provideIsFilteringCriterion()) {
						continue;
					}
					DomainCriterionHandler handler = getCriterionHandler(def,
							sc);
					if (handler == null) {
						System.err.println(
								Ax.format("No handler for def/class %s - %s\n",
										def.getClass().getSimpleName(),
										sc.getClass().getSimpleName()));
						continue;
					}
					if (handler.queryCost() != pass) {
						continue;
					}
					BindableFilter filter = handler.getFilter(sc);
					if (filter != null) {
						BindableSearcherFilter searcherFilter = new BindableSearcherFilter(
								filter, sc);
						if (or) {
							orFilter.add(filter);
						} else {
							filterConsumer.accept(searcherFilter);
						}
						added = true;
					}
				}
				if (added && or) {
					filterConsumer.accept(orFilter);
				}
			}
		}
	}
}
