package net.more.weather.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.OptionInstance.CaptionBasedToString;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.cloud.CloudLook;

/**
 * What each player can set for themselves. It only changes what they see, so it is never sent anywhere. Kept in
 * {@code config/more-than-everweather.json}. Only used on the render thread.
 */
public final class Settings {
	static final String KEY = "options.more-than-everweather.";

	/** How much a setting can slow the game down. */
	enum Impact {
		NONE(ChatFormatting.GRAY),
		LOW(ChatFormatting.GREEN),
		MEDIUM(ChatFormatting.YELLOW),
		HIGH(ChatFormatting.RED);

		private final ChatFormatting color;

		Impact(ChatFormatting color) {
			this.color = color;
		}
	}

	/** Numbers of {@link CloudLook#detail()}. */
	public enum Detail {
		LOW, MEDIUM, HIGH, ULTRA
	}

	/** @param fix makes a value from the file valid */
	record Setting<T>(String name, OptionInstance<T> option, Codec<T> codec, T usual, UnaryOperator<T> fix) {
		T get() {
			return this.option.get();
		}

		void reset() {
			this.option.set(this.usual);
		}

		private void read(JsonObject json) {
			JsonElement value = json.get(this.name);
			if (value != null) {
				this.codec.parse(JsonOps.INSTANCE, value).ifSuccess(read -> this.option.set(this.fix.apply(read)))
						.ifError(error -> MoreThanEverWeather.LOGGER.warn("Setting {} is not valid: {}", this.name, error.message()));
			}
		}

		private void write(JsonObject json) {
			this.codec.encodeStart(JsonOps.INSTANCE, this.get()).ifSuccess(value -> json.add(this.name, value));
		}
	}

	private static final List<Setting<?>> ALL = new ArrayList<>();

	static final Setting<Integer> DISTANCE_BOOST = percent("distance_boost", 100, 200, 100, Impact.HIGH);
	static final Setting<Integer> STORM_PARTICLES = percent("storm_particles", 100, 300, 200, Impact.HIGH);

	static final Setting<Integer> STORM_FOG = percent("storm_fog", 0, 100, 100, Impact.NONE);
	static final Setting<Integer> FOG_DISTANCE = number("fog_distance", 4, 16, 1, 4, Impact.NONE,
			(caption, value) -> Options.genericValueLabel(caption, Component.translatable("options.chunks", value)));

	static final Setting<Integer> WIND_LINES = percent("wind_lines", 0, 300, 100, Impact.LOW);
	static final Setting<Integer> WIND_LINE_OPACITY = percent("wind_line_opacity", 10, 100, 80, Impact.NONE);
	static final Setting<Integer> WIND_LINE_DISTANCE = blocks("wind_line_distance", 8, 64, 4, 24, Impact.NONE);

	static final Setting<Integer> RAIN_AMOUNT = percent("rain_amount", 0, 100, 100, Impact.MEDIUM);
	static final Setting<Integer> RAIN_OPACITY = percent("rain_opacity", 10, 100, 100, Impact.NONE);
	static final Setting<Integer> RAIN_SLANT = percent("rain_slant", 0, 100, 100, Impact.LOW);
	static final Setting<Integer> SPLASHES = percent("splashes", 0, 300, 100, Impact.MEDIUM);
	static final Setting<Integer> SPLASH_DISTANCE = blocks("splash_distance", 16, 128, 4, 72, Impact.MEDIUM);
	static final Setting<Boolean> DROPLETS = toggle("droplets", Impact.LOW);
	static final Setting<Boolean> RIPPLES = toggle("ripples", Impact.LOW);

	static final Setting<Integer> SNOW_AMOUNT = percent("snow_amount", 0, 100, 100, Impact.MEDIUM);
	static final Setting<Integer> SNOW_OPACITY = percent("snow_opacity", 10, 100, 100, Impact.NONE);
	static final Setting<Integer> SNOW_SLANT = percent("snow_slant", 0, 100, 100, Impact.LOW);
	static final Setting<Integer> SNOWFLAKES = percent("snowflakes", 0, 300, 100, Impact.MEDIUM);
	static final Setting<Integer> SNOWFLAKE_DISTANCE = blocks("snowflake_distance", 8, 64, 2, 22, Impact.MEDIUM);
	static final Setting<Integer> SNOWFLAKE_TIME = number("snowflake_time", 0, 15, 1, 3, Impact.MEDIUM,
			(caption, value) -> Options.genericValueLabel(caption, Component.translatable(KEY + "seconds", value)));
	static final Setting<Boolean> BLOWING_SNOW = toggle("blowing_snow", Impact.LOW);

