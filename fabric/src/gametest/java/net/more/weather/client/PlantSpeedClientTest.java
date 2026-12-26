package net.more.weather.client;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;

import net.more.weather.MoreThanEverWeather;

/** Compares frame rates with and without moving plants, in a field that is full of them, and then those of the clouds. Only runs with -Ptest=speed. */
public class PlantSpeedClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!System.getProperty("more-than-everweather.test", "all").equals("speed")) {
			return;
		}
		Quiet.mute(context);
		context.runOnClient(minecraft -> {
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			minecraft.options.enableVsync().set(false);
			minecraft.options.framerateLimit().set(260);
			// Or the game slows down after a minute without input.
			minecraft.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode spectator @a");
			server.runCommand("forceload add -96 -96 95 95");
			context.waitTicks(40);
			for (int x = -96; x < 96; x += 32) {
				for (int z = -96; z < 96; z += 32) {
					server.runCommand("fill " + x + " -60 " + z + " " + (x + 31) + " -60 " + (z + 31) + " minecraft:short_grass strict");
				}
			}
			server.runCommand("fill -40 -50 20 40 -46 60 minecraft:oak_leaves[persistent=true]");
			server.runCommand("tp @p 0.5 -50 -60 0 15");
			world.getConnection().waitForChunksRender();
			context.waitTicks(100);
			context.takeScreenshot("speed");
			for (int round = 0; round < 3; round++) {
				for (boolean moving : new boolean[] {false, true}) {
					SwayShader.enabled = moving;
					CompletableFuture<Void> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
					context.waitFor(minecraft -> reload.isDone(), 1200);
					context.waitFor(minecraft -> minecraft.gui.overlay() == null, 400);
					context.waitTicks(40);
					int[] frames = new int[1];
					long start = System.nanoTime();
					for (int i = 0; i < 4; i++) {
						context.waitTicks(20);
						frames[0] += context.computeOnClient(Minecraft::getFps);
					}
					MoreThanEverWeather.LOGGER.info("Round {}, plants {}: {} frames a second, {} ms for a tick", round, moving ? "moving" : "still",
							frames[0] / 4, (System.nanoTime() - start) / 80 / 1_000_000);
				}
			}
			clouds(context, server);
		} finally {
			CloudLayers.enabled = true;
			SwayShader.enabled = true;
		}
	}

	/** A storm has the most clouds, and all of them are in view. */
	private static void clouds(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(minecraft -> minecraft.options.cloudStatus().set(CloudStatus.FANCY));
		server.runCommand("weather thunder");
		server.runCommand("sky wind 75");
		server.runCommand("tp @p 0.5 130 0.5 0 -30");
		context.waitTicks(140);
		for (int round = 0; round < 3; round++) {
			for (boolean layers : new boolean[] {false, true}) {
				CloudLayers.enabled = layers;
				context.waitTicks(40);
				int frames = 0;
				for (int i = 0; i < 4; i++) {
					context.waitTicks(20);
					frames += context.computeOnClient(Minecraft::getFps);
				}
				MoreThanEverWeather.LOGGER.info("Round {}, {}: {} frames a second", round, layers ? "layers of clouds" : "clouds of the game", frames / 4);
			}
		}
	}
}
