package net.more.weather.client;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import org.joml.Vector3f;

import net.more.weather.wind.SlantedFall;
import net.more.weather.wind.WindField.Gusts;
import net.more.weather.wind.WindField.Wind;

/**
 * Rain and snow that fall at any slant, in place of the upright columns of the game. Each column is a strip along the way of the
 * drops that only turns around that line, never towards the player on another axis.
 *
 * <p>In a storm drops come from far to the side. So this goes through all columns that pass near the camera, not only those that
 * stand there, and draws the part of them that is close enough.
 */
public final class Precipitation {
	/** Stands in the lists of the game for one strip of this class, because the game counts them. */
	private static final ColumnInstance COUNTED = new ColumnInstance(0, 0, 0, 0, 0, 0, 0);

	/** Snowflakes in a blizzard are drawn out into streaks along their way, or one could not see how fast they are. */
	private static final double STREAKS = 2.6;

	private final List<Strip> rain = new ArrayList<>();
	private final List<Strip> snow = new ArrayList<>();

	/** The highest ground around a place, which is looked for again only now and then. Nothing can be hit above it. */
	private int highest;
	private int highestX;
	private int highestZ;
	private int highestReach = -1;
	private long highestTime;

	/** Positions are relative to the camera. */
	private record Strip(Vector3f top, Vector3f bottom, float alphaTop, float alphaBottom, float u, float vTop, float vBottom, int light) {
	}

