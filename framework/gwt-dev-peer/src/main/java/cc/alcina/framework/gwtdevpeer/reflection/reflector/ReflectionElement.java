package cc.alcina.framework.gwtdevpeer.reflection.reflector;

import com.google.gwt.core.ext.typeinfo.JClassType;

import cc.alcina.framework.gwtdevpeer.reflection.reflector.ClassReflection.ProvidesJavaType;

abstract class ReflectionElement {
	Class asJavaType(JClassType jClassType) {
		return ((ProvidesJavaType) jClassType).provideJavaType();
	}

	public abstract void prepare();
}
