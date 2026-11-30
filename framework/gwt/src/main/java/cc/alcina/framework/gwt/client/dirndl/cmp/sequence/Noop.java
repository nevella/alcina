package cc.alcina.framework.gwt.client.dirndl.cmp.sequence;

import cc.alcina.framework.common.client.csobjects.Bindable;
import cc.alcina.framework.common.client.domain.search.BindableSearchDefinition;

// for serialization
public class Noop extends BindableSearchDefinition
		implements SequenceSearchDefinitionAspect {
	@Override
	public Class<? extends Bindable> queriedBindableClass() {
		throw new UnsupportedOperationException();
	}

	@Override
	public Class<? extends Sequence> sequenceClass() {
		/*
		 * will never match a concrete sequence class
		 */
		return Sequence.class;
	}
}