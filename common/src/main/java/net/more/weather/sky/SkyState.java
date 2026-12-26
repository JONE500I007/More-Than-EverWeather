package net.more.weather.sky;

import java.util.List;
import java.util.function.Consumer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.WeatherData;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.sky.Climate.Draw;
import net.more.weather.sky.Influence.Dial;

/**
 * The special weather and the wind of the command, saved with the world.
 *
 * <p>Clients get them in the packets that the game also uses for the rain level, with numbers that it does not use itself. Players
 * without the mod can still join, because the game ignores numbers that it does not know.
 */
public final class SkyState extends SavedData {
	private static final Codec<SkyState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.xmap(SkyKind::byId, SkyKind::id).optionalFieldOf("kind", SkyKind.NORMAL).forGetter(state -> state.kind),
			Codec.FLOAT.optionalFieldOf("wind_strength", SkyWind.AUTO).forGetter(state -> state.strength),
			Codec.FLOAT.optionalFieldOf("wind_direction", SkyWind.AUTO).forGetter(state -> state.direction),
			Codec.FLOAT.optionalFieldOf("rain", SkyWind.AUTO).forGetter(state -> state.rain),
			Codec.FLOAT.optionalFieldOf("clouds", SkyWind.AUTO).forGetter(state -> state.clouds),
			Codec.FLOAT.optionalFieldOf("drawn_rain", -1F).forGetter(state -> state.draw.rain()),
			Codec.FLOAT.optionalFieldOf("drawn_wind", -1F).forGetter(state -> state.draw.wind()),
			Codec.FLOAT.optionalFieldOf("drawn_clouds", -1F).forGetter(state -> state.draw.clouds()),
			Codec.LONG.optionalFieldOf("next_draw", 0L).forGetter(state -> state.nextDraw),
			Codec.INT.optionalFieldOf("drawn_for", -1).forGetter(state -> state.drawnFor)
	).apply(instance, (kind, strength, direction, rain, clouds, drawnRain, drawnWind, drawnClouds, nextDraw, drawnFor) -> {
		SkyState state = new SkyState(kind, strength, direction, rain, clouds);
		state.draw = new Draw(drawnRain, drawnWind, drawnClouds);
		state.nextDraw = nextDraw;
		state.drawnFor = drawnFor;
		return state;
	}));
	/** There is nothing in here that a new version of the game would have to change, and it leaves this type of data alone. */
	private static final SavedDataType<SkyState> TYPE = new SavedDataType<>(MoreThanEverWeather.id("sky"), SkyState::new, CODEC,
			DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	public static final ClientboundGameEventPacket.Type KIND = new ClientboundGameEventPacket.Type(211);
	public static final ClientboundGameEventPacket.Type WIND_STRENGTH = new ClientboundGameEventPacket.Type(212);
	public static final ClientboundGameEventPacket.Type WIND_DIRECTION = new ClientboundGameEventPacket.Type(213);
	public static final ClientboundGameEventPacket.Type RAIN = new ClientboundGameEventPacket.Type(214);
	public static final ClientboundGameEventPacket.Type CLOUDS = new ClientboundGameEventPacket.Type(215);
	public static final ClientboundGameEventPacket.Type DRAWN_RAIN = new ClientboundGameEventPacket.Type(216);
	public static final ClientboundGameEventPacket.Type DRAWN_WIND = new ClientboundGameEventPacket.Type(217);
	public static final ClientboundGameEventPacket.Type DRAWN_CLOUDS = new ClientboundGameEventPacket.Type(218);

	private SkyKind kind;
	private float strength;
	private float direction;
	private float rain;
	private float clouds;

	private Draw draw = Draw.NONE;
	/** The game time of the next change. */
	private long nextDraw;
	/** The weather of the game that this was drawn for: 0 when dry, 1 for rain and 2 for a thunderstorm. */
	private int drawnFor = -1;

	/** These are not saved. */
	private Climate climate;
	private boolean commanded;
	private boolean wokeUp;

	private SkyState() {
		this(SkyKind.NORMAL, SkyWind.AUTO, SkyWind.AUTO, SkyWind.AUTO, SkyWind.AUTO);
	}

	private SkyState(SkyKind kind, float strength, float direction, float rain, float clouds) {
		this.kind = kind;
		this.strength = strength;
		this.direction = direction;
		this.rain = rain;
		this.clouds = clouds;
	}

	/** Has to be called before the first packet arrives, because the game looks up their numbers. */
	public static void init() {
		MoreThanEverWeather.LOGGER.debug("Weather packets: {}", List.of(KIND, WIND_STRENGTH, WIND_DIRECTION, RAIN, CLOUDS, DRAWN_RAIN, DRAWN_WIND, DRAWN_CLOUDS));
	}

	public static SkyState of(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public SkyKind kind() {
		return this.kind;
	}

	/** From 0 to 1, or {@link SkyWind#AUTO}. */
	public float strength() {
		return this.strength;
	}

	/** Where the wind blows towards in degrees, from 0 for the east over 90 for the south, or {@link SkyWind#AUTO}. */
	public float direction() {
		return this.direction;
	}

	/** How heavy the rain is where it rains, from 0 to 1, or {@link SkyWind#AUTO}. */
	public float rain() {
		return this.rain;
	}

	/** The part of the sky that is covered, from 0 to 1, or {@link SkyWind#AUTO}. */
	public float clouds() {
		return this.clouds;
	}

	public Draw draw() {
		return this.draw;
	}

	/** For tests. */
	void changeNow() {
		this.nextDraw = 0;
	}

	/** For tests. */
	void setClimate(Climate climate) {
		this.climate = climate;
	}

	/** Somebody has asked for the weather that comes now, so it is drawn at once and does not turn into a storm. */
	public void weatherWasSet() {
		this.commanded = true;
	}

	/** The night was skipped. The game always ends the rain then, so there would never be any in the morning. */
	public void wakeUp() {
		this.wokeUp = true;
	}

	/** Draws new amounts when it is time to, when the weather changes and after sleeping. */
	public void tick(ServerLevel level, WeatherData weather) {
		MinecraftServer server = level.getServer();
		boolean advancing = level.getGameRules().get(GameRules.ADVANCE_WEATHER);
		if (this.climate == null) {
			this.climate = ClimateFile.read(server);
		}
		RandomSource random = level.getRandom();
		boolean due = this.commanded || advancing && (this.wokeUp || level.getGameTime() >= this.nextDraw);
		if (this.wokeUp && advancing && !weather.isRaining() && random.nextDouble() < this.climate.rainAfterSleep()) {
			weather.setClearWeatherTime(0);
			weather.setRainTime(ServerLevel.RAIN_DURATION.sample(random));
			weather.setRaining(true);
		}
		int now = weather.isRaining() ? weather.isThundering() ? 2 : 1 : 0;
		if (due || now != this.drawnFor) {
			this.draw = this.climate.draw(now > 0, now == 2, random::nextDouble);
			this.nextDraw = level.getGameTime() + this.climate.wait(random::nextDouble);
			if (now == 2 && this.drawnFor != 2 && !this.commanded && this.kind == SkyKind.NORMAL && random.nextDouble() < this.climate.stormChance()) {
				this.kind = SkyKind.STORM;
			}
			this.drawnFor = now;
			this.changed(server);
		}
		this.commanded = false;
		this.wokeUp = false;
	}

	public Influence influence() {
		return new Influence(this.draw, this.is(SkyKind.DRIZZLE), this.is(SkyKind.STORM), this.is(SkyKind.CLOUDY), this.is(SkyKind.OVERCAST),
				Dial.of(this.rain), Dial.of(this.strength), Dial.of(this.clouds), Dial.of(this.direction));
	}

	private double is(SkyKind kind) {
		return this.kind == kind ? 1 : 0;
	}

	public void setKind(MinecraftServer server, SkyKind kind) {
		if (this.kind != kind) {
			this.kind = kind;
			this.changed(server);
		}
	}

	public void setWind(MinecraftServer server, float strength, float direction) {
		this.strength = strength;
		this.direction = direction;
		this.changed(server);
	}

	public void setRain(MinecraftServer server, float rain) {
		this.rain = rain;
		this.changed(server);
	}

	public void setClouds(MinecraftServer server, float clouds) {
		this.clouds = clouds;
		this.changed(server);
	}

	/** Special weather is over when the weather that it belongs to is. */
	public void check(MinecraftServer server, WeatherData weather) {
		if (!this.kind.fits(weather.isRaining(), weather.isThundering())) {
			this.setKind(server, SkyKind.NORMAL);
		}
	}

	public void send(Consumer<Packet<?>> player) {
		this.packets().forEach(player);
	}

	private void changed(MinecraftServer server) {
		this.setDirty();
		this.packets().forEach(server.getPlayerList()::broadcastAll);
	}

	private List<Packet<?>> packets() {
		return List.of(new ClientboundGameEventPacket(KIND, this.kind.ordinal()), new ClientboundGameEventPacket(WIND_STRENGTH, this.strength),
				new ClientboundGameEventPacket(WIND_DIRECTION, this.direction), new ClientboundGameEventPacket(RAIN, this.rain), new ClientboundGameEventPacket(CLOUDS, this.clouds),
				new ClientboundGameEventPacket(DRAWN_RAIN, this.draw.rain()), new ClientboundGameEventPacket(DRAWN_WIND, this.draw.wind()), new ClientboundGameEventPacket(DRAWN_CLOUDS, this.draw.clouds()));
	}
}
