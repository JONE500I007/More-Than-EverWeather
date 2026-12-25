package net.more.weather.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

import net.more.weather.MoreThanEverWeather;

@Mod(MoreThanEverWeather.FORGE_MOD_ID)
public final class MoreThanEverWeatherNeoForge {
	public MoreThanEverWeatherNeoForge(IEventBus modEventBus, ModContainer modContainer) {
		MoreThanEverWeather.init();
	}
}