	/** Collects the strips for one frame. */
	public void extract(ClientLevel level, float partialTick, Vec3 camera, WeatherRenderState state) {
		this.rain.clear();
		this.snow.clear();
		state.intensity = level.getRainLevel(partialTick);
		if (state.intensity <= 0) {
			return;
		}
		int radius = Minecraft.getInstance().options.weatherRadius().get() * Settings.DISTANCE_BOOST.get() / 100;
		state.radius = radius;

		Wind wind = ClientWind.at(level, partialTick);
		Gusts gusts = ClientWind.gusts(level.getGameTime(), partialTick);
		double pivot = ClientWind.pivot(partialTick);
		double rainFalling = ClientSky.falling() * Settings.factor(Settings.RAIN_AMOUNT);
		double snowFalling = ClientSky.falling() * Settings.factor(Settings.SNOW_AMOUNT);
		double rainAlpha = Settings.factor(Settings.RAIN_OPACITY);
		double snowAlpha = 0.8 * Settings.factor(Settings.SNOW_OPACITY);
		RandomSource random = RandomSource.createThreadLocalInstance();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int cameraY = Mth.floor(camera.y);

		// How far a column can be from the camera at the height where it is measured, and still pass close by.
		double reach = radius + ClientWind.steepest(wind.strength()) * (radius + Math.abs(pivot - camera.y));
		double reachX = radius + Math.abs(wind.x()) * (reach - radius);
		double reachZ = radius + Math.abs(wind.z()) * (reach - radius);
		// Columns are followed down from their start, which is another such distance away.
		int start = Math.min(cameraY + radius, this.highestGround(level, camera, Mth.ceil(2 * reach)));
		for (int z = Mth.floor(camera.z - reachZ); z <= Mth.floor(camera.z + reachZ); z++) {
			for (int x = Mth.floor(camera.x - reachX); x <= Mth.floor(camera.x + reachX); x++) {
				double middleX = x + 0.5 - camera.x;
				double middleZ = z + 0.5 - camera.z;
				// Its distance from the camera when it comes closest.
				double aside = middleX * wind.z() - middleZ * wind.x();
				if (Math.abs(aside) >= radius) {
					continue;
				}

				int seed = x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761;
				random.setSeed(seed);
				// In a drizzle most columns are empty.
				double place = Mth.frac(seed * 0.61803398875);
				if (here(Math.max(rainFalling, snowFalling), place) <= 0) {
					continue;
				}
				Biome.Precipitation kind = level.getPrecipitationAt(pos.set(camera.x + Math.clamp(middleX, -radius, radius), cameraY, camera.z + Math.clamp(middleZ, -radius, radius)));
				if (kind == Biome.Precipitation.NONE) {
					continue;
				}
				boolean snowing = kind == Biome.Precipitation.SNOW;
				double here = here(snowing ? snowFalling : rainFalling, place);
				if (here <= 0) {
					continue;
				}
				double slope = ClientWind.slope(snowing, wind.strength(), gusts.at(x + 0.5, z + 0.5));

				// The heights between which it is close enough, first by its own height and then by the distance to the side.
				double top = camera.y + radius;
				double bottom = camera.y - radius;
				double along = middleX * wind.x() + middleZ * wind.z();
				double half = Math.sqrt(radius * radius - aside * aside);
				if (slope > 0.001) {
					top = Math.min(top, pivot + (along + half) / slope);
					bottom = Math.max(bottom, pivot + (along - half) / slope);
				} else if (Math.abs(along) > half) {
					continue;
				}
				if (top - bottom < 0.1) {
					continue;
				}
				int ground = SlantedFall.surface(x + 0.5, z + 0.5, wind.x() * slope, wind.z() * slope, pivot, start, cameraY - radius,
						(groundX, groundZ) -> level.getHeight(Heightmap.Types.MOTION_BLOCKING, groundX, groundZ));
				bottom = Math.max(bottom, ground);
				if (top - bottom < 0.1) {
					continue;
				}

				double middleY = (top + bottom) / 2;
				double fallen = pivot - middleY;
				int light = LightCoordsUtil.getLightCoords(level, pos.set(x + 0.5 + wind.x() * slope * fallen, Math.max(middleY, bottom + 0.5), z + 0.5 + wind.z() * slope * fallen));
				float u;
				double v;
				if (snowing) {
					double time = (level.getGameTime() & 131071) + partialTick;
					u = (float) (random.nextDouble() + time * 0.01 * random.nextGaussian() * (1 - ClientWind.extreme(wind.strength())));
					v = random.nextDouble() + time * random.nextGaussian() * 0.001 - ((level.getGameTime() & 511) + partialTick) / 512;
					light = LightCoordsUtil.pack((LightCoordsUtil.block(light) * 3 + 15) / 4, (LightCoordsUtil.sky(light) * 3 + 15) / 4);
				} else {
					u = 0;
					v = -((level.getGameTime() & 131071) + (seed & 0xFF) + partialTick) / 32.0 * (3 + random.nextFloat()) % 32;
				}
				v -= ClientWind.rush(snowing, partialTick);

				List<Strip> strips = snowing ? this.snow : this.rain;
				double length = Math.sqrt(1 + slope * slope);
				Column column = new Column(middleX, middleZ, wind.x() * slope, wind.z() * slope, pivot, camera.y, slope > 0.9, length / (snowing ? 1 + STREAKS * ClientWind.extreme(wind.strength()) : 1), (float) (state.intensity * here * (snowing ? snowAlpha : rainAlpha)),
						radius, u, v % 1, light);
				if (slope > 0.9) {
					// These end in the air beside the player, so they fade towards their ends.
					strips.add(column.strip(top, middleY));
					strips.add(column.strip(middleY, bottom));
				} else {
					strips.add(column.strip(top, bottom));
				}
			}
		}
		for (int i = 0; i < this.rain.size(); i++) {
			state.rainColumns.add(COUNTED);
		}
		for (int i = 0; i < this.snow.size(); i++) {
			state.snowColumns.add(COUNTED);
		}
	}

	/** How visible a column is when only some of them fall. They come and go by fading. */
	private static double here(double falling, double place) {
		return Math.clamp((falling - place) * 8 + falling, 0, 1);
	}

