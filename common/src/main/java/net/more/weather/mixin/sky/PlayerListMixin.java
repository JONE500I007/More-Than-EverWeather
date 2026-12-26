package net.more.weather.mixin.sky;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.sky.SkyState;

/** Tells players who join or change to another dimension about the weather. */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
	@Inject(method = "sendLevelInfo", at = @At("TAIL"))
	private void moreThanEverWeather$sendSky(ServerPlayer player, ServerLevel level, CallbackInfo info) {
		SkyState.of(level.getServer()).send(player.connection::send);
	}
}