	static final Setting<Integer> DUST_AMOUNT = percent("dust_amount", 0, 300, 100, Impact.MEDIUM);
	static final Setting<Integer> DUST_DISTANCE = blocks("dust_distance", 12, 64, 4, 24, Impact.MEDIUM);
	static final Setting<Integer> DUST_SIZE = percent("dust_size", 50, 200, 100, Impact.LOW);
	static final Setting<Integer> DUST_OPACITY = percent("dust_opacity", 10, 100, 100, Impact.NONE);
	static final Setting<Boolean> DUST_CLOUDS = toggle("dust_clouds", Impact.LOW);
	static final Setting<Boolean> DUST_STREAKS = toggle("dust_streaks", Impact.LOW);

	static final Setting<Boolean> NEW_CLOUDS = toggle("new_clouds", Impact.MEDIUM);
	static final Setting<Detail> CLOUD_DETAIL = add("cloud_detail", new OptionInstance.Enum<>(List.of(Detail.values()), Codec.STRING.xmap(Settings::detail, Settings::name)),
			Codec.STRING.xmap(Settings::detail, Settings::name), Detail.HIGH, UnaryOperator.identity(), Impact.HIGH,
			(caption, value) -> Component.translatable(KEY + "detail." + name(value)));
	static final Setting<Integer> CLOUD_AMOUNT = percent("cloud_amount", 0, 200, 100, Impact.MEDIUM);
	static final Setting<Integer> CLOUD_THICKNESS = percent("cloud_thickness", 50, 250, 100, Impact.LOW);
	static final Setting<Integer> CLOUD_OPACITY = percent("cloud_opacity", 20, 250, 100, Impact.NONE);
	static final Setting<Integer> CLOUD_SPEED = percent("cloud_speed", 0, 300, 100, Impact.NONE);
	static final Setting<Integer> CLOUD_HEIGHT = number("cloud_height", -100, 200, 10, 0, Impact.NONE,
			(caption, value) -> Options.genericValueLabel(caption, Component.translatable("options.blocks", value > 0 ? "+" + value : value)));
	static final Setting<Boolean> LOW_CLOUDS = toggle("low_clouds", Impact.LOW);
	static final Setting<Boolean> HIGH_CLOUDS = toggle("high_clouds", Impact.LOW);

	static final Setting<Integer> PLANT_SWAY = percent("plant_sway", 0, 200, 100, Impact.NONE);
	static final Setting<Integer> FLYING_LEAVES = percent("flying_leaves", 0, 200, 100, Impact.LOW);
	static final Setting<Integer> LEAF_SWAY = percent("leaf_sway", 0, 200, 100, Impact.NONE);

	/** One choice for the speed of the game. They leave settings alone that are only a matter of taste. */
	enum Preset {
		LOW, MEDIUM, DEFAULT, ULTRA
	}

	private record Choice<T>(Function<Options, OptionInstance<T>> option, List<T> values) {
		private boolean is(Options options, Preset preset) {
			return Objects.equals(this.option.apply(options).get(), this.values.get(preset.ordinal()));
		}

		private void choose(Options options, Preset preset) {
			this.option.apply(options).set(this.values.get(preset.ordinal()));
		}
	}

	private static final List<Choice<?>> CHOICES = List.of(
			new Choice<>(Options::cloudStatus, List.of(CloudStatus.FAST, CloudStatus.FANCY, CloudStatus.FANCY, CloudStatus.FANCY)),
			new Choice<>(Options::cloudRange, List.of(48, 96, 128, 128)),
			new Choice<>(Options::weatherRadius, List.of(5, 8, 10, 10)),
			choice(DISTANCE_BOOST, 100, 100, 150),
			choice(STORM_PARTICLES, 100, 150, 300),
			choice(WIND_LINES, 50, 100, 150),
			choice(RAIN_AMOUNT, 70, 100, 100),
			choice(SPLASHES, 30, 60, 200),
			choice(SPLASH_DISTANCE, 24, 48, 128),
			choice(DROPLETS, false, true, true),
			choice(SNOW_AMOUNT, 70, 100, 100),
			choice(SNOWFLAKES, 30, 60, 150),
			choice(SNOWFLAKE_DISTANCE, 12, 18, 32),
			choice(SNOWFLAKE_TIME, 1, 2, 5),
			choice(DUST_AMOUNT, 40, 70, 200),
			choice(DUST_DISTANCE, 16, 20, 40),
			choice(DUST_CLOUDS, false, true, true),
			choice(CLOUD_DETAIL, Detail.LOW, Detail.MEDIUM, Detail.ULTRA));

