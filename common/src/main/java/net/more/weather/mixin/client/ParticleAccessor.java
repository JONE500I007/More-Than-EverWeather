package net.more.weather.mixin.client;

import net.minecraft.client.particle.Particle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticleAccessor {
	@Accessor("xd")
	double moreThanEverWeather$speedX();

	@Accessor("yd")
	double moreThanEverWeather$speedY();

	@Accessor("zd")
	double moreThanEverWeather$speedZ();
}
