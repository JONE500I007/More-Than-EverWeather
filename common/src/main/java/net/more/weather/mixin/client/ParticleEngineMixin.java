package net.more.weather.mixin.client;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.more.weather.client.Windborne;

/** Finds the leaves and spores of the game, so that the wind can carry them. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
	@Inject(method = "createParticle", at = @At("RETURN"))
	private void moreThanEverWeather$carry(ParticleOptions options, double x, double y, double z, double speedX, double speedY, double speedZ, CallbackInfoReturnable<Particle> info) {
		if (info.getReturnValue() != null) {
			Windborne.add(options.getType(), info.getReturnValue());
		}
	}
}
