package net.more.weather.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

import net.more.weather.MoreThanEverWeather;

@Mod(MoreThanEverWeather.FORGE_MOD_ID)
public final class MoreThanEverWeatherForge {
	public MoreThanEverWeatherForge(FMLJavaModLoadingContext context) {
		MoreThanEverWeather.init();
		if (FMLEnvironment.dist == Dist.CLIENT) {
			ForgeSettings.register(context);
		}
	}
}
