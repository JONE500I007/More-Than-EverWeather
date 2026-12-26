package net.more.weather.client;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.client.Settings.Preset;
import net.more.weather.client.Settings.Setting;

/** Uses the settings screen like a player, and looks at what the settings do in a storm. */
public class SettingsClientTest implements FabricClientGameTest {
	private static final String[] PAGES = {"general", "wind", "rain", "snow", "dust", "clouds", "fog", "plants"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!System.getProperty("more-than-everweather.test", "all").matches("all|settings")) {
			return;
		}
		Quiet.mute(context);
		context.runOnClient(minecraft -> {
			minecraft.options.particles().set(ParticleStatus.ALL);
			Settings.choose(Preset.DEFAULT);
			check(Settings.isChosen(Preset.DEFAULT), "the default preset should be the one in use");
		});
		int usualScale = context.computeOnClient(minecraft -> minecraft.options.guiScale().get());
		screen(context);
		context.runOnClient(minecraft -> {
			minecraft.options.guiScale().set(usualScale);
			minecraft.resizeGui();
		});

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			weather(context, world);
		} finally {
			context.runOnClient(minecraft -> {
				Settings.choose(Preset.DEFAULT);
				all().forEach(Setting::reset);
				Settings.save();
			});
		}
	}

	private static void screen(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.gui.setScreen(new OptionsScreen(new TitleScreen(), minecraft.options)));
		context.waitTicks(5);
		context.takeScreenshot("settings-button");
		press(context, "More Than EverWeather Settings");
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof SettingsScreen), "the button should open the settings");

		// As large as the buttons can be in this window, where the least fits on the screen.
		context.runOnClient(minecraft -> {
			minecraft.options.guiScale().set(2);
			minecraft.resizeGui();
		});
		for (String page : PAGES) {
			press(context, Component.translatable(Settings.KEY + "page." + page).getString());
			context.takeScreenshot("settings-" + page);
		}

		// Off here is off in the game.
		press(context, "Clouds", 0);
		press(context, "Clouds: Fancy");
		check(context.computeOnClient(minecraft -> minecraft.options.cloudStatus().get()) != CloudStatus.FANCY, "the clouds of the game should have changed");
		for (int i = 0; i < 2 && context.computeOnClient(minecraft -> minecraft.options.cloudStatus().get()) != CloudStatus.OFF; i++) {
			press(context, "Clouds: ");
		}
		check(context.computeOnClient(minecraft -> minecraft.options.cloudStatus().get()) == CloudStatus.OFF, "clouds should be off in the game as well");
		// With the explanation that comes up under the mouse.
		point(context, "Thickness", 0);
		context.waitTicks(20);
		context.takeScreenshot("settings-tooltip");
		press(context, "Reset This Page");
		check(context.computeOnClient(minecraft -> minecraft.options.cloudStatus().get()) == CloudStatus.FANCY, "resetting the page should bring the clouds back");

		// A setting that is on two pages must not get its old value back from the other one.
		context.runOnClient(minecraft -> Settings.RAIN_SLANT.option().set(50));
		press(context, "Rain", 0);
		press(context, "Wind", 0);
		press(context, "Rain", 0);
		check(context.computeOnClient(minecraft -> Settings.RAIN_SLANT.get()) == 50, "changing pages should not change settings");
		press(context, "Reset This Page");
		check(context.computeOnClient(minecraft -> Settings.RAIN_SLANT.get()) == 100, "the page should be reset");

		press(context, "General", 0);
		press(context, "Low");
		context.runOnClient(minecraft -> {
			check(Settings.isChosen(Preset.LOW), "the low preset should be in use");
			check(minecraft.options.cloudStatus().get() == CloudStatus.FAST, "the low preset should change the clouds of the game");
		});
		context.takeScreenshot("settings-low");
		context.runOnClient(minecraft -> Settings.SPLASHES.option().set(200));
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> widget(minecraft, "Low", 0).active), "a preset can be chosen again after a setting was changed");
		press(context, "Low");
		check(context.computeOnClient(minecraft -> Settings.SPLASHES.get()) == 30, "the preset should set it back");
		press(context, "Done");
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof OptionsScreen), "done should go back");

		// The file is read again when the game starts.
		context.runOnClient(minecraft -> {
			try {
				String saved = Files.readString(Settings.file());
				check(JsonParser.parseString(saved).getAsJsonObject().get("splashes").getAsInt() == 30, "the settings should be saved, but the file has " + saved);
				all().forEach(Setting::reset);
				Settings.load();
				check(Settings.SPLASHES.get() == 30 && Settings.CLOUD_DETAIL.get() == Settings.Detail.LOW, "the settings should be read");
				Files.writeString(Settings.file(), "{\"splashes\": 9999, \"dust_size\": 73, \"droplets\": \"maybe\"}");
				Settings.load();
				check(Settings.SPLASHES.get() == 300 && Settings.DUST_SIZE.get() == 70, "values that are not possible should be moved to the nearest one");
				Files.writeString(Settings.file(), "not json {");
				Settings.load();
			} catch (java.io.IOException e) {
				throw new AssertionError(e);
			}
			all().forEach(Setting::reset);
		});
	}

	private static void weather(ClientGameTestContext context, TestSingleplayerContext world) {
		TestServerContext server = world.getServer();
		server.runCommand("gamerule minecraft:send_command_feedback false");
		server.runCommand("gamerule minecraft:advance_weather true");
		server.runCommand("time set noon");
		server.runCommand("gamemode spectator @a");
		server.runCommand("forceload add -48 -48 48 80");
		context.waitTicks(20);
		// One half is stone in the rain, and the other is snow.
		for (int x = -48; x < 48; x += 32) {
			server.runCommand("fill " + x + " -61 -48 " + (x + 31) + " -61 80 minecraft:stone");
		}
		for (int z = -48; z < 80; z += 32) {
			server.runCommand("fillbiome 0 -64 " + z + " 31 -40 " + (z + 31) + " minecraft:snowy_plains");
			server.runCommand("fillbiome 32 -64 " + z + " 48 -40 " + (z + 31) + " minecraft:snowy_plains");
		}
		world.getConnection().waitForChunksRender();
		server.runCommand("tp @p 0.5 -56.5 -4 0 -5");
		server.runCommand("weather storm");
		context.waitTicks(200);

		int[] particles = new int[Preset.values().length];
		for (Preset preset : Preset.values()) {
			context.runOnClient(minecraft -> Settings.choose(preset));
			context.waitTicks(200);
			particles[preset.ordinal()] = measure(context, Settings.name(preset));
		}
		check(particles[0] < particles[1] && particles[1] < particles[2] && particles[2] < particles[3], "each preset should have more particles than the last one");

		// Everything as far up as it goes.
		context.runOnClient(minecraft -> {
			Settings.choose(Preset.ULTRA);
			for (Setting<Integer> setting : List.of(Settings.DISTANCE_BOOST, Settings.STORM_PARTICLES, Settings.WIND_LINES, Settings.SPLASHES, Settings.SPLASH_DISTANCE, Settings.SNOWFLAKES, Settings.SNOWFLAKE_DISTANCE,
					Settings.SNOWFLAKE_TIME, Settings.DUST_AMOUNT, Settings.DUST_DISTANCE, Settings.DUST_SIZE, Settings.CLOUD_AMOUNT, Settings.CLOUD_THICKNESS, Settings.CLOUD_OPACITY, Settings.CLOUD_SPEED,
					Settings.CLOUD_HEIGHT, Settings.PLANT_SWAY, Settings.LEAF_SWAY)) {
				setting.option().set(setting.fix().apply(Integer.MAX_VALUE / 2));
			}
		});
		context.waitTicks(200);
		measure(context, "most");

		// And as far down.
		context.runOnClient(minecraft -> {
			for (Setting<Integer> setting : List.of(Settings.DISTANCE_BOOST, Settings.WIND_LINES, Settings.RAIN_AMOUNT, Settings.SNOW_AMOUNT, Settings.SPLASHES, Settings.SNOWFLAKES, Settings.SNOWFLAKE_TIME,
					Settings.DUST_AMOUNT, Settings.CLOUD_AMOUNT, Settings.CLOUD_SPEED, Settings.PLANT_SWAY, Settings.LEAF_SWAY)) {
				setting.option().set(setting.fix().apply(Integer.MIN_VALUE / 2));
			}
		});
		// Snowflakes that already lie there may take half a minute to melt.
		context.waitTicks(560);
		int left = measure(context, "least");
		check(left == 0, "nothing should be left when everything is off, but there are " + left + " particles");
		check(strips(context) == 0, "no rain or snow should fall");

		// The clouds of a clear day.
		server.runCommand("weather clear");
		server.runCommand("tp @p 0.5 60 -4 0 -18");
		cloud(context, "usual", () -> { });
		cloud(context, "less", () -> Settings.CLOUD_AMOUNT.option().set(40));
		cloud(context, "more", () -> Settings.CLOUD_AMOUNT.option().set(200));
		cloud(context, "thick", () -> Settings.CLOUD_THICKNESS.option().set(250));
		cloud(context, "faint", () -> Settings.CLOUD_OPACITY.option().set(40));
		cloud(context, "game", () -> Settings.NEW_CLOUDS.option().set(false));
	}

	private static void cloud(ClientGameTestContext context, String name, Runnable change) {
		context.runOnClient(minecraft -> {
			Settings.choose(Preset.DEFAULT);
			all().forEach(Setting::reset);
			change.run();
		});
		context.waitTicks(name.equals("usual") ? 160 : 40);
		context.takeScreenshot("settings-clouds-" + name);
	}

	private static int measure(ClientGameTestContext context, String name) {
		context.takeScreenshot("settings-storm-" + name);
		int count = context.computeOnClient(minecraft -> Integer.parseInt(minecraft.particleEngine.countParticles().replaceFirst(".* ", "")));
		double time = context.computeOnClient(minecraft -> {
			Precipitation precipitation = new Precipitation();
			long start = System.nanoTime();
			for (int i = 0; i < 100; i++) {
				precipitation.extract(minecraft.level, 1, minecraft.gameRenderer.mainCamera().position(), new WeatherRenderState());
			}
			return (System.nanoTime() - start) / 100 / 1e6;
		});
		MoreThanEverWeather.LOGGER.info("Settings {}: {} particles, {} strips in {} ms, {} fps", name, count, strips(context), time, context.computeOnClient(Minecraft::getFps));
		return count;
	}

	private static int strips(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			WeatherRenderState state = new WeatherRenderState();
			new Precipitation().extract(minecraft.level, 1, minecraft.gameRenderer.mainCamera().position(), state);
			return state.rainColumns.size() + state.snowColumns.size();
		});
	}

	private static List<Setting<?>> all() {
		return Settings.all();
	}

	private static void press(ClientGameTestContext context, String label) {
		press(context, label, 0);
	}

	private static void press(ClientGameTestContext context, String label, int index) {
		point(context, label, index);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	/** Moves the mouse to the middle of a widget. */
	private static void point(ClientGameTestContext context, String label, int index) {
		double[] place = context.computeOnClient(minecraft -> {
			AbstractWidget widget = widget(minecraft, label, index);
			double scale = minecraft.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(place[0], place[1]);
		context.waitTicks(1);
	}

	/** The first widget whose text starts with this. */
	private static AbstractWidget widget(Minecraft minecraft, String label, int index) {
		List<AbstractWidget> found = new ArrayList<>();
		collect(minecraft.gui.screen(), label, found);
		check(found.size() > index, "there should be a button " + label);
		return found.get(index);
	}

	private static void collect(ContainerEventHandler parent, String label, List<AbstractWidget> found) {
		for (GuiEventListener child : parent.children()) {
			if (child instanceof AbstractWidget widget && (widget instanceof CycleButton<?> || !(child instanceof ContainerEventHandler)) && widget.getMessage().getString().startsWith(label)) {
				found.add(widget);
			}
			if (child instanceof ContainerEventHandler container) {
				collect(container, label, found);
			}
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
