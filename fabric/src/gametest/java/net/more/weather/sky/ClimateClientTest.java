package net.more.weather.sky;

import java.nio.file.Files;
import java.nio.file.Path;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.client.ClientWind;
import net.more.weather.sky.Climate.Draw;
import net.more.weather.wind.WindField.Wind;

/** Sleeps through nights and lets the weather change by itself. */
public class ClimateClientTest implements FabricClientGameTest {
	private static final Climate DRY_MORNINGS = climate(0, 0);

	private static Climate climate(double storms, double rainAfterSleep) {
		Climate usual = Climate.USUAL;
		return new Climate(usual.wind(), usual.clouds(), usual.rain(), storms, rainAfterSleep, usual.shortest(), usual.longest());
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!System.getProperty("more-than-everweather.test", "all").matches("all|climate")) {
			return;
		}
		context.runOnClient(minecraft -> minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
		TestWorldSave save;
		Draw last;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_weather true");
			server.runCommand("gamerule minecraft:advance_time true");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @p 0.5 -60 0.5");
			server.runCommand("setblock 2 -60 1 minecraft:red_bed[part=foot,facing=south]");
			server.runCommand("setblock 2 -60 2 minecraft:red_bed[part=head,facing=south]");
			context.waitTicks(40);
			Draw first = draw(server);
			check(first.wind() >= 0 && first.clouds() >= 0, "a new world should have drawn its weather, but has " + first);
			check(Files.exists(server.computeOnServer(minecraft -> minecraft.getServerDirectory().resolve("config").resolve("more-than-everweather-world.json"))), "the rarities should be in a file");
			sameForPlayer(context, server);

			// The first morning is dry and the next one is wet. After that the rain of the game ends as always.
			setClimate(server, DRY_MORNINGS);
			sleep(context, server);
			check(!raining(server), "it should be dry in the morning");
			Draw second = draw(server);
			check(!second.equals(first), "everything should be drawn again after sleeping");
			setClimate(server, climate(0, 1));
			sleep(context, server);
			context.waitTicks(130);
			check(raining(server), "it should rain in the morning");
			check(context.computeOnClient(minecraft -> minecraft.level.getRainLevel(1)) == 1, "the player should see the rain");
			check(draw(server).clouds() > 0.6, "there should be enough clouds for the rain");
			context.waitTicks(420);
			sameForPlayer(context, server);
			context.takeScreenshot("climate-wet-morning");
			setClimate(server, DRY_MORNINGS);
			sleep(context, server);
			check(!raining(server), "sleeping should end the rain");

			// It changes by itself, but not when the game rule has stopped the weather.
			Draw before = draw(server);
			server.runOnServer(minecraft -> SkyState.of(minecraft).changeNow());
			context.waitTicks(5);
			check(!draw(server).equals(before), "the weather should change when its time is over");
			server.runCommand("gamerule minecraft:advance_weather false");
			before = draw(server);
			server.runOnServer(minecraft -> SkyState.of(minecraft).changeNow());
			context.waitTicks(5);
			check(draw(server).equals(before), "the weather should stay when the game rule says so");
			server.runCommand("gamerule minecraft:advance_weather true");

			// Thunderstorms of the game can turn into the worst kind, but not those of a command.
			setClimate(server, climate(1, 0));
			server.runCommand("weather thunder");
			context.waitTicks(5);
			check(kind(server) == SkyKind.NORMAL, "a command should bring the weather that it says");
			server.runCommand("weather clear");
			context.waitTicks(5);
			server.runOnServer(minecraft -> {
				var weather = minecraft.overworld().getWeatherData();
				weather.setClearWeatherTime(0);
				weather.setRainTime(10000);
				weather.setThunderTime(10000);
				weather.setRaining(true);
				weather.setThundering(true);
			});
			context.waitTicks(5);
			check(kind(server) == SkyKind.STORM, "a thunderstorm should have become a storm");
			server.runCommand("weather clear");
			context.waitTicks(5);
			last = draw(server);
		}
		try (TestSingleplayerContext world = save.open()) {
			context.waitTicks(40);
			check(draw(world.getServer()).equals(last), "the weather should be the same after opening the world again");
			sameForPlayer(context, world.getServer());
		}
	}

	private static void sleep(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set midnight");
		context.waitTicks(10);
		server.runOnServer(minecraft -> {
			ServerPlayer player = minecraft.getPlayerList().getPlayers().getFirst();
			// The same as a right click.
			BlockPos bed = new BlockPos(2, -60, 2);
			player.level().getBlockState(bed).useWithoutItem(player.level(), player, new BlockHitResult(Vec3.atCenterOf(bed), Direction.UP, bed, false));
			check(player.isSleeping(), "the player should be asleep");
		});
		context.waitTicks(125);
		check(!server.computeOnServer(minecraft -> minecraft.getPlayerList().getPlayers().getFirst().isSleeping()), "the player should be awake again");
		context.waitTicks(5);
		MoreThanEverWeather.LOGGER.info("Climate after sleeping: {}, raining {}", draw(server), raining(server));
	}

	/** The amounts only sway a little around what the server has drawn. */
	private static void sameForPlayer(ClientGameTestContext context, TestServerContext server) {
		double drawn = draw(server).wind();
		Wind wind = context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1));
		check(Math.abs(wind.strength() - drawn) < 0.05, "the player should have the wind of the server, " + drawn + ", but has " + wind.strength());
	}

	private static void setClimate(TestServerContext server, Climate climate) {
		server.runOnServer(minecraft -> SkyState.of(minecraft).setClimate(climate));
	}

	private static Draw draw(TestServerContext server) {
		return server.computeOnServer(minecraft -> SkyState.of(minecraft).draw());
	}

	private static SkyKind kind(TestServerContext server) {
		return server.computeOnServer(minecraft -> SkyState.of(minecraft).kind());
	}

	private static boolean raining(TestServerContext server) {
		return server.computeOnServer(minecraft -> minecraft.overworld().getWeatherData().isRaining());
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
