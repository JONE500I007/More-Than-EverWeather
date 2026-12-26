package net.more.weather.client;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;

import org.joml.Vector4f;

import net.more.weather.sky.Severity;

/**
 * Fog that gets thicker with the weather, until one can hardly see in a storm. It only moves the distances of the game's own fog, so
 * the game still blends the land into the sky with it.
 */
public final class WeatherFog {
	/** Clouds are far above, so they stay visible a little longer than the land. */
	private static final double CLOUDS = 3;
	private static final int SNOW_TICKS = 40;

	private static double end = Double.MAX_VALUE;
	/** From 0 in rain to 1 in snow, so that nothing jumps where one biome ends. */
	private static float snow;

	private WeatherFog() {
	}

	/** @param rain how much rain fog the game has here. It fades in caves and houses, and there is less in deserts. */
	public static void apply(FogData fog, float rain) {
		double severity = ClientSky.severity();
		double amount = Math.clamp(rain, 0, 1) * Settings.factor(Settings.STORM_FOG);
		if (amount <= 0.001) {
			end = Double.MAX_VALUE;
			return;
		}
		double nearest = Severity.fogEnd(severity, Settings.FOG_DISTANCE.get() * 16);
		end = toward(fog.environmentalEnd, nearest, amount);
		// The game's own rain starts far behind the camera. With an end this close, even what is right in front would be gone then.
		fog.environmentalStart = (float) Mth.lerp(amount, fog.environmentalStart, nearest * Mth.lerp(severity, 0.2, 0.03));
		fog.environmentalEnd = (float) end;
		// The sky only closes when it gets bad.
		double closed = amount * severity * severity;
		fog.skyEnd = (float) toward(fog.skyEnd, nearest, closed);
		fog.cloudEnd = (float) toward(fog.cloudEnd, nearest * CLOUDS, closed);

		// The game makes this nearly black in a thunderstorm. Fog that is this close is lit from all around, and by snow even more.
		Vector4f color = fog.color;
		float gray = (color.x + color.y + color.z) / 3;
		float mix = (float) (0.5 * closed);
		float light = 1 + (float) closed * Mth.lerp(snow, 0.35F, 1.3F);
		color.set(Math.min(1, Mth.lerp(mix, color.x, gray) * light), Math.min(1, Mth.lerp(mix, color.y, gray) * light), Math.min(1, Mth.lerp(mix, color.z, gray) * light), color.w);
	}

	/** Changes a distance by the same factor for each step, or nearly all of the change would come at the very end. It never gets longer. */
	private static double toward(double from, double to, double amount) {
		return from <= to ? from : from * Math.pow(to / from, amount);
	}

	static void tick(ClientLevel level, Camera camera) {
		boolean snowing = level.getPrecipitationAt(camera.blockPosition()) == Biome.Precipitation.SNOW;
		snow = Math.clamp(snow + (snowing ? 1F : -1F) / SNOW_TICKS, 0, 1);
	}

	/** The distance in blocks behind which nothing can be seen. */
	static double end() {
		return end;
	}
}
