package net.more.weather.forge;

import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import net.more.weather.client.SettingsScreen;

/** The button for the settings in the list of mods. Kept apart because a server does not have any screens. */
final class ForgeSettings {
	private ForgeSettings() {
	}

	static void register(FMLJavaModLoadingContext context) {
		ConfigScreenFactory.register(context, SettingsScreen::new);
	}
}
