package net.more.weather.sky;

import java.util.List;
import java.util.function.Consumer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.WeatherData;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.sky.SkyWind.Influence;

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
			Codec.FLOAT.optionalFieldOf("wind_direction", SkyWind.AUTO).forGetter(state -> state.direction)
	).apply(instance, SkyState::new));
	/** There is nothing in here that a new version of the game would have to change, and it leaves this type of data alone. */
	private static final SavedDataType<SkyState> TYPE = new SavedDataType<>(MoreThanEverWeather.id("sky"), SkyState::new, CODEC,
			DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	public static final ClientboundGameEventPacket.Type KIND = new ClientboundGameEventPacket.Type(211);
	public static final ClientboundGameEventPacket.Type WIND_STRENGTH = new ClientboundGameEventPacket.Type(212);
	public static final ClientboundGameEventPacket.Type WIND_DIRECTION = new ClientboundGameEventPacket.Type(213);

	private SkyKind kind;
	private float strength;
	private float direction;

	private SkyState() {
		this(SkyKind.NORMAL, SkyWind.AUTO, SkyWind.AUTO);
	}

	private SkyState(SkyKind kind, float strength, float direction) {
		this.kind = kind;
		this.strength = strength;
		this.direction = direction;
	}

	/** Has to be called before the first packet arrives, because the game looks up their numbers. */
	public static void init() {
		MoreThanEverWeather.LOGGER.debug("Weather packets: {}, {} and {}", KIND, WIND_STRENGTH, WIND_DIRECTION);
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

	public Influence influence() {
		return new Influence(this.kind == SkyKind.DRIZZLE ? 1 : 0, this.kind == SkyKind.STORM ? 1 : 0,
				this.strength >= 0 ? 1 : 0, this.strength, this.direction >= 0 ? 1 : 0, this.direction);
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
				new ClientboundGameEventPacket(WIND_DIRECTION, this.direction));
	}
}
