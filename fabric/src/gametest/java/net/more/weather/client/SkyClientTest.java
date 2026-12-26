package net.more.weather.client;

import java.util.Set;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.server.level.ParticleStatus;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.sky.SkyKind;
import net.more.weather.sky.SkyState;
import net.more.weather.wind.WindField.Wind;

/** Tries the commands, and takes pictures of the kinds of weather that they bring. */
public class SkyClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!System.getProperty("more-than-everweather.test", "all").matches("all|sky")) {
			return;
		}
		Quiet.mute(context);
		context.runOnClient(minecraft -> {
			minecraft.options.particles().set(ParticleStatus.ALL);
			minecraft.options.cloudStatus().set(CloudStatus.FANCY);
		});
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_weather true");
			server.runCommand("time set noon");
			server.runCommand("gamemode spectator @a");
			server.runCommand("forceload add -48 -16 48 80");
			context.waitTicks(20);
			// Dark ground to see splashes on, with some trees and a hut.
			for (int x = -48; x < 48; x += 32) {
				server.runCommand("fill " + x + " -61 -16 " + (x + 31) + " -61 80 minecraft:stone");
			}
			server.runCommand("fill -8 -60 14 -4 -57 18 minecraft:spruce_planks hollow");
			for (int[] at : new int[][] {{6, 12}, {12, 24}, {-14, 28}, {3, 40}}) {
				server.runCommand("place feature minecraft:oak " + at[0] + " -60 " + at[1]);
			}
			world.getConnection().waitForChunksRender();
			server.runCommand("tp @p 0.5 -56.5 -4 0 8");

			kinds(context, server, "rain");
			biome(server, "minecraft:snowy_plains");
			context.waitTicks(20);
			kinds(context, server, "snow");
			snow(context, server);
			biome(server, "minecraft:plains");

			wind(context, server);
			dials(context, server);

			// The commands of the game end special weather.
			server.runCommand("weather storm");
			context.waitTicks(3);
			check(kind(server) == SkyKind.STORM, "/weather storm should set a storm");
			server.runCommand("weather thunder");
			context.waitTicks(3);
			check(kind(server) == SkyKind.NORMAL, "/weather thunder should end a storm");
			server.runCommand("weather drizzle 2s");
			context.waitTicks(20);
			check(kind(server) == SkyKind.DRIZZLE, "a drizzle should last as long as it was told to");
			context.waitTicks(40);
			check(kind(server) == SkyKind.NORMAL, "a drizzle should end by itself");

			server.runCommand("weather overcast");
			server.runCommand("wind set 37");
			server.runCommand("wind direction north");
			context.waitTicks(10);
		}

		try (TestSingleplayerContext world = save.open()) {
			context.waitTicks(40);
			check(kind(world.getServer()) == SkyKind.OVERCAST, "the weather should be saved");
			Wind wind = context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1));
			check(Math.abs(wind.strength() - 0.37) < 0.001 && wind.z() < -0.999, "the wind should be saved and sent to players who join, but is " + wind);
			context.takeScreenshot("sky-saved");
		}
	}

	private static void kinds(ClientGameTestContext context, TestServerContext server, String name) {
		for (String kind : new String[] {"clear", "cloudy", "overcast", "drizzle", "rain", "thunder", "storm"}) {
			server.runCommand("weather " + kind);
			context.waitTicks(160);
			context.takeScreenshot("sky-" + name + "-" + kind);
			Wind wind = context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1));
			MoreThanEverWeather.LOGGER.info("{} {}: wind {}, {} particles", name, kind, wind, context.computeOnClient(minecraft -> minecraft.particleEngine.countParticles()));
		}
		context.runOnClient(minecraft -> {
			Precipitation precipitation = new Precipitation();
			long start = System.nanoTime();
			int strips = 0;
			for (int i = 0; i < 300; i++) {
				WeatherRenderState state = new WeatherRenderState();
				precipitation.extract(minecraft.level, 1, minecraft.gameRenderer.mainCamera().position(), state);
				strips = state.rainColumns.size() + state.snowColumns.size();
			}
			MoreThanEverWeather.LOGGER.info("Storm of {}: {} strips, {} ms for a frame", name, strips, (System.nanoTime() - start) / 300 / 1e6);
		});
		// The same storm seen along the wind and across it, from the ground.
		float along = context.computeOnClient(minecraft -> {
			Wind wind = ClientWind.at(minecraft.level, 1);
			return (float) Math.toDegrees(Math.atan2(-wind.x(), wind.z()));
		});
		for (int turn : new int[] {0, 90, 180}) {
			server.runCommand("tp @p 0.5 -58.4 4.5 " + (along + turn) + " 0");
			context.waitTicks(5);
			context.takeScreenshot("sky-" + name + "-storm-turn-" + turn);
		}
		server.runCommand("tp @p 0.5 -56.5 -4 0 8");
	}

	private static void wind(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("weather clear");
		server.runCommand("wind set 60");
		server.runCommand("wind direction west");
		context.waitTicks(200);
		Wind wind = context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1));
		check(Math.abs(wind.strength() - 0.6) < 0.001 && wind.x() < -0.999, "/wind should set the wind, but it is " + wind);
		server.runCommand("wind speed 15");
		context.waitTicks(60);
		check(Math.abs(context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1)).strength() - 0.5) < 0.001, "15 blocks a second should be half of the strongest wind");
		server.runCommand("wind set 0");
		context.waitTicks(120);
		check(context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1)).strength() == 0, "/wind set 0 should stop the wind");
		server.runCommand("wind auto");
		context.waitTicks(200);
		double strength = context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1)).strength();
		float drawn = server.computeOnServer(minecraft -> SkyState.of(minecraft).draw().wind());
		check(Math.abs(strength - drawn) < 0.05, "/wind auto should bring back the wind that was drawn, " + drawn + ", but it is " + strength);
	}

	/** Rain, wind and clouds that are set apart from each other. */
	private static void dials(ClientGameTestContext context, TestServerContext server) {
		for (int[] amounts : new int[][] {{10, 75, 80}, {75, 5, 90}, {40, 40, 30}}) {
			server.runCommand("sky rain " + amounts[0]);
			server.runCommand("sky wind " + amounts[1]);
			server.runCommand("sky clouds " + amounts[2]);
			context.waitTicks(220);
			context.takeScreenshot("sky-dials-rain-" + amounts[0] + "-wind-" + amounts[1] + "-clouds-" + amounts[2]);
			double[] seen = context.computeOnClient(minecraft -> new double[] {ClientSky.severity(), ClientWind.at(minecraft.level, 1).strength(), ClientSky.clouds(), minecraft.level.getRainLevel(1)});
			for (int i = 0; i < 3; i++) {
				check(Math.abs(seen[i] - amounts[i] / 100.0) < 0.01, "/sky should set each of them, but number " + i + " is " + seen[i]);
			}
			check(seen[3] == 1, "setting the rain should start it");
		}

		// In light rain, drops must not fall in the same few places all the time.
		server.runCommand("sky wind 5");
		for (String kind : new String[] {"minecraft:plains", "minecraft:snowy_plains"}) {
			biome(server, kind);
			server.runCommand("sky rain 15");
			context.waitTicks(200);
			Set<String> before = places(context);
			server.runCommand("tp @p 0.5 -58 -4 0 -60");
			context.waitTicks(40);
			context.takeScreenshot("sky-light-up-" + kind.substring(10));
			server.runCommand("tp @p 0.5 -56.5 -4 0 8");
			context.waitTicks(kind.contains("snow") ? 500 : 20);
			Set<String> after = places(context);
			int many = after.size();
			after.retainAll(before);
			MoreThanEverWeather.LOGGER.info("Light rain in {}: {} places, {} of them the same as before", kind, many, after.size());
			// Whole columns would be only about 50 places. Snow takes minutes to fall past the player, so more of it is still there.
			check(many > 300 && after.size() < many * (kind.contains("snow") ? 0.85 : 0.33), "drops should fall somewhere else after a while");
		}
		biome(server, "minecraft:plains");

		// Seen from the side, a splash leans over as far as the rain.
		server.runCommand("sky rain 100");
		server.runCommand("sky wind 80");
		server.runCommand("wind direction west");
		context.waitTicks(200);
		server.runCommand("tp @p 0.5 -58.6 8.5 0 25");
		context.waitTicks(10);
		context.takeScreenshot("sky-splashes-leaning");
		for (int height : new int[] {-64, -57, -1, 3, 58, 62, 64, 66, 70, 127, 200}) {
			server.runCommand("tp @p 0.5 " + height + " 0.5 0 -5");
			context.waitTicks(3);
			check(falls(context), "rain should fall at Y " + height);
			if (height == 62) {
				context.takeScreenshot("sky-rain-at-62");
			}
		}
		server.runCommand("weather storm");
		server.runCommand("sky auto");
		context.waitTicks(150);
		check(falls(context), "rain should fall in a storm at Y 200");
		server.runCommand("tp @p 0.5 63 0.5 0 -5");
		context.waitTicks(3);
		check(falls(context), "rain should fall in a storm at Y 63");
		server.runCommand("sky rain 0");
		context.waitTicks(120);
		check(context.computeOnClient(minecraft -> minecraft.level.getRainLevel(1)) == 0, "no rain should end it");
		server.runCommand("tp @p 0.5 -56.5 -4 0 8");
		context.waitTicks(20);
	}

	/** Snow is another name for the amount of rain. */
	private static void snow(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("weather clear");
		server.runCommand("sky wind 10");
		context.waitTicks(120);
		for (int percent : new int[] {10, 50, 100}) {
			server.runCommand("sky snow " + percent);
			context.waitTicks(220);
			context.takeScreenshot("sky-snow-" + percent);
			double[] seen = context.computeOnClient(minecraft -> new double[] {ClientSky.severity(), minecraft.level.getRainLevel(1)});
			check(Math.abs(seen[0] - percent / 100.0) < 0.01 && seen[1] == 1, "/sky snow " + percent + " should start that much snow, but it is " + seen[0]);
		}
		server.runCommand("sky snow auto");
		context.waitTicks(3);
		check(server.computeOnServer(minecraft -> SkyState.of(minecraft).rain()) < 0, "/sky snow auto should let it change by itself again");
		server.runCommand("sky snow 0");
		context.waitTicks(120);
		check(context.computeOnClient(minecraft -> minecraft.level.getRainLevel(1)) == 0, "/sky snow 0 should end it");
		server.runCommand("sky auto");
	}

	private static Set<String> places(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			Precipitation precipitation = new Precipitation();
			precipitation.extract(minecraft.level, 1, minecraft.gameRenderer.mainCamera().position(), new WeatherRenderState());
			return precipitation.places();
		});
	}

	private static boolean falls(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			Precipitation precipitation = new Precipitation();
			WeatherRenderState state = new WeatherRenderState();
			precipitation.extract(minecraft.level, 1, minecraft.gameRenderer.mainCamera().position(), state);
			check(!state.rainColumns.isEmpty(), "there should be rain");
			return precipitation.allFall();
		});
	}

	private static SkyKind kind(TestServerContext server) {
		return server.computeOnServer(minecraft -> SkyState.of(minecraft).kind());
	}

	private static void biome(TestServerContext server, String biome) {
		for (int x = -48; x < 48; x += 32) {
			for (int z = -48; z < 80; z += 32) {
				server.runCommand("fillbiome " + x + " -64 " + z + " " + (x + 31) + " -40 " + (z + 31) + " " + biome);
			}
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
