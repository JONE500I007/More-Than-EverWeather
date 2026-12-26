package net.more.weather.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.client.SettingsScreen;

/** Adds the button for the settings to the list of mods. */
@Mod(value = MoreThanEverWeather.FORGE_MOD_ID, dist = Dist.CLIENT)
public final class MoreThanEverWeatherNeoForgeClient {
	public MoreThanEverWeatherNeoForgeClient(ModContainer modContainer) {
		IConfigScreenFactory factory = (container, modList) -> new SettingsScreen(modList);
		modContainer.registerExtensionPoint(IConfigScreenFactory.class, factory);
	}
}
