package net.more.weather;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.more.weather.sky.SkyState;

/** Code shared by every loader. Each loader's entrypoint calls {@link #init()}. */
public final class MoreThanEverWeather {
	/** Fabric mod id, and the namespace for assets, data and registry ids on every loader. */
	public static final String MOD_ID = "more-than-everweather";

	/** Mod id on Forge and NeoForge, which do not allow '-' in a mod id. Never use it as a namespace. */
	public static final String FORGE_MOD_ID = "more_than_everweather";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private MoreThanEverWeather() {
	}

	public static void init() {
		SkyState.init();
		LOGGER.info("More Than EverWeather initialized");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
