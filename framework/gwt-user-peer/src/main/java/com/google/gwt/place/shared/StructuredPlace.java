package com.google.gwt.place.shared;

import java.util.List;

import cc.alcina.framework.common.client.serializer.ReflectiveSerializer;

@ReflectiveSerializer.Checks(hasReflectedSubtypes = true)
public interface StructuredPlace extends Place {
	List<StructuredPlace> getFragments();

	void updateFrom(StructuredPlace outgoingPlace);

	public interface Filter {
		boolean test(StructuredPlace parent, StructuredPlace child);
	}
}