	static {
		load();
	}

	/** For tests. */
	static List<Setting<?>> all() {
		return ALL;
	}

	private Settings() {
	}

	private static <T> Choice<T> choice(Setting<T> setting, T low, T medium, T ultra) {
		return new Choice<>(options -> setting.option, List.of(low, medium, setting.usual, ultra));
	}

	static boolean isChosen(Preset preset) {
		Options options = Minecraft.getInstance().options;
		return CHOICES.stream().allMatch(choice -> choice.is(options, preset));
	}

	static void choose(Preset preset) {
		CHOICES.forEach(choice -> choice.choose(Minecraft.getInstance().options, preset));
	}

	/** A percentage as a factor. */
	static double factor(Setting<Integer> setting) {
		return setting.get() / 100.0;
	}

	/** @param amount part of the usual clouds that the weather has */
	static CloudLook cloudLook(double amount) {
		return new CloudLook(amount * factor(CLOUD_AMOUNT), factor(CLOUD_THICKNESS), factor(CLOUD_OPACITY), CLOUD_DETAIL.get().ordinal());
	}

	private static Setting<Integer> percent(String name, int min, int max, int usual, Impact impact) {
		return number(name, min, max, 10, usual, impact, Settings::percentLabel);
	}

	static Component percentLabel(Component caption, int value) {
		return value == 0 ? Options.genericValueLabel(caption, CommonComponents.OPTION_OFF) : Component.translatable("options.percent_value", caption, value);
	}

	private static Setting<Integer> blocks(String name, int min, int max, int step, int usual, Impact impact) {
		return number(name, min, max, step, usual, impact, (caption, value) -> Options.genericValueLabel(caption, Component.translatable("options.blocks", value)));
	}

	private static Setting<Integer> number(String name, int min, int max, int step, int usual, Impact impact, CaptionBasedToString<Integer> label) {
		OptionInstance.ValueSet<Integer> values = new OptionInstance.IntRange(0, (max - min) / step).xmap(place -> min + place * step, value -> (value - min) / step, true);
		return add(name, values, Codec.INT, usual, value -> min + Math.round((Math.clamp(value, min, max) - min) / (float) step) * step, impact, label);
	}

	private static Setting<Boolean> toggle(String name, Impact impact) {
		return add(name, OptionInstance.BOOLEAN_VALUES, Codec.BOOL, true, UnaryOperator.identity(), impact, OptionInstance.BOOLEAN_TO_STRING);
	}

	private static <T> Setting<T> add(String name, OptionInstance.ValueSet<T> values, Codec<T> codec, T usual, UnaryOperator<T> fix, Impact impact, CaptionBasedToString<T> label) {
		// Put together when it is shown, because this class can be loaded before the language. The label of a number starts with the name
		// of the setting, which is left out here.
		OptionInstance<T> option = new OptionInstance<>(KEY + name, ignored -> tooltip(name, impact, label.toString(Component.empty(), usual).getString().replaceFirst("^: ", "")), label, values, codec, usual, OptionInstance.NO_ACTION);
		Setting<T> setting = new Setting<>(name, option, codec, usual, fix);
		ALL.add(setting);
		return setting;
	}

	static Tooltip tooltip(String name, Impact impact, String usual) {
		MutableComponent text = Component.translatable(KEY + name + ".tooltip");
		text.append("\n\n").append(Component.translatable(KEY + "impact", Component.translatable(KEY + "impact." + name(impact)).withStyle(impact.color)).withStyle(ChatFormatting.GRAY));
		if (!usual.isEmpty()) {
			text.append("\n").append(Component.translatable(KEY + "default", usual).withStyle(ChatFormatting.GRAY));
		}
		return Tooltip.create(text);
	}

	static String name(Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT);
	}

	private static Detail detail(String name) {
		for (Detail detail : Detail.values()) {
			if (name(detail).equals(name)) {
				return detail;
			}
		}
		return Detail.HIGH;
	}

	static Path file() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(MoreThanEverWeather.MOD_ID + ".json");
	}

	static void load() {
		Path file = file();
		if (!Files.exists(file)) {
			return;
		}
		try {
			JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			ALL.forEach(setting -> setting.read(json));
		} catch (IOException | JsonParseException | IllegalStateException e) {
			MoreThanEverWeather.LOGGER.warn("Could not read the settings in {}", file, e);
		}
	}

	static void save() {
		JsonObject json = new JsonObject();
		ALL.forEach(setting -> setting.write(json));
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
		} catch (IOException e) {
			MoreThanEverWeather.LOGGER.error("Could not save the settings to {}", file, e);
		}
	}
}
