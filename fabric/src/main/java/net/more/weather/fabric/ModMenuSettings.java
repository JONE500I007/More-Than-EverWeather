package net.more.weather.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import net.more.weather.client.SettingsScreen;

/** The button for the settings in Mod Menu. Only loaded when that mod is there. */
public final class ModMenuSettings implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return SettingsScreen::new;
	}
}
