package net.more.weather.sky;

import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.TimeArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.valueproviders.IntProvider;

import net.more.weather.wind.WindField.Wind;

/** Adds more kinds of weather to {@code /weather}, and the commands {@code /wind} and {@code /sky}. */
public final class SkyCommands {
	/** In steps of 45 degrees, in the way that {@link SkyState#direction} counts. */
	private static final List<String> DIRECTIONS = List.of("east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast");

	private SkyCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		// The game has a command of this name already, and gets these as well.
		LiteralArgumentBuilder<CommandSourceStack> weather = Commands.literal("weather").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
		for (SkyKind kind : SkyKind.values()) {
			if (kind != SkyKind.NORMAL) {
				weather.then(Commands.literal(kind.id())
						.executes(context -> setWeather(context.getSource(), kind, -1))
						.then(Commands.argument("duration", TimeArgument.time(1))
								.executes(context -> setWeather(context.getSource(), kind, IntegerArgument.getInteger(context, "duration")))));
			}
		}
		dispatcher.register(weather);
		registerSky(dispatcher);

		LiteralArgumentBuilder<CommandSourceStack> direction = Commands.literal("direction").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
		for (int i = 0; i < DIRECTIONS.size(); i++) {
			float degrees = i * 45;
			direction.then(Commands.literal(DIRECTIONS.get(i)).executes(context -> setWind(context.getSource(), SkyState.of(context.getSource().getServer()).strength(), degrees)));
		}
		dispatcher.register(Commands.literal("wind")
				.executes(context -> tellWind(context.getSource()))
				.then(Commands.literal("set").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.then(Commands.argument("percent", FloatArgument.floatArg(0, 100))
								.executes(context -> setStrength(context.getSource(), FloatArgument.getFloat(context, "percent") / 100))))
				.then(Commands.literal("speed").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.then(Commands.argument("blocks_per_second", FloatArgument.floatArg(0, (float) SkyWind.STRONGEST))
								.executes(context -> setStrength(context.getSource(), FloatArgument.getFloat(context, "blocks_per_second") / (float) SkyWind.STRONGEST))))
				.then(direction)
				.then(Commands.literal("auto").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.executes(context -> {
							SkyState.of(context.getSource().getServer()).setWind(context.getSource().getServer(), SkyWind.AUTO, SkyWind.AUTO);
							context.getSource().sendSuccess(() -> text("commands.more-than-everweather.wind.auto", "The wind follows the weather again"), true);
							return 1;
						})));
	}

	/** How much rain, wind and clouds there are, all in percent. */
	private static void registerSky(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("sky")
				.executes(context -> tellSky(context.getSource()))
				.then(dial("rain", SkyCommands::setRain))
				// Another name for the same amount, which falls as snow where it is cold.
				.then(dial("snow", SkyCommands::setRain))
				.then(dial("wind", (source, amount) -> SkyState.of(source.getServer()).setWind(source.getServer(), amount, SkyState.of(source.getServer()).direction())))
				.then(dial("clouds", (source, amount) -> SkyState.of(source.getServer()).setClouds(source.getServer(), amount)))
				.then(Commands.literal("auto").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).executes(context -> {
					MinecraftServer server = context.getSource().getServer();
					SkyState state = SkyState.of(server);
					state.setRain(server, SkyWind.AUTO);
					state.setWind(server, SkyWind.AUTO, SkyWind.AUTO);
					state.setClouds(server, SkyWind.AUTO);
					context.getSource().sendSuccess(() -> text("commands.more-than-everweather.sky.auto", "Rain, wind and clouds change by themselves again"), true);
					return 1;
				})));
	}

	private interface Setter {
		void set(CommandSourceStack source, float amount);
	}

	private static LiteralArgumentBuilder<CommandSourceStack> dial(String name, Setter setter) {
		return Commands.literal(name).requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("auto").executes(context -> {
					setter.set(context.getSource(), SkyWind.AUTO);
					context.getSource().sendSuccess(() -> text("commands.more-than-everweather.sky." + name + ".auto", "The " + name + " changes by itself again"), true);
					return 1;
				}))
				.then(Commands.argument("percent", FloatArgument.floatArg(0, 100)).executes(context -> {
					float percent = FloatArgument.getFloat(context, "percent");
					setter.set(context.getSource(), percent / 100);
					context.getSource().sendSuccess(() -> text("commands.more-than-everweather.sky." + name + ".set", "Set the " + name + " to %s%%", Math.round(percent)), true);
					return Math.round(percent);
				}));
	}

	/** Rain needs the weather of the game to be rain as well, so that it starts and stops. */
	private static void setRain(CommandSourceStack source, float amount) {
		MinecraftServer server = source.getServer();
		boolean raining = server.overworld().getWeatherData().isRaining();
		if (amount == 0) {
			server.setWeatherParameters(ServerLevel.RAIN_DELAY.sample(source.getLevel().getRandom()), 0, false, false);
			// It would stay dry in the next rain too.
			SkyState.of(server).setRain(server, SkyWind.AUTO);
			return;
		}
		if (amount > 0 && !raining) {
			server.setWeatherParameters(0, ServerLevel.RAIN_DURATION.sample(source.getLevel().getRandom()), true, false);
		}
		SkyState.of(server).setRain(server, amount);
	}

	private static int tellSky(CommandSourceStack source) {
		ServerLevel level = source.getServer().overworld();
		SkyState state = SkyState.of(source.getServer());
		double rainLevel = level.getRainLevel(1);
		double thunder = level.getThunderLevel(1);
		long rain = Math.round(rainLevel * Forecast.rain(level.getGameTime(), thunder, state.influence()) * 100);
		long clouds = Math.round(Forecast.clouds(level.getGameTime(), rainLevel, thunder, state.influence()) * 100);
		source.sendSuccess(() -> text("commands.more-than-everweather.sky.query", "Rain: %s%%, wind: %s%%, clouds: %s%%", rain, Math.round(wind(source).strength() * 100), clouds), false);
		if (state.rain() >= 0 || state.strength() >= 0 || state.clouds() >= 0) {
			source.sendSuccess(() -> text("commands.more-than-everweather.sky.fixed", "Some of it was set by a command. /sky auto lets everything change by itself again"), false);
		}
		return (int) rain;
	}

	private static int setWeather(CommandSourceStack source, SkyKind kind, int duration) {
		MinecraftServer server = source.getServer();
		IntProvider usual = kind.isThundering() ? ServerLevel.THUNDER_DURATION : kind.isRaining() ? ServerLevel.RAIN_DURATION : ServerLevel.RAIN_DELAY;
		int ticks = duration == -1 ? usual.sample(source.getLevel().getRandom()) : duration;
		// This sets the weather back to normal first, so the kind has to come after it.
		server.setWeatherParameters(kind.isRaining() ? 0 : ticks, kind.isRaining() ? ticks : 0, kind.isRaining(), kind.isThundering());
		SkyState.of(server).setKind(server, kind);
		source.sendSuccess(() -> text("commands.more-than-everweather.weather." + kind.id(), "Set the weather to " + kind.id()), true);
		return ticks;
	}

	private static int setStrength(CommandSourceStack source, float strength) {
		return setWind(source, strength, SkyState.of(source.getServer()).direction());
	}

	private static int setWind(CommandSourceStack source, float strength, float direction) {
		MinecraftServer server = source.getServer();
		SkyState state = SkyState.of(server);
		state.setWind(server, strength, direction);
		Wind wind = wind(source);
		source.sendSuccess(() -> describe(wind, "commands.more-than-everweather.wind.set", "Set the wind to %s%% (%s blocks a second), blowing towards the %s"), true);
		return (int) Math.round(wind.strength() * 100);
	}

	private static int tellWind(CommandSourceStack source) {
		Wind wind = wind(source);
		SkyState state = SkyState.of(source.getServer());
		source.sendSuccess(() -> describe(wind, "commands.more-than-everweather.wind.query", "Wind: %s%% (%s blocks a second), blowing towards the %s"), false);
		if (state.strength() >= 0 || state.direction() >= 0) {
			source.sendSuccess(() -> text("commands.more-than-everweather.wind.fixed", "It was set by a command. /wind auto lets it follow the weather again"), false);
		}
		return (int) Math.round(wind.strength() * 100);
	}

	private static Wind wind(CommandSourceStack source) {
		ServerLevel level = source.getServer().overworld();
		return SkyWind.at(level.getGameTime(), level.getRainLevel(1), level.getThunderLevel(1), SkyState.of(source.getServer()).influence());
	}

	private static Component describe(Wind wind, String key, String fallback) {
		String direction = DIRECTIONS.get(Math.floorMod(Math.round(Math.toDegrees(Math.atan2(wind.z(), wind.x())) / 45), DIRECTIONS.size()));
		return text(key, fallback, Math.round(wind.strength() * 100), String.format(java.util.Locale.ROOT, "%.1f", wind.strength() * SkyWind.STRONGEST),
				text("more-than-everweather.direction." + direction, direction));
	}

	/** Players without the mod see the English text. */
	private static MutableComponent text(String key, String fallback, Object... arguments) {
		return Component.translatableWithFallback(key, fallback, arguments);
	}
}