	private int highestGround(ClientLevel level, Vec3 camera, int reach) {
		int x = Mth.floor(camera.x);
		int z = Mth.floor(camera.z);
		long time = level.getGameTime();
		boolean covered = Math.abs(x - this.highestX) <= 4 && Math.abs(z - this.highestZ) <= 4 && reach <= this.highestReach;
		if (!covered || Math.abs(time - this.highestTime) > 20) {
			this.highest = level.getMinY();
			this.highestX = x;
			this.highestZ = z;
			this.highestReach = reach + 2;
			this.highestTime = time;
			int far = this.highestReach + 4;
			for (int groundZ = z - far; groundZ <= z + far; groundZ++) {
				for (int groundX = x - far; groundX <= x + far; groundX++) {
					this.highest = Math.max(this.highest, level.getHeight(Heightmap.Types.MOTION_BLOCKING, groundX, groundZ));
				}
			}
		}
		return this.highest;
	}

	private record Column(double x, double z, double slopeX, double slopeZ, double pivot, double cameraY, boolean steep, double textureLength, float alpha, int radius, float u, double v, int light) {
		private Strip strip(double top, double bottom) {
			Vector3f high = this.at(top);
			Vector3f low = this.at(bottom);
			return new Strip(high, low, this.alphaAt(high), this.alphaAt(low), this.u, this.vAt(top), this.vAt(bottom), this.light);
		}

		private Vector3f at(double y) {
			double fallen = this.pivot - y;
			return new Vector3f((float) (this.x + this.slopeX * fallen), (float) (y - this.cameraY), (float) (this.z + this.slopeZ * fallen));
		}

		private float alphaAt(Vector3f place) {
			float far = Math.min(1, (place.x * place.x + place.z * place.z) / (this.radius * this.radius));
			// Upright columns reach the edge at any height and stay half visible there, like those of the game.
			float edge = this.steep ? 0.08F : 0.5F;
			return Mth.lerp(far, 1, edge) * this.alpha;
		}

		/** The texture is 4 blocks high, measured along the way of the drops and not upright. */
		private float vAt(double y) {
			// Kept small by leaving out whole repeats of the texture. It has to be the same number for both ends of a strip: with the rest
			// of each height, a strip across Y 64 had its texture upside down, and the rain rose.
			double start = 64 * Math.floor(this.cameraY / 64);
			return (float) (-(y - start + (y - this.pivot) * (this.textureLength - 1)) * 0.25 + this.v);
		}
	}

	/** Whether the texture goes the right way in all strips, for tests. */
	boolean allFall() {
		return Stream.concat(this.rain.stream(), this.snow.stream()).allMatch(strip -> strip.vTop < strip.vBottom && strip.vBottom - strip.vTop <= (strip.top.distance(strip.bottom) + 0.1) * 0.25);
	}

	/** Writes the strips that were collected last. */
	public void build(VertexConsumer builder, boolean snowing) {
		Vector3f up = new Vector3f();
		Vector3f right = new Vector3f();
		for (Strip strip : snowing ? this.snow : this.rain) {
			strip.top.sub(strip.bottom, up).normalize();
			strip.top.add(strip.bottom, right).cross(up);
			if (right.lengthSquared() < 1.0E-6F) {
				right.set(1, 0, 0);
			}
			right.normalize(0.5F);
			corner(builder, strip.top, right, -1, strip.u, strip.vTop, strip.alphaTop, strip.light);
			corner(builder, strip.top, right, 1, strip.u + 1, strip.vTop, strip.alphaTop, strip.light);
			corner(builder, strip.bottom, right, 1, strip.u + 1, strip.vBottom, strip.alphaBottom, strip.light);
			corner(builder, strip.bottom, right, -1, strip.u, strip.vBottom, strip.alphaBottom, strip.light);
		}
	}

	private static void corner(VertexConsumer builder, Vector3f place, Vector3f right, int side, float u, float v, float alpha, int light) {
		builder.addVertex(place.x + right.x * side, place.y + right.y * side, place.z + right.z * side).setUv(u, v).setColor(ARGB.white(alpha)).setLight(light);
	}
}
