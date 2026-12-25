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

/** Makes the wind visible around the player: lines of wind now and then, dust off dry ground when it blows hard, and splashes where rain lands. */
public final class WindEffects {
	/** The later ones only come with a stronger wind. */
	private static final WindSprites[] STREAKS = {WindSprites.WIND_CURL, WindSprites.WIND_WAVE, WindSprites.WIND_DOUBLE, WindSprites.WIND_SHORT,
			WindSprites.WIND_LOOP, WindSprites.WIND_LONG, WindSprites.WIND_RIBBON};
	private static final int CALM_STREAKS = 4;
	private static final WindSprites[] GRAINS = {WindSprites.DUST_GRAIN, WindSprites.DUST_MOTE};
	private static final WindSprites[] PUFFS = {WindSprites.DUST_PUFF, WindSprites.DUST_PUFF_WIDE, WindSprites.DUST_PUFF_TALL};
	private static final WindSprites[] BILLOWS = {WindSprites.DUST_BILLOW, WindSprites.DUST_BILLOW_WIDE};
	private static final WindSprites[] WHIRLS = {WindSprites.DUST_WHIRL};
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
		Landings.tick(level, camera, wind, amount);

		// About one line every ten seconds in a light breeze, and three a second in a thunderstorm.
		if (random.nextDouble() < amount * 0.15 * wind.strength() * wind.strength()) {
			BlockPos ground = randomGround(level, camera, random);
			if (ground != null) {
				addStreak(level, random.nextInt(wind.strength() > 0.45 ? STREAKS.length : CALM_STREAKS), ground.getX() + random.nextDouble(), ground.getY() + 1.5 + random.nextDouble() * 6,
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
		addLine(level, STREAKS[kind], x, y, z, wind, 0xFFFFFF);
	}

	private static void addLine(ClientLevel level, WindSprites sprites, double x, double y, double z, Wind wind, int color) {
		List<TextureAtlasSprite> frames = sprites.get();
		if (!frames.isEmpty()) {
			WindStreakParticle line = new WindStreakParticle(level, x, y, z, wind, frames, frames.size() * 2);
			double speed = 0.05 + 0.3 * wind.strength();
			line.setParticleSpeed(wind.x() * speed, 0, wind.z() * speed);
			line.setColor(ARGB.red(color) / 255F, ARGB.green(color) / 255F, ARGB.blue(color) / 255F);
			Minecraft.getInstance().particleEngine.add(line);
		}
	}

	private static void addDust(ClientLevel level, BlockPos above, Wind wind, RandomSource random) {
		double strength = wind.strength() * WindField.gust(level.getGameTime(), above.getX(), above.getZ());
		if (strength < DUST_STRENGTH) {
			return;
		}
		// A thin layer of snow does not count as ground, so it is found above it.
		boolean snow = level.getBlockState(above).is(Blocks.SNOW);
		BlockPos ground = snow ? above : above.below();
		BlockState state = level.getBlockState(ground);
		snow |= state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW);
		Biome.Precipitation falling = level.precipitationAt(above);
		if (!snow && !isDusty(state) || falling != Biome.Precipitation.NONE && !(snow && falling == Biome.Precipitation.SNOW)) {
			return;
		}

		double x = above.getX() + random.nextDouble();
		double y = above.getY() + (snow ? 0.15 : 0);
		double z = above.getZ() + random.nextDouble();
		int color = shade(state.getMapColor(level, ground).col, snow ? 1 : random.nextFloat());
		double choice = random.nextDouble();
		if (strength > 0.6 && choice < 0.12 * strength) {
			double size = 0.7 + strength * (0.3 + random.nextDouble() * 0.9);
			addDust(level, DustKind.BILLOW, BILLOWS, x, y, z, size, size * 0.7 + random.nextDouble() * random.nextDouble() * 2, 34 + random.nextInt(18), color, random);
		} else if (strength > 0.5 && choice > 0.998) {
			double size = 0.8 + random.nextDouble() * 0.7;
			addDust(level, DustKind.WHIRL, WHIRLS, x, y, z, size, size, 80 + random.nextInt(60), color, random);
		} else if (strength > 0.45 && choice < 0.2) {
			addLine(level, WindSprites.DUST_STREAK, x, y + 0.45, z, wind, color);
		} else if (choice < 0.5) {
			double size = 0.4 + 0.45 * Math.min(1, strength) + random.nextDouble() * 0.15;
			// Most dust keeps close to the ground.
			addDust(level, DustKind.PUFF, PUFFS, x, y, z, size, size * 0.4 + random.nextDouble() * random.nextDouble() * 1.2, 16 + random.nextInt(10), color, random);
		} else {
			addDust(level, DustKind.GRAIN, GRAINS, x, y, z, 0.23, 0.1 + random.nextDouble() * random.nextDouble() * 3, 30 + random.nextInt(30), color, random);
		}
	}

	private static void addDust(ClientLevel level, DustKind kind, WindSprites[] looks, double x, double y, double z, double size, double hover, int lifetime, int color,
			RandomSource random) {
		List<TextureAtlasSprite> frames = looks[random.nextInt(looks.length)].get();
		if (frames.isEmpty()) {
			return;
		}
		// The pictures of grains are different grains, not frames.
		if (kind == DustKind.GRAIN) {
			frames = List.of(frames.get(random.nextInt(frames.size())));
		}
		double speed = (kind == DustKind.WHIRL ? 0.2 : 0.4) * (0.8 + random.nextDouble() * 0.4);
		DustParticle dust = new DustParticle(kind, level, x, y + hover, z, frames, lifetime, speed, hover);
		dust.scaleTo((float) size);
		dust.setColor(ARGB.red(color) / 255F, ARGB.green(color) / 255F, ARGB.blue(color) / 255F);
		Minecraft.getInstance().particleEngine.add(dust);
	}

	/**
	 * Dust that had the colour of the ground could not be seen against it, so some is darker and some is lighter.
	 *
	 * @param light from 0 for the darkest to 1 for the lightest
	 */
	private static int shade(int color, float light) {
		return ARGB.srgbLerp(light, ARGB.scaleRGB(color, 0.84F), ARGB.srgbLerp(0.5F, color, 0xFFFFFF)) & 0xFFFFFF;
	}

	private static boolean isDusty(BlockState state) {
		return state.is(BlockTags.SAND) || state.is(BlockTags.CONCRETE_POWDERS) || state.is(Blocks.GRAVEL)
				|| state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.DIRT_PATH);
	}
}
