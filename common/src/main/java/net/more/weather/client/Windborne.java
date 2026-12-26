package net.more.weather.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

import net.more.weather.mixin.client.ParticleAccessor;
import net.more.weather.wind.WindField.Wind;

/** Falling leaves and the spores of spore blossoms go with the wind. They are particles of the game, which only get another speed here. */
public final class Windborne {
	/** How fast the strongest wind carries each of them, in blocks per tick. */
	private static final Map<ParticleType<?>, Double> SPEEDS = Map.of(
			ParticleTypes.CHERRY_LEAVES, 0.38,
			ParticleTypes.PALE_OAK_LEAVES, 0.34,
			ParticleTypes.TINTED_LEAVES, 0.34,
			ParticleTypes.RED_POPLAR_LEAVES, 0.34,
			ParticleTypes.ORANGE_POPLAR_LEAVES, 0.34,
			ParticleTypes.YELLOW_POPLAR_LEAVES, 0.34,
			ParticleTypes.FALLING_SPORE_BLOSSOM, 0.22,
			ParticleTypes.SPORE_BLOSSOM_AIR, 0.26);
	/** The part of the difference to the wind that is made up in each tick. */
	private static final double PULL = 0.07;
	/** The game may refuse a particle when there are too many. Those never move. */
	private static final int STILL_TICKS = 40;

	private static final List<Carried> ALL = new ArrayList<>();
	private static @Nullable ClientLevel level;

	private Windborne() {
	}

	private static final class Carried {
		private final Particle particle;
		private final double speed;
		private double lastY = Double.NaN;
		private int still;

		private Carried(Particle particle, double speed) {
			this.particle = particle;
			this.speed = speed;
		}
	}

	public static void add(ParticleType<?> type, Particle particle) {
		Double speed = SPEEDS.get(type);
		if (speed != null) {
			ALL.add(new Carried(particle, speed));
		}
	}

	static void tick(ClientLevel current) {
		if (level != current) {
			// Those that were just made for the new one are lost to the wind, but not to the game.
			ALL.clear();
			level = current;
		}
		double amount = Settings.factor(Settings.FLYING_LEAVES);
		ALL.removeIf(carried -> !carried.particle.isAlive() || !push(current, carried, amount));
	}

	private static boolean push(ClientLevel level, Carried carried, double amount) {
		AABB box = carried.particle.getBoundingBox();
		double x = (box.minX + box.maxX) / 2;
		double z = (box.minZ + box.maxZ) / 2;
		carried.still = box.minY == carried.lastY ? carried.still + 1 : 0;
		carried.lastY = box.minY;
		if (carried.still > STILL_TICKS) {
			return false;
		}
		BlockPos pos = BlockPos.containing(x, box.minY, z);
		// There is no wind in caves and houses.
		double open = Math.clamp((level.getBrightness(LightLayer.SKY, pos) - 5) / 7.0, 0, 1) * Math.min(1, amount);
		if (open <= 0) {
			return true;
		}
		Wind wind = ClientWind.local(x, z);
		double speed = carried.speed * wind.strength() * Math.max(1, amount);
		ParticleAccessor particle = (ParticleAccessor) carried.particle;
		double speedX = particle.moreThanEverWeather$speedX();
		double speedZ = particle.moreThanEverWeather$speedZ();
		speedX += (wind.x() * speed - speedX) * PULL * open;
		speedZ += (wind.z() * speed - speedZ) * PULL * open;
		// Spores of the game go through blocks. That looked fine while they only fell, but not when they fly into a wall.
		BlockPos ahead = BlockPos.containing(x + speedX * 2, box.minY, z + speedZ * 2);
		if (!ahead.equals(pos) && level.getBlockState(ahead).isCollisionShapeFullBlock(level, ahead)) {
			speedX *= 0.05;
			speedZ *= 0.05;
		}
		carried.particle.setParticleSpeed(speedX, particle.moreThanEverWeather$speedY(), speedZ);
		return true;
	}

	/** For tests. */
	static List<Particle> particles() {
		return ALL.stream().map(carried -> carried.particle).toList();
	}
}
