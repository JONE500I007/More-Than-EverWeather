package net.more.weather.fabric;

import net.fabricmc.api.ModInitializer;

import net.more.weather.MoreThanEverWeather;

public final class MoreThanEverWeatherFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		MoreThanEverWeather.init();
	}
}
