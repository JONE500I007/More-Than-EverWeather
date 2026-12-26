package net.more.weather.client;

import java.lang.reflect.Method;

import org.jspecify.annotations.Nullable;

import net.more.weather.MoreThanEverWeather;

/** Asks Iris, if it is there, whether a shader pack is in use. Those draw their own clouds. */
final class ShaderPacks {
	private static @Nullable Object iris;
	private static @Nullable Method inUse;

	static {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			iris = api.getMethod("getInstance").invoke(null);
			inUse = api.getMethod("isShaderPackInUse");
		} catch (ClassNotFoundException e) {
			// There is no Iris.
		} catch (ReflectiveOperationException | LinkageError e) {
			MoreThanEverWeather.LOGGER.warn("Could not ask Iris about shader packs", e);
		}
	}

	private ShaderPacks() {
	}

	static boolean inUse() {
		if (inUse == null) {
			return false;
		}
		try {
			return (boolean) inUse.invoke(iris);
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
