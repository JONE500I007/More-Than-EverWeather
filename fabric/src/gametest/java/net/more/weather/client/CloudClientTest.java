package net.more.weather.client;

import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.cloud.CloudLayer;

/** Takes pictures of the clouds from below, between and above the layers. */
public class CloudClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!System.getProperty("more-than-everweather.test", "all").matches("all|clouds")) {
			return;
		}
		context.runOnClient(minecraft -> {
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			// Tests start without clouds.
			minecraft.options.cloudStatus().set(CloudStatus.FANCY);
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("time set noon");
			server.runCommand("gamemode spectator @a");
			world.getConnection().waitForChunksRender();

			int[] clear = views(context, server, "clear");
			server.runCommand("time set 12600");
			server.runCommand("tp @p 0.5 70 0.5 90 -12");
			context.waitTicks(30);
			context.takeScreenshot("clouds-sunset");
			server.runCommand("time set noon");

			for (CloudStatus status : new CloudStatus[] {CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY}) {
				context.runOnClient(minecraft -> minecraft.options.cloudStatus().set(status));
				context.waitTicks(15);
				context.takeScreenshot("clouds-option-" + status.name().toLowerCase(Locale.ROOT));
			}
			context.runOnClient(minecraft -> minecraft.options.improvedTransparency().set(!minecraft.options.improvedTransparency().get()));
			context.waitTicks(15);
			context.takeScreenshot("clouds-transparency");
			context.runOnClient(minecraft -> minecraft.options.improvedTransparency().set(!minecraft.options.improvedTransparency().get()));

			CompletableFuture<Void> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
			context.waitFor(minecraft -> reload.isDone(), 1200);
			context.waitFor(minecraft -> minecraft.gui.overlay() == null, 400);

			server.runCommand("tp @p 0.5 75 0.5 45 -20");
			context.runOnClient(minecraft -> minecraft.options.cloudStatus().set(CloudStatus.FANCY));
			for (int i = 0; i < 2; i++) {
				context.waitTicks(i == 0 ? 20 : 600);
				context.takeScreenshot("clouds-later-" + i);
			}

			server.runCommand("weather rain");
			context.waitTicks(130);
			int[] rain = views(context, server, "rain");
			server.runCommand("weather thunder");
			context.waitTicks(130);
			int[] storm = views(context, server, "storm");
			for (CloudLayer layer : CloudLayer.values()) {
				int i = layer.ordinal();
				MoreThanEverWeather.LOGGER.info("Boxes of {}: {} clear, {} rain, {} storm", layer, clear[i], rain[i], storm[i]);
				check(clear[i] > 0, layer + " should have clouds on a clear day");
				check(storm[i] > rain[i] && rain[i] > clear[i], layer + " should have more clouds in rain and the most in a storm");
			}

			server.runCommand("execute in minecraft:the_nether run tp @a 0 90 0");
			context.waitTicks(60);
			server.runCommand("execute in minecraft:overworld run tp @a 100000 70 -100000 0 -30");
			context.waitTicks(80);
			context.takeScreenshot("clouds-elsewhere");
			check(boxes(context)[0] > 0, "there should be clouds after coming back from the nether");
		}
	}

	private static int[] views(ClientGameTestContext context, TestServerContext server, String name) {
		int[] below = view(context, server, name + "-below", 70, -25);
		view(context, server, name + "-up", 70, -75);
		view(context, server, name + "-in", 205, 0);
		view(context, server, name + "-between", 262, 5);
		view(context, server, name + "-over", 400, 35);
		return below;
	}

	private static int[] view(ClientGameTestContext context, TestServerContext server, String name, int y, int pitch) {
		server.runCommand("tp @p 0.5 " + y + " 0.5 0 " + pitch);
		context.waitTicks(20);
		context.takeScreenshot("clouds-" + name);
		return boxes(context);
	}

	private static int[] boxes(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			CloudLayers layers = ((CloudLayers.Holder) minecraft.levelRenderer.cloudRenderer()).moreThanEverWeather$layers();
			return Arrays.stream(CloudLayer.values()).mapToInt(layers::boxes).toArray();
		});
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
