package net.more.weather.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Wind;

/** Makes the wind visible around the player: lines of wind now and then, and dust off dry ground when it blows hard. */
public final class WindEffects {
	private static final WindSprites[] STREAKS = {WindSprites.WIND_CURL, WindSprites.WIND_WAVE, WindSprites.WIND_DOUBLE};
	private static final int NEAREST = 5;
	private static final int FARTHEST = 24;
	/** Nothing is made on ground further than this above or below the camera, such as over the player's head in a cave. */
	private static final int HEIGHT = 12;
	private static final double DUST_STRENGTH = 0.38;
	private static final int DUST_TRIES = 32;

	private WindEffects() {
	}

	/** Called every client tick, except while the game is paused or frozen. */
	public static void tick(ClientLevel level) {
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 camera = minecraft.gameRenderer.mainCamera().position();
		ClientWind.tick(level, camera);

		ParticleStatus status = minecraft.options.particles().get();
		if (status == ParticleStatus.MINIMAL || !level.canHaveWeather()) {
			return;
		}

		RandomSource random = level.getRandom();
		double amount = status == ParticleStatus.DECREASED ? 0.5 : 1;
		Wind wind = ClientWind.at(level, 1);

		// About one line every ten seconds in a light breeze, and three a second in a thunderstorm.
		if (random.nextDouble() < amount * 0.15 * wind.strength() * wind.strength()) {
			BlockPos ground = randomGround(level, camera, random);
			if (ground != null) {
				addStreak(level, random.nextInt(STREAKS.length), ground.getX() + random.nextDouble(), ground.getY() + 1.5 + random.nextDouble() * 6,
						ground.getZ() + random.nextDouble(), wind);
			}
		}

		for (int i = 0; i < DUST_TRIES; i++) {
			if (random.nextDouble() < amount * wind.strength()) {
				BlockPos ground = randomGround(level, camera, random);
				if (ground != null) {
					addDust(level, ground, wind, random);
				}
			}
		}
	}

	/** The air above a random piece of ground under the open sky near the camera, or null if the ground is too high or too low. */
	private static BlockPos randomGround(ClientLevel level, Vec3 camera, RandomSource random) {
		double angle = random.nextDouble() * 2 * Math.PI;
		double distance = Mth.lerp(random.nextDouble(), NEAREST, FARTHEST);
		BlockPos column = BlockPos.containing(camera.x + Math.cos(angle) * distance, camera.y, camera.z + Math.sin(angle) * distance);
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
		return Math.abs(ground.getY() - camera.y) <= HEIGHT ? ground : null;
	}

	public static void addStreak(ClientLevel level, int kind, double x, double y, double z, Wind wind) {
		List<TextureAtlasSprite> frames = STREAKS[kind].get();
		if (!frames.isEmpty()) {
			WindStreakParticle streak = new WindStreakParticle(level, x, y, z, wind, frames, 24);
			double speed = 0.05 + 0.3 * wind.strength();
			streak.setParticleSpeed(wind.x() * speed, 0, wind.z() * speed);
			Minecraft.getInstance().particleEngine.add(streak);
		}
	}

	private static void addDust(ClientLevel level, BlockPos above, Wind wind, RandomSource random) {
		double strength = wind.strength() * WindField.gust(level.getGameTime(), above.getX(), above.getZ());
		BlockPos ground = above.below();
		BlockState state = level.getBlockState(ground);
		if (strength < DUST_STRENGTH || !isDusty(state) || level.precipitationAt(above) != Biome.Precipitation.NONE) {
			return;
		}

		boolean puff = random.nextInt(3) == 0;
		List<TextureAtlasSprite> frames = (puff ? WindSprites.DUST_PUFF : WindSprites.DUST_MOTE).get();
		if (frames.isEmpty()) {
			return;
		}
		if (!puff) {
			frames = List.of(frames.get(random.nextInt(frames.size())));
		}

		double size = puff ? 0.75 : 0.25;
		WindParticle dust = new WindParticle(level, above.getX() + random.nextDouble(), above.getY() + size * 0.8 + random.nextDouble() * random.nextDouble() * (puff ? 1.5 : 4),
				above.getZ() + random.nextDouble(), frames, puff ? 16 + random.nextInt(8) : 30 + random.nextInt(30));
		dust.scaleTo((float) size);
		double speed = 0.4 * strength * (0.8 + random.nextDouble() * 0.4);
		dust.setParticleSpeed(wind.x() * speed, random.nextDouble() * 0.02, wind.z() * speed);
		int color = state.getMapColor(level, ground).col;
		// Lighter than the ground, or it could not be seen against it.
		dust.setColor(lighten(ARGB.red(color)), lighten(ARGB.green(color)), lighten(ARGB.blue(color)));
		Minecraft.getInstance().particleEngine.add(dust);
	}

	private static float lighten(int channel) {
		return 0.5F + 0.5F * channel / 255F;
	}

	private static boolean isDusty(BlockState state) {
		return state.is(BlockTags.SAND) || state.is(BlockTags.CONCRETE_POWDERS) || state.is(Blocks.GRAVEL)
				|| state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.DIRT_PATH);
	}
}
