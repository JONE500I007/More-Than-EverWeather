package net.more.weather.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.server.level.ParticleStatus;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.client.Settings.Preset;

/** Looks at rows of pillars through the fog of each kind of weather, and counts what lands. */
public class FogClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!System.getProperty("more-than-everweather.test", "all").matches("all|fog")) {
			return;
		}
		Quiet.mute(context);
		int usualDistance = context.computeOnClient(minecraft -> minecraft.options.renderDistance().get());
		context.runOnClient(minecraft -> {
			minecraft.options.particles().set(ParticleStatus.ALL);
			minecraft.options.cloudStatus().set(CloudStatus.FANCY);
			minecraft.options.improvedFog().set(true);
			minecraft.options.renderDistance().set(12);
			Settings.choose(Preset.DEFAULT);
			Settings.all().forEach(Settings.Setting::reset);
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_weather true");
			server.runCommand("time set noon");
			server.runCommand("gamemode spectator @a");
			server.runCommand("forceload add -32 -16 32 144");
			context.waitTicks(20);
			// Each one in a direction of its own, so that they do not hide each other. Those that are farther away are higher.
			int[] distances = {16, 32, 48, 64, 96, 128};
			double[] aside = {-0.9, 0.8, -0.55, 0.45, -0.2, 0.1};
			context.waitTicks(100);
			for (int i = 0; i < distances.length; i++) {
				int x = (int) (distances[i] * aside[i]);
				int size = 2 + distances[i] / 12;
				server.runCommand("fill " + x + " -60 " + distances[i] + " " + (x + size) + " " + (-56 + distances[i] / 5) + " " + (distances[i] + 3) + " minecraft:"
						+ (i % 2 == 0 ? "red" : "yellow") + "_concrete");
			}
			// Waiting for all chunks never ends at this distance.
			context.waitTicks(300);
			server.runCommand("tp @p 0.5 -57 0.5 0 -3");

			kinds(context, server, "rain");
			context.runOnClient(minecraft -> minecraft.options.improvedFog().set(false));
			context.waitTicks(10);
			context.takeScreenshot("fog-rain-storm-not-improved");
			context.runOnClient(minecraft -> minecraft.options.improvedFog().set(true));
			server.runCommand("tp @p 0.5 -57 0.5 0 -75");
			context.waitTicks(10);
			context.takeScreenshot("fog-rain-storm-up");
			server.runCommand("tp @p 0.5 -57 0.5 0 -3");

			context.runOnClient(minecraft -> Settings.FOG_DISTANCE.option().set(12));
			context.waitTicks(10);
			check(Math.abs(fog(context).environmentalEnd - 192) < 8, "the distance in a storm should be the one that is set");
			context.runOnClient(minecraft -> Settings.STORM_FOG.option().set(0));
			context.waitTicks(10);
			check(fog(context).environmentalEnd > 700, "the fog should be that of the game when it is off");
			context.takeScreenshot("fog-rain-storm-off");
			context.runOnClient(minecraft -> Settings.all().forEach(Settings.Setting::reset));

			server.runCommand("time set midnight");
			context.waitTicks(20);
			context.takeScreenshot("fog-rain-storm-night");
			server.runCommand("time set noon");

			// There is no fog indoors.
			server.runCommand("fill -3 -60 -3 3 -53 3 minecraft:stone hollow");
			context.waitTicks(80);
			check(fog(context).environmentalEnd > 500, "there should be no thick fog in a closed room, but it ends at " + fog(context).environmentalEnd);
			server.runCommand("fill -3 -60 -3 3 -53 3 minecraft:air");

			for (int x = -32; x < 32; x += 32) {
				for (int z = -16; z < 144; z += 32) {
					server.runCommand("fillbiome " + x + " -64 " + z + " " + (x + 31) + " -40 " + (z + 31) + " minecraft:snowy_plains");
				}
			}
			context.waitTicks(20);
			kinds(context, server, "snow");
			server.runCommand("time set midnight");
			context.waitTicks(20);
			context.takeScreenshot("fog-snow-storm-night");
		} finally {
			context.runOnClient(minecraft -> minecraft.options.renderDistance().set(usualDistance));
		}
	}

	private static void kinds(ClientGameTestContext context, TestServerContext server, String name) {
		String[] kinds = {"clear", "drizzle", "rain", "thunder", "storm"};
		float before = Float.MAX_VALUE;
		int landedBefore = -1;
		for (String kind : kinds) {
			server.runCommand("weather " + kind);
			// How heavy it is changes by itself, so the usual amounts are set here.
			server.runCommand("sky rain " + (kind.equals("rain") ? "50" : kind.equals("thunder") ? "80" : "auto"));
			context.waitTicks(220);
			context.takeScreenshot("fog-" + name + "-" + kind);
			FogData fog = fog(context);
			int landed = context.computeOnClient(minecraft -> Integer.parseInt(minecraft.particleEngine.countParticles().replaceFirst(".* ", "")));
			MoreThanEverWeather.LOGGER.info("Fog {} {}: severity {}, from {} to {}, sky {}, clouds {}, {} particles", name, kind, context.computeOnClient(minecraft -> ClientSky.severity()),
					fog.environmentalStart, fog.environmentalEnd, fog.skyEnd, fog.cloudEnd, landed);
			check(fog.environmentalEnd < before, "the fog should be closer in a " + kind);
			check(landed > landedBefore, "more should land in a " + kind);
			if (kind.equals("clear")) {
				check(fog.environmentalEnd > 1023.9 && Math.abs(fog.environmentalStart) < 0.1, "a clear day should have the fog of the game");
			}
			before = fog.environmentalEnd;
			landedBefore = landed;
		}
		check(Math.abs(before - 64) < 3, "one should see 4 chunks far in a storm, but it is " + before);
	}

	/** Works it out the way the game does for each frame. */
	private static FogData fog(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			try (FogRenderer renderer = new FogRenderer()) {
				// The fog of the game follows the rain with each frame, so this one has to catch up first.
				FogData fog = null;
				for (int i = 0; i < 60; i++) {
					fog = renderer.setupFog(minecraft.gameRenderer.mainCamera(), 12, DeltaTracker.ONE, 0, minecraft.level, false);
				}
				return fog;
			}
		});
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
