package net.more.weather.mixin.client;

import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.CloudLayers;
import net.more.weather.client.CloudLayers.Holder;

/** Draws the layers of clouds in place of the clouds of the game. Their colour, height and options still come from the game. */
@Mixin(CloudRenderer.class)
abstract class CloudRendererMixin implements Holder {
	@Unique
	private final CloudLayers moreThanEverWeather$layers = new CloudLayers();

	@Override
	public CloudLayers moreThanEverWeather$layers() {
		return this.moreThanEverWeather$layers;
	}

	@Inject(method = "prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V", at = @At("HEAD"), cancellable = true)
	private void moreThanEverWeather$prepare(int color, CloudStatus status, float height, int range, Vec3 camera, long gameTime, float partialTick, CallbackInfo info) {
		if (CloudLayers.isUsed()) {
			this.moreThanEverWeather$layers.prepare(color, status, height, range, camera, gameTime, partialTick);
			info.cancel();
		}
	}

	@Inject(method = "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V", at = @At("HEAD"), cancellable = true)
	private void moreThanEverWeather$render(CloudStatus status, RenderPass renderPass, CallbackInfo info) {
		if (CloudLayers.isUsed()) {
			this.moreThanEverWeather$layers.render(status, renderPass);
			info.cancel();
		}
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void moreThanEverWeather$close(CallbackInfo info) {
		this.moreThanEverWeather$layers.close();
	}
}
