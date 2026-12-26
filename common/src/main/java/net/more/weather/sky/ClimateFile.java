package net.more.weather.sky;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.sky.Climate.Level;

/** Lets the owner of a world change how rare weather is, in {@code config/more-than-everweather-world.json}. Read when a world is opened. */
final class ClimateFile {
	private ClimateFile() {
	}

	static Climate read(MinecraftServer server) {
		Path file = server.getServerDirectory().resolve("config").resolve(MoreThanEverWeather.MOD_ID + "-world.json");
		try {
			if (Files.exists(file)) {
				return parse(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
			}
			Files.createDirectories(file.getParent());
			Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(write(Climate.USUAL)) + "\n");
		} catch (IOException | JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException e) {
			MoreThanEverWeather.LOGGER.warn("Could not use {}, so weather is as rare as usual", file, e);
		}
		return Climate.USUAL;
	}

	private static JsonObject write(Climate climate) {
		JsonObject json = new JsonObject();
		json.add("wind", weights(climate.wind()));
		json.add("clouds_when_dry", weights(climate.clouds()));
		json.add("rain_or_snow", weights(climate.rain()));
		json.addProperty("storm_percent_of_thunderstorms", climate.stormChance() * 100);
		json.addProperty("rain_percent_after_sleep", climate.rainAfterSleep() * 100);
		json.addProperty("minutes_between_changes_min", climate.shortest());
		json.addProperty("minutes_between_changes_max", climate.longest());
		return json;
	}

	private static JsonObject weights(List<Level> levels) {
		JsonObject json = new JsonObject();
		levels.forEach(level -> json.addProperty(level.name(), level.weight()));
		return json;
	}

	/** Whatever is missing stays as usual. */
	private static Climate parse(JsonObject json) {
		Climate usual = Climate.USUAL;
		double shortest = Math.max(0.1, number(json, "minutes_between_changes_min", usual.shortest()));
		return new Climate(levels(json, "wind", usual.wind()), levels(json, "clouds_when_dry", usual.clouds()), levels(json, "rain_or_snow", usual.rain()),
				Math.clamp(number(json, "storm_percent_of_thunderstorms", usual.stormChance() * 100) / 100, 0, 1),
				Math.clamp(number(json, "rain_percent_after_sleep", usual.rainAfterSleep() * 100) / 100, 0, 1),
				shortest, Math.max(shortest, number(json, "minutes_between_changes_max", usual.longest())));
	}

	private static List<Level> levels(JsonObject json, String name, List<Level> usual) {
		if (!json.has(name)) {
			return usual;
		}
		JsonObject weights = json.getAsJsonObject(name);
		List<Level> levels = usual.stream().map(level -> level.withWeight(Math.max(0, number(weights, level.name(), level.weight())))).toList();
		return levels.stream().allMatch(level -> level.weight() == 0) ? usual : levels;
	}

	private static double number(JsonObject json, String name, double usual) {
		return json.has(name) ? json.get(name).getAsDouble() : usual;
	}
}
