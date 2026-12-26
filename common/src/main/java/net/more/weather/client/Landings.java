package net.more.weather.client;

import java.util.List;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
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
 * Splashes and snowflakes where rain and snow really land. Random drops are followed along their slant to the first thing in
 * their way, so they also hit the side of walls that face the wind, and it stays dry behind them.
 */
public final class Landings {
	private static final int DROPS = 36;
	private static final double RADIUS = 14;
	/** More splashes farther away, up to the usual distance. Spread over so much ground they are few in each place, but there are many in view. */
	private static final int FAR_DROPS = 110;
	private static final double FAR_RADIUS = 72;
	private static final double FAR_HEIGHT = 40;
	/** Farther away nobody could see droplets. */
	private static final double DETAILED = 22;
	private static final double HEIGHT = 12;
	/** Snowflakes stay for so much longer than splashes that far fewer are needed. */
	private static final float SNOWFLAKE_CHANCE = 0.3F;

	private Landings() {
	}

	/** The part of the game's own splashes to keep. */
	public static double shareOfGame() {
		return Settings.factor(Settings.SPLASHES) * Settings.factor(Settings.RAIN_AMOUNT);
	}

	static void tick(ClientLevel level, Vec3 camera, Wind wind, double amount) {
		float rain = level.getRainLevel(1);
		if (rain <= 0.2F) {
			return;
		}
		amount *= ClientSky.landing();
		double splashes = Settings.factor(Settings.SPLASHES) * Settings.factor(Settings.RAIN_AMOUNT);
		double flakes = Settings.factor(Settings.SNOWFLAKES) * Settings.factor(Settings.SNOW_AMOUNT);
		// What falls at a place is only known later, so there are enough drops for both and some of them are left out then.
		double most = Math.max(splashes, flakes);
		if (most <= 0) {
			return;
		}
		amount *= most;
		Shares shares = new Shares(splashes / most, flakes / most, Settings.SPLASH_DISTANCE.get(), Settings.SNOWFLAKE_DISTANCE.get());
		double farthest = Math.max(splashes > 0 ? shares.rainDistance : 0, flakes > 0 ? shares.snowDistance : 0);
		// Nothing can be seen behind the fog.
		farthest = Math.min(farthest, WeatherFog.end());

		Minecraft minecraft = Minecraft.getInstance();
		RandomSource random = level.getRandom();
		List<LivingEntity> bodies = level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(camera, 2 * RADIUS, 2 * HEIGHT, 2 * RADIUS),
				entity -> !entity.isSpectator() && !entity.isInvisible()
						&& (entity != minecraft.getCameraEntity() || !minecraft.options.getCameraType().isFirstPerson()));

		drops(level, camera, wind, DROPS * rain * amount, 0, RADIUS, HEIGHT, shares, bodies, random);
		if (farthest > RADIUS) {
			drops(level, camera, wind, FAR_DROPS * rain * amount * (farthest - RADIUS) / (FAR_RADIUS - RADIUS), RADIUS, farthest, FAR_HEIGHT, shares, List.of(), random);
		}
	}

	/** The part of the drops that is used where it rains and where it snows, and how far away. */
	private record Shares(double rain, double snow, double rainDistance, double snowDistance) {
	}

	private static void drops(ClientLevel level, Vec3 camera, Wind wind, double count, double nearest, double farthest, double height, Shares shares, List<LivingEntity> bodies,
			RandomSource random) {
		// A part of a drop is a chance for one.
		int drops = (int) (count + random.nextDouble());
		for (int i = 0; i < drops; i++) {
			double angle = random.nextDouble() * 2 * Math.PI;
			double distance = Mth.lerp(random.nextDouble(), nearest, farthest);
			double x = camera.x + Math.cos(angle) * distance;
			double z = camera.z + Math.sin(angle) * distance;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			if (Math.abs(ground - camera.y) <= height) {
				followDrop(level, x, ground, z, distance, wind, shares, bodies, random);
			}
		}
	}

	/** Follows a drop that would land at a position if nothing stood in its way. */
	private static void followDrop(ClientLevel level, double x, double ground, double z, double distance, Wind wind, Shares shares, List<LivingEntity> bodies, RandomSource random) {
		Biome.Precipitation kind = level.getPrecipitationAt(BlockPos.containing(x, ground, z));
		boolean snow = kind == Biome.Precipitation.SNOW;
		if (kind == Biome.Precipitation.NONE || distance > (snow ? shares.snowDistance : shares.rainDistance)
				|| random.nextFloat() >= (snow ? shares.snow * SNOWFLAKE_CHANCE : shares.rain)) {
			return;
		}

		double slope = ClientWind.slope(snow, wind.strength(), ClientWind.gust(x, z));
		Vec3 fall = new Vec3(wind.x() * slope, -1, wind.z() * slope);
		Vec3 start = new Vec3(x, ground, z).subtract(fall.scale(HEIGHT));
		BlockPos startPos = BlockPos.containing(start);
		// Behind a cliff or under something high the rain does not get here at all.
		if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, startPos.getX(), startPos.getZ()) > start.y) {
			return;
		}

		BlockHitResult block = level.clip(new ClipContext(start, start.add(fall.scale(HEIGHT + 8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
		if (block.getType() == HitResult.Type.MISS || level.getPrecipitationAt(block.getBlockPos()) != kind) {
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
		if (snow) {
			List<TextureAtlasSprite> flakes = WindSprites.SNOW_FLAKE.get();
			if (!onBody && !flakes.isEmpty()) {
				Minecraft.getInstance().particleEngine.add(new SnowflakeParticle(level, hit, face, fall, 0.8 + random.nextDouble() * 1.2, onFluid,
						flakes.get(random.nextInt(flakes.size()))));
			}
			return;
		}
		// A splash would be left hanging in the air when a body moves on, so only droplets come off those.
		if (!onBody && (!onFluid || Settings.RIPPLES.get())) {
			List<TextureAtlasSprite> frames = (onFluid ? WindSprites.RAIN_RIPPLE : splash(level, random)).get();
			if (!frames.isEmpty()) {
				SplashParticle splash = new SplashParticle(level, hit, face, fall, onFluid, frames);
				// A little larger in the distance, where it would be only a few pixels.
				splash.enlarge((float) Mth.lerp(distance / FAR_RADIUS, 1, 1.8));
				Minecraft.getInstance().particleEngine.add(splash);
			}
		}
		if (distance > DETAILED || !Settings.DROPLETS.get()) {
			return;
		}
		throwDroplets(level, hit, face, fall, onFluid ? 1 : 1 + random.nextInt(3), random);
	}

	private static WindSprites splash(ClientLevel level, RandomSource random) {
		float size = random.nextFloat();
		return size < 0.45F ? WindSprites.RAIN_SPLASH_SMALL : size < 0.92F - 0.2F * level.getThunderLevel(1) ? WindSprites.RAIN_SPLASH : WindSprites.RAIN_SPLASH_BIG;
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
