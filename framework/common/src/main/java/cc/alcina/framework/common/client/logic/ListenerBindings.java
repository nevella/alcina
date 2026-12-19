package cc.alcina.framework.common.client.logic;

import java.util.ArrayList;
import java.util.List;

import cc.alcina.framework.common.client.Preconditions;

public class ListenerBindings implements HasBind {
	private List<HasBind> listenerBindings = new ArrayList<>();

	boolean bound = false;

	public void add(HasBind listenerBinding) {
		listenerBindings.add(listenerBinding);
		if (bound) {
			listenerBinding.bind();
		}
	}

	@Override
	public void bind() {
		Preconditions.checkState(!bound);
		listenerBindings.forEach(HasBind::bind);
		bound = true;
	}

	@Override
	public void unbind() {
		Preconditions.checkState(bound);
		listenerBindings.forEach(HasBind::unbind);
		bound = false;
	}
}