package net.more.weather.client;

import java.util.List;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import net.more.weather.wind.WindField.Wind;

/**
 * Splashes where rain really lands. Random drops are followed along the slant of the rain to the first thing in their way, so
 * they also hit the side of walls that face the wind, and stay dry behind them.
 */
final class RainImpacts {
	private static final int DROPS = 36;
	private static final double RADIUS = 14;
	private static final double HEIGHT = 12;

	private RainImpacts() {
	}

	static void tick(ClientLevel level, Vec3 camera, Wind wind, double amount) {
		float rain = level.getRainLevel(1);
		if (rain <= 0.2F) {
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		RandomSource random = level.getRandom();
		List<LivingEntity> bodies = level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(camera, 2 * RADIUS, 2 * HEIGHT, 2 * RADIUS),
				entity -> !entity.isSpectator() && !entity.isInvisible()
						&& (entity != minecraft.getCameraEntity() || !minecraft.options.getCameraType().isFirstPerson()));

		int drops = (int) (DROPS * rain * amount);
		for (int i = 0; i < drops; i++) {
			double angle = random.nextDouble() * 2 * Math.PI;
			double distance = random.nextDouble() * RADIUS;
			double x = camera.x + Math.cos(angle) * distance;
			double z = camera.z + Math.sin(angle) * distance;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			if (Math.abs(ground - camera.y) <= HEIGHT) {
				followDrop(level, x, ground, z, wind, bodies, random);
			}
		}
	}

	/** Follows a drop that would land at a position if nothing stood in its way. */
	private static void followDrop(ClientLevel level, double x, double ground, double z, Wind wind, List<LivingEntity> bodies, RandomSource random) {
		double slope = ClientWind.rainSlope(level, x, z);
		Vec3 fall = new Vec3(wind.x() * slope, -1, wind.z() * slope);
		Vec3 start = new Vec3(x, ground, z).subtract(fall.scale(HEIGHT));
		BlockPos startPos = BlockPos.containing(start);
		// Behind a cliff or under something high the rain does not get here at all.
		if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, startPos.getX(), startPos.getZ()) > start.y) {
			return;
		}

		BlockHitResult block = level.clip(new ClipContext(start, start.add(fall.scale(HEIGHT + 8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
		if (block.getType() == HitResult.Type.MISS || level.getPrecipitationAt(block.getBlockPos()) != Biome.Precipitation.RAIN) {
			return;
		}

		Vec3 hit = block.getLocation();
		Direction face = block.getDirection();
		boolean onBody = false;
		for (LivingEntity body : bodies) {
			Optional<Vec3> point = body.getBoundingBox().clip(start, hit);
			if (point.isPresent()) {
				hit = point.get();
				face = Direction.UP;
				onBody = true;
			}
		}

		FluidState fluid = level.getFluidState(block.getBlockPos());
		boolean onFluid = !onBody && face == Direction.UP && !fluid.isEmpty()
				&& hit.y - block.getBlockPos().getY() <= fluid.getHeight(level, block.getBlockPos()) + 0.01;
		if (onFluid && !fluid.is(FluidTags.WATER)) {
			return;
		}
		// A splash would be left hanging in the air when a body moves on, so only droplets come off those.
		if (!onBody) {
			List<TextureAtlasSprite> frames = (onFluid ? WindSprites.RAIN_RIPPLE : WindSprites.RAIN_SPLASH).get();
			if (!frames.isEmpty()) {
				Minecraft.getInstance().particleEngine.add(new SplashParticle(level, hit, face, onFluid, frames));
			}
		}
		throwDroplets(level, hit, face, fall, onFluid ? 1 : 1 + random.nextInt(3), random);
	}

	private static void throwDroplets(ClientLevel level, Vec3 hit, Direction face, Vec3 fall, int count, RandomSource random) {
		List<TextureAtlasSprite> frames = WindSprites.RAIN_DROP.get();
		if (frames.isEmpty()) {
			return;
		}
		for (int i = 0; i < count; i++) {
			double away = 0.08 + random.nextDouble() * 0.1;
			// Off the surface, carried on a little in the direction the drop was going.
			double speedX = face.getStepX() * away + (face.getStepX() == 0 ? fall.x * 0.08 : 0) + (random.nextDouble() - 0.5) * 0.12;
			double speedY = face.getStepY() * away + (face.getStepY() == 0 ? 0.05 : 0.06);
			double speedZ = face.getStepZ() * away + (face.getStepZ() == 0 ? fall.z * 0.08 : 0) + (random.nextDouble() - 0.5) * 0.12;
			Minecraft.getInstance().particleEngine.add(new DropletParticle(level,
					hit.x + face.getStepX() * 0.03, hit.y + face.getStepY() * 0.03, hit.z + face.getStepZ() * 0.03,
					speedX, speedY, speedZ, frames.get(random.nextInt(frames.size()))));
		}
	}
}
