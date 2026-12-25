package net.more.weather.client;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Queue;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.phys.Vec3;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.wind.WindField.Wind;

/** Plays through the weather in a real world. The screenshots are for looking at; the checks fail the test. */
public class WindClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.options.particles().set(ParticleStatus.ALL));

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode spectator @a");
			world.getConnection().waitForChunksRender();
			context.runOnClient(WindClientTest::checkSprites);

			// Something to judge the slant and the shelter against.
			look(server, 0, 0);
			server.runCommand("execute at @p run fill ~6 ~-1 ~-3 ~6 ~5 ~3 minecraft:oak_planks");
			context.waitTicks(20);
			context.takeScreenshot("clear");

			streaks(context, server);

			server.runCommand("weather rain");
			context.waitTicks(130);
			for (int yaw = 0; yaw < 360; yaw += 90) {
				look(server, yaw, 0);
				context.waitTicks(3);
				context.takeScreenshot("rain-" + yaw);
			}
			for (int pitch : new int[] {-60, 60}) {
				look(server, 0, pitch);
				context.waitTicks(3);
				context.takeScreenshot("rain-pitch-" + pitch);
			}
			server.runCommand("weather thunder");
			context.waitTicks(130);
			look(server, 0, 0);
			context.waitTicks(3);
			context.takeScreenshot("storm-0");
			look(server, 90, 0);
			context.waitTicks(3);
			context.takeScreenshot("storm-90");
			check(count(context, WindStreakParticle.class) > 0, "a storm should bring lines of wind");
			check(count(context, WindParticle.class) == count(context, WindStreakParticle.class), "rain on grass should not raise dust");

			// A closed house, and then one that is open to the wind, seen from inside.
			server.runCommand("execute at @p run fill ~-3 ~-1 ~-3 ~3 ~4 ~3 minecraft:glass hollow");
			server.runCommand("execute at @p run fill ~-3 ~4 ~-3 ~3 ~4 ~3 minecraft:oak_planks");
			context.waitTicks(60);
			context.takeScreenshot("storm-indoors");
			server.runCommand("execute at @p run fill ~-2 ~ ~-3 ~2 ~3 ~-3 minecraft:air");
			look(server, 180, 0);
			context.waitTicks(20);
			context.takeScreenshot("storm-open-house");
			look(server, 0, 0);
			server.runCommand("execute at @p run fill ~-3 ~-1 ~-3 ~3 ~4 ~3 minecraft:air");

			biome(server, "minecraft:snowy_plains");
			context.waitTicks(60);
			context.takeScreenshot("snow-storm");
			server.runCommand("weather rain");
			context.waitTicks(130);
			context.takeScreenshot("snow-calm");

			biome(server, "minecraft:desert");
			server.runCommand("execute at @p positioned ~ -61 ~ run fill ~-24 ~ ~-24 ~24 ~ ~24 minecraft:sand");
			server.runCommand("weather thunder");
			context.waitTicks(150);
			context.takeScreenshot("desert-storm");
			check(count(context, WindParticle.class) > count(context, WindStreakParticle.class), "a dry storm on sand should raise dust");
			server.runCommand("weather rain");
			context.waitTicks(150);
			context.takeScreenshot("desert-rain");
			server.runCommand("weather clear");
			context.waitTicks(150);
			context.takeScreenshot("desert-clear");
			server.runCommand("weather thunder");
			context.waitTicks(130);

			context.runOnClient(minecraft -> minecraft.options.particles().set(ParticleStatus.MINIMAL));
			context.waitTicks(80);
			check(count(context, WindParticle.class) == 0, "minimal particles should turn the wind particles off");
			context.runOnClient(minecraft -> minecraft.options.particles().set(ParticleStatus.ALL));

			// Particles that are alive while the sprites are replaced must not break anything.
			context.waitTicks(20);
			java.util.concurrent.CompletableFuture<Void> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
			context.waitFor(minecraft -> reload.isDone(), 1200);
			context.waitFor(minecraft -> minecraft.gui.overlay() == null, 400);
			context.runOnClient(WindClientTest::checkSprites);
			context.waitTicks(60);
			context.takeScreenshot("after-reload");
			check(count(context, WindParticle.class) > 0, "wind particles should come back after a reload");

			server.runCommand("execute in minecraft:the_nether run tp @a 0 90 0");
			context.waitTicks(100);
			check(count(context, WindParticle.class) == 0, "there is no wind in the nether");

			// Leaves the player in the storm, next to the sand, in case the world is opened again.
			server.runCommand("execute in minecraft:overworld run tp @a 27 -58 0 90 0");
			context.waitTicks(100);
			context.takeScreenshot("storm-over-sand");
		}
	}

	/** The same kind of line seen from both sides, end on and at an angle. The curl has to be on top and lead the way. */
	private static void streaks(ClientGameTestContext context, TestServerContext server) {
		Wind wind = context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1));
		float along = (float) Math.toDegrees(Math.atan2(-wind.x(), wind.z()));
		MoreThanEverWeather.LOGGER.info("Wind {} blows towards yaw {}", wind, along);
		for (int turn : new int[] {-90, 90, 0, 45}) {
			look(server, along + turn, 0);
			context.waitTicks(30);
			context.runOnClient(minecraft -> {
				Vec3 eye = minecraft.gameRenderer.mainCamera().position();
				Vec3 view = Vec3.directionFromRotation(0, along + turn);
				for (int kind = 0; kind < 3; kind++) {
					WindEffects.addStreak(minecraft.level, kind, eye.x + view.x * 5, eye.y - 1.3 + kind * 1.3, eye.z + view.z * 5, wind);
				}
			});
			context.waitTicks(15);
			context.takeScreenshot("streaks-" + turn);
		}
	}

	private static void look(TestServerContext server, float yaw, float pitch) {
		server.runCommand("tp @p 0.5 -57 0.5 " + yaw + " " + pitch);
	}

	private static void biome(TestServerContext server, String biome) {
		server.runCommand("execute at @p run fillbiome ~-24 -62 ~-24 ~24 -52 ~24 " + biome);
	}

	private static void checkSprites(Minecraft minecraft) {
		for (WindSprites sprites : WindSprites.values()) {
			check(!sprites.get().isEmpty(), sprites + " has no frames");
			for (TextureAtlasSprite sprite : sprites.get()) {
				check(sprite.contents().name().getNamespace().equals(MoreThanEverWeather.MOD_ID), sprites + " has a missing texture");
			}
		}
	}

	private static long count(ClientGameTestContext context, Class<? extends Particle> type) {
		try {
			return context.computeOnClient(minecraft -> {
				Field groups = ParticleEngine.class.getDeclaredField("particles");
				Field particles = ParticleGroup.class.getDeclaredField("particles");
				groups.setAccessible(true);
				particles.setAccessible(true);
				long count = 0;
				for (Object group : ((Map<?, ?>) groups.get(minecraft.particleEngine)).values()) {
					count += ((Queue<?>) particles.get(group)).stream().filter(type::isInstance).count();
				}
				return count;
			});
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
