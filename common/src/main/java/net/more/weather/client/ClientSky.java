package net.more.weather.client;

import java.util.Map;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.util.Mth;

import org.jspecify.annotations.Nullable;

import net.more.weather.sky.Climate.Draw;
import net.more.weather.sky.Forecast;
import net.more.weather.sky.Influence;
import net.more.weather.sky.Influence.Dial;
import net.more.weather.sky.Severity;
import net.more.weather.sky.SkyKind;
import net.more.weather.sky.SkyState;
import net.more.weather.sky.SkyWind;

/** The special weather and the wind of the command, as the server has told them. Everything changes over a few seconds. */
public final class ClientSky {
	private static final double STEP = 0.01;
	/** Slower for what changes by itself: 20 seconds from nothing to everything. */
	private static final double DRAWN_STEP = 0.0025;
	/** A player who has just joined should not see the weather change. */
	private static final int SETTLING_TICKS = 20;

	private static @Nullable ClientLevel level;
	private static int age;

	private static SkyKind kind = SkyKind.NORMAL;
	private static final Told RAIN = new Told();
	private static final Told WIND = new Told();
	private static final Told CLOUDS = new Told();
	private static final Told DIRECTION = new Told();
	private static final Map<ClientboundGameEventPacket.Type, Told> TOLD = Map.of(SkyState.RAIN, RAIN, SkyState.WIND_STRENGTH, WIND, SkyState.CLOUDS, CLOUDS, SkyState.WIND_DIRECTION, DIRECTION);

	private static final Drawn DRAWN_RAIN = new Drawn();
	private static final Drawn DRAWN_WIND = new Drawn();
	private static final Drawn DRAWN_CLOUDS = new Drawn();
	private static final Map<ClientboundGameEventPacket.Type, Drawn> DRAWN = Map.of(SkyState.DRAWN_RAIN, DRAWN_RAIN, SkyState.DRAWN_WIND, DRAWN_WIND, SkyState.DRAWN_CLOUDS, DRAWN_CLOUDS);

	/** One for each kind of weather. */
	private static final double[] AMOUNT = new double[SkyKind.values().length];
	private static double rain;
	private static double clouds;

	private ClientSky() {
	}

	/** Called for all packets of this type. The game takes care of its own. */
	public static void receive(ClientLevel current, ClientboundGameEventPacket packet) {
		follow(current);
		if (packet.getEvent() == SkyState.KIND) {
			kind = SkyKind.byNumber(Math.round(packet.getParam()));
		} else if (TOLD.containsKey(packet.getEvent())) {
			TOLD.get(packet.getEvent()).told = packet.getParam();
		} else if (DRAWN.containsKey(packet.getEvent())) {
			DRAWN.get(packet.getEvent()).told = packet.getParam();
		}
	}

	/** Forgets everything in a new world, because its server may not have the mod. */
	private static void follow(ClientLevel current) {
		if (level != current) {
			level = current;
			age = 0;
			kind = SkyKind.NORMAL;
			TOLD.values().forEach(told -> told.told = SkyWind.AUTO);
			DRAWN.values().forEach(drawn -> drawn.told = -1);
		}
	}

	static void tick(ClientLevel current) {
		follow(current);
		double step = age++ < SETTLING_TICKS ? 1 : STEP;
		for (int i = 0; i < AMOUNT.length; i++) {
			AMOUNT[i] = approach(AMOUNT[i], i == kind.ordinal() ? 1 : 0, step);
		}

		RAIN.tick(step);
		WIND.tick(step);
		CLOUDS.tick(step);
		DIRECTION.turn(step);
		double drawnStep = step == 1 ? 1 : DRAWN_STEP;
		// Nobody can see this change while it is dry.
		DRAWN_RAIN.tick(current.getRainLevel(1) == 0 ? 1 : drawnStep);
		DRAWN_WIND.tick(drawnStep);
		DRAWN_CLOUDS.tick(drawnStep);

		double time = current.getGameTime();
		rain = Forecast.rain(time, current.getThunderLevel(1), influence());
		clouds = Forecast.clouds(time, current.getRainLevel(1), current.getThunderLevel(1), influence());
	}

	/** Something that a command has set, which comes and goes over a few seconds. */
	private static final class Told {
		private float told = SkyWind.AUTO;
		private double set;
		private double value;

		private void tick(double step) {
			if (this.told >= 0) {
				// Nothing to come from if there was no value set before.
				this.value = this.set == 0 ? this.told : approach(this.value, this.told, step);
			}
			this.set = approach(this.set, this.told >= 0 ? 1 : 0, step);
		}

		/** The same for degrees, the shorter way round. */
		private void turn(double step) {
			if (this.told >= 0) {
				this.value = this.set == 0 ? this.told : this.value + Math.clamp(Mth.wrapDegrees(this.told - this.value), -180 * step, 180 * step);
			}
			this.set = approach(this.set, this.told >= 0 ? 1 : 0, step);
		}

		private Dial dial() {
			return new Dial(this.set, this.value);
		}
	}

	/** What the server has drawn. Without the mod on the server it stays at -1. */
	private static final class Drawn {
		private float told = -1;
		private double value = -1;

		private void tick(double step) {
			this.value = this.told < 0 || this.value < 0 ? this.told : approach(this.value, this.told, step);
		}
	}

	private static double approach(double from, double to, double step) {
		return from + Math.clamp(to - from, -step, step);
	}

	private static double amount(SkyKind kind) {
		return AMOUNT[kind.ordinal()];
	}

	static Influence influence() {
		return new Influence(new Draw((float) DRAWN_RAIN.value, (float) DRAWN_WIND.value, (float) DRAWN_CLOUDS.value), amount(SkyKind.DRIZZLE), amount(SkyKind.STORM), amount(SkyKind.CLOUDY), amount(SkyKind.OVERCAST), RAIN.dial(), WIND.dial(), CLOUDS.dial(), DIRECTION.dial());
	}

	/** Whether the wind is not that of ordinary weather, from 0 to 1. */
	static double changedWind() {
		return Math.max(amount(SkyKind.STORM), Math.max(WIND.set, DIRECTION.set));
	}

	/** How heavy the rain or snow is, from 0 to 1. It does not tell whether there is any. */
	static double severity() {
		return rain;
	}

	/** The part of the drops and snowflakes that fall, from 0 to 1. */
	public static double falling() {
		return Severity.falling(rain);
	}

	/** The same for those that land. There are more than usual in bad weather. */
	static double landing() {
		return Severity.landing(rain, Settings.factor(Settings.STORM_PARTICLES));
	}

	/** The part of the sky that is covered. */
	static double clouds() {
		return clouds;
	}

	/** How much the light and the colours of the sky are like those in rain. */
	public static float gloom(float rainLevel) {
		// Little rain leaves more light, and without rain it only gets darker when hardly any sky is left.
		double raining = rainLevel * (0.55 + 0.45 * Math.min(1, rain / 0.5));
		return (float) Math.max(raining, (1 - rainLevel) * 0.9 * Math.clamp((clouds - 0.65) / 0.32, 0, 1));
	}
}
