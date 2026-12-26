package net.more.weather.mixin.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.more.weather.client.SettingsScreen;

/** Adds a button for the settings of the mod below those of the game. */
@Mixin(OptionsScreen.class)
abstract class OptionsScreenMixin extends Screen {
	private OptionsScreenMixin(Component title) {
		super(title);
	}

	@ModifyArg(method = "init", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToContents(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
	private LayoutElement moreThanEverWeather$addButton(LayoutElement contents) {
		if (contents instanceof GridLayout grid) {
			// Below everything else, also if another mod has added more rows.
			int[] rows = {0};
			grid.visitChildren(child -> rows[0]++);
			grid.addChild(Button.builder(SettingsScreen.TITLE, button -> this.minecraft.gui.setScreen(new SettingsScreen(this))).width(308).build(), rows[0], 0, 1, 2);
		}
		return contents;
	}
}
