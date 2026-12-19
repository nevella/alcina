package cc.alcina.framework.common.client.util;

import java.util.function.Supplier;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.logic.HasBind;

public interface ListenerReference {
	static HasBind
			asBinding(Supplier<ListenerReference> listenerReferenceSupplier) {
		return new HasBind() {
			private ListenerReference reference;

			@Override
			public void bind() {
				reference = listenerReferenceSupplier.get();
				Preconditions.checkState(reference != null);
			}

			@Override
			public void unbind() {
				reference.remove();
				reference = null;
			}
		};
	}

	default HasBind asBinding() {
		return asBinding(() -> this);
	}

	void remove();

	void removeOnFire();

	public static class Wrapping implements ListenerReference {
		public HasBind asBinding() {
			return wrapped.asBinding();
		}

		public void remove() {
			wrapped.remove();
		}

		public void removeOnFire() {
			wrapped.removeOnFire();
		}

		ListenerReference wrapped;

		public Wrapping(ListenerReference wrapped) {
			this.wrapped = wrapped;
		}
	}
}