package net.more.weather.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.util.Mth;

import org.jspecify.annotations.Nullable;

import net.more.weather.sky.Severity;
import net.more.weather.sky.SkyKind;
import net.more.weather.sky.SkyState;
import net.more.weather.sky.SkyWind;
import net.more.weather.sky.SkyWind.Influence;

/** The special weather and the wind of the command, as the server has told them. Everything changes over a few seconds. */
public final class ClientSky {
	private static final double STEP = 0.01;
	/** A player who has just joined should not see the weather change. */
	private static final int SETTLING_TICKS = 20;

	private static @Nullable ClientLevel level;
	private static int age;

	private static SkyKind kind = SkyKind.NORMAL;
	private static float strengthTold = SkyWind.AUTO;
	private static float directionTold = SkyWind.AUTO;

	/** One for each kind of weather. */
	private static final double[] AMOUNT = new double[SkyKind.values().length];
	private static double strengthSet;
	private static double strength;
	private static double directionSet;
	private static double direction;
	private static double severity;

	private ClientSky() {
	}

	/** Called for all packets of this type. The game takes care of its own. */
	public static void receive(ClientLevel current, ClientboundGameEventPacket packet) {
		follow(current);
		if (packet.getEvent() == SkyState.KIND) {
			kind = SkyKind.byNumber(Math.round(packet.getParam()));
		} else if (packet.getEvent() == SkyState.WIND_STRENGTH) {
			strengthTold = packet.getParam();
		} else if (packet.getEvent() == SkyState.WIND_DIRECTION) {
			directionTold = packet.getParam();
		}
	}

	/** Forgets everything in a new world, because its server may not have the mod. */
	private static void follow(ClientLevel current) {
		if (level != current) {
			level = current;
			age = 0;
			kind = SkyKind.NORMAL;
			strengthTold = SkyWind.AUTO;
			directionTold = SkyWind.AUTO;
		}
	}

	static void tick(ClientLevel current) {
		follow(current);
		double step = age++ < SETTLING_TICKS ? 1 : STEP;
		for (int i = 0; i < AMOUNT.length; i++) {
			AMOUNT[i] = approach(AMOUNT[i], i == kind.ordinal() ? 1 : 0, step);
		}

		if (strengthTold >= 0) {
			// Nothing to come from if there was no wind set before.
			strength = strengthSet == 0 ? strengthTold : approach(strength, strengthTold, step);
		}
		strengthSet = approach(strengthSet, strengthTold >= 0 ? 1 : 0, step);
		if (directionTold >= 0) {
			direction = directionSet == 0 ? directionTold : direction + Math.clamp(Mth.wrapDegrees(directionTold - direction), -180 * step, 180 * step);
		}
		directionSet = approach(directionSet, directionTold >= 0 ? 1 : 0, step);

		// A wind that carries the rain sideways makes a storm of it, also when a command has set it.
		severity = Severity.at(current.getGameTime(), current.getThunderLevel(1), amount(SkyKind.DRIZZLE), Math.max(amount(SkyKind.STORM), ClientWind.extreme()));
	}

	private static double approach(double from, double to, double step) {
		return from + Math.clamp(to - from, -step, step);
	}

	private static double amount(SkyKind kind) {
		return AMOUNT[kind.ordinal()];
	}

	static Influence influence() {
		return new Influence(amount(SkyKind.DRIZZLE), amount(SkyKind.STORM), strengthSet, strength, directionSet, direction);
	}

	/** Whether the wind is not that of ordinary weather, from 0 to 1. */
	static double changedWind() {
		return Math.max(amount(SkyKind.STORM), Math.max(strengthSet, directionSet));
	}

	/** How bad the rain or snow is, from 0 to 1. It does not tell whether there is any. */
	static double severity() {
		return severity;
	}

	/** The part of the drops and snowflakes that fall, from 0 to 1. */
	public static double falling() {
		return Severity.falling(severity);
	}

	/** The same for those that land. There are more than usual in bad weather. */
	static double landing() {
		return Severity.landing(severity, Settings.factor(Settings.STORM_PARTICLES));
	}

	/** How much the clouds are like those in rain. */
	static double cloudRain(double rain) {
		return Math.max(rain * (1 - 0.45 * amount(SkyKind.DRIZZLE)), Math.max(0.6 * amount(SkyKind.CLOUDY), amount(SkyKind.OVERCAST)));
	}

	/** How much the clouds are like those in a thunderstorm. */
	static double cloudThunder(double thunder) {
		return Math.max(thunder, 0.55 * amount(SkyKind.OVERCAST));
	}

	/** How much the light and the colours of the sky are like those in rain. */
	public static float gloom(float rain) {
		return (float) Math.max(rain * (1 - 0.4 * amount(SkyKind.DRIZZLE)), Math.max(0.3 * amount(SkyKind.CLOUDY), 0.9 * amount(SkyKind.OVERCAST)));
	}
}
