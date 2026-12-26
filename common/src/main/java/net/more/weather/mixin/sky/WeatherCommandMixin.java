package net.more.weather.mixin.sky;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.WeatherCommand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.sky.SkyCommands;

@Mixin(WeatherCommand.class)
abstract class WeatherCommandMixin {
	@Inject(method = "register", at = @At("TAIL"))
	private static void moreThanEverWeather$addCommands(CommandDispatcher<CommandSourceStack> dispatcher, CallbackInfo info) {
		SkyCommands.register(dispatcher);
	}
}
