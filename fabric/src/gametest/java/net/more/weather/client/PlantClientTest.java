package net.more.weather.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.biome.Biome;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.wind.WindField.Wind;

/** Looks at plants in the wind and compares pictures taken a moment apart. */
public class PlantClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!System.getProperty("more-than-everweather.test", "all").matches("all|plants")) {
			return;
		}
		Quiet.mute(context);
		context.runOnClient(minecraft -> minecraft.options.particles().set(ParticleStatus.MINIMAL));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			// Messages that fade would count as movement.
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("time set noon");
			server.runCommand("gamemode spectator @a");
			world.getConnection().waitForChunksRender();
			boolean sodium = FabricLoader.getInstance().isModLoaded("sodium");
			check(context.computeOnClient(minecraft -> sodium ? SwayShader.isAppliedToSodium() : SwayShader.isApplied()), "the terrain shader was not changed");

			// The same garden twice, in the open and in a closed room. A desert has storms without rain.
			server.runCommand("gamerule minecraft:random_tick_speed 0");
			server.runCommand("forceload add -48 -48 112 64");
			context.waitTicks(20);
			// The game refuses to change more than 32768 blocks at once.
			for (int x = -48; x < 112; x += 32) {
				for (int z = -48; z < 64; z += 32) {
					server.runCommand("fillbiome " + x + " -64 " + z + " " + (x + 31) + " -40 " + (z + 31) + " minecraft:desert");
				}
			}
			garden(server, 0);
			server.runCommand("fill 18 -61 -4 32 -52 12 minecraft:light_gray_concrete hollow");
			garden(server, 24);
			server.runCommand("fill 20 -53 1 30 -53 2 minecraft:glowstone");
			context.waitTicks(40);
			// Items bob up and down, which would count as movement.
			server.runCommand("kill @e[type=item]");
			check(mark(context, 0, -60, 6) != 0, "grass in the open should be marked");
			check(mark(context, 24, -60, 6) == 0, "grass in a closed room should not be marked");
			check((mark(context, 1, -59, 6) & 7) == 1, "the upper half of tall grass should know that it is one block up");
			check((mark(context, 4, -58, 7) & 7) == 2, "the top of sugar cane should know that it is two blocks up");
			check((mark(context, -3, -58, 8) & 7) == 1, "the end of a hanging plant should know how far it is from the ceiling");
			check(mark(context, 0, -61, 6) == 0, "concrete should not be marked");

			view(server, 0);
			context.waitTicks(20);
			int calm = moving(context, "calm");
			server.runCommand("weather thunder");
			server.runCommand("sky wind 75");
			context.waitTicks(150);
			check(context.computeOnClient(minecraft -> minecraft.level.getPrecipitationAt(new BlockPos(0, -60, 6))) == Biome.Precipitation.NONE,
					"rain would count as movement");
			for (int i = 0; i < 4; i++) {
				context.takeScreenshot("plants-storm-" + i);
				context.waitTicks(7);
			}
			int storm = moving(context, "storm");
			view(server, 24);
			context.waitTicks(20);
			int indoors = moving(context, "indoors");
			MoreThanEverWeather.LOGGER.info("Moving pixels in 1000: calm {}, storm {}, indoors {}", calm, storm, indoors);

			// From the side, so that the wind goes from left to right.
			Wind wind = context.computeOnClient(minecraft -> ClientWind.at(minecraft.level, 1));
			float across = (float) Math.toDegrees(Math.atan2(-wind.x(), wind.z())) - 90;
			field(server);
			for (int i = 0; i < 3; i++) {
				double yaw = Math.toRadians(across);
				server.runCommand("tp @p " + (70.5 + Math.sin(yaw) * 5) + " -59.4 " + (0.5 - Math.cos(yaw) * 5) + " " + across + " 8");
				context.waitTicks(i == 0 ? 60 : 9);
				context.takeScreenshot("plants-side-" + i);
			}
			server.runCommand("tp @p 70 -52 -22 0 25");
			context.waitTicks(20);
			for (int i = 0; i < 4; i++) {
				context.takeScreenshot("plants-field-" + i);
				context.waitTicks(10);
			}

			// Leaves are drawn in another way when they are not see-through.
			for (boolean cutout : new boolean[] {false, true}) {
				context.runOnClient(minecraft -> {
					minecraft.options.cutoutLeaves().set(cutout);
				});
				server.runCommand("tp @p 70 -56 26 0 -5");
				context.waitTicks(40);
				context.takeScreenshot("plants-tree-" + (cutout ? "fancy" : "fast"));
				int tree = moving(context, "tree");
				MoreThanEverWeather.LOGGER.info("Moving pixels of the tree in 1000: {}", tree);
				check(tree > 3, "leaves should move in a storm");
			}

			view(server, 0);
			context.runOnClient(minecraft -> minecraft.options.improvedTransparency().set(!minecraft.options.improvedTransparency().get()));
			context.waitTicks(40);
			check(moving(context, "transparency") > 10, "plants should move with the other way of drawing transparent blocks");
			context.runOnClient(minecraft -> minecraft.options.improvedTransparency().set(!minecraft.options.improvedTransparency().get()));

			java.util.concurrent.CompletableFuture<Void> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
			context.waitFor(minecraft -> reload.isDone(), 1200);
			context.waitFor(minecraft -> minecraft.gui.overlay() == null, 400);
			view(server, 0);
			context.waitTicks(40);
			int reloaded = moving(context, "reloaded");
			check(calm > 0, "plants should move a little in calm weather");
			check(storm > 10 && storm > calm, "plants should move more in a storm, but calm was " + calm + " and the storm " + storm);
			check(indoors == 0, "plants in a closed room should stand still, but " + indoors + " in 1000 pixels changed");
			check(reloaded > 10, "plants should still move after a reload");

			still(context, server);
			longPlants(context, server);
			farAway(context, server);
			nether(context, server);
		}
	}

	/** The world is frozen and the camera moves a tiny bit over the edge of a block. The plants must not jump. */
	private static void still(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tick freeze");
		// The same tiny step up, to the side and forwards, first inside of a block and then over its edge.
		double[] inside = {-59.5, 0.5, 1.5};
		double[] edge = {-59, 1, 2};
		for (int axis = 0; axis < 3; axis++) {
			int[] changed = new int[2];
			for (int over = 0; over < 2; over++) {
				double[] at = inside.clone();
				at[axis] = over == 1 ? edge[axis] : inside[axis] + 0.25;
				BufferedImage[] pictures = new BufferedImage[2];
				for (int side = 0; side < 2; side++) {
					double[] moved = at.clone();
					moved[axis] += side == 0 ? -0.002 : 0.002;
					server.runCommand("tp @p " + moved[1] + " " + moved[0] + " " + moved[2] + " 0 0");
					context.waitTicks(15);
					pictures[side] = read(context.takeScreenshot("plants-camera-" + axis + "-" + over + "-" + side));
				}
				changed[over] = changed(pictures[0], pictures[1]);
			}
			MoreThanEverWeather.LOGGER.info("Changed pixels in 1000 after a tiny step along axis {}: {} in a block, {} over its edge", axis, changed[0], changed[1]);
			check(changed[1] <= changed[0] + 3, "plants should not jump when the camera moves to the next block");
		}
		server.runCommand("tick unfreeze");
	}

	/** Plants of many blocks that go through the edge of a section, at -48, and plants under water. */
	private static void longPlants(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("fill -6 -61 -30 6 -45 -30 minecraft:gray_concrete");
		server.runCommand("fill -4 -52 -31 4 -52 -34 minecraft:dirt");
		server.runCommand("fill -4 -52 -33 4 -52 -33 minecraft:frosted_ice");
		for (int y = -51; y < -44; y++) {
			set(server, -3, y, -32, "sugar_cane");
		}
		set(server, 0, -41, -32, "stone");
		for (int y = -51; y < -41; y++) {
			set(server, 0, y, -32, "pale_hanging_moss[tip=" + (y == -51) + "]");
		}
		tall(server, 3, -32, "sunflower");
		set(server, 3, -49, -32, "sunflower[half=lower]");
		set(server, 3, -48, -32, "sunflower[half=upper]");
		server.runCommand("setblock 3 -50 -32 minecraft:dirt");
		server.runCommand("fill 5 -52 -34 8 -48 -31 minecraft:glass");
		server.runCommand("fill 6 -51 -33 7 -49 -32 minecraft:water");
		set(server, 6, -51, -32, "seagrass");
		server.runCommand("kill @e[type=item]");
		context.waitTicks(40);
		for (int y = -51; y < -44; y++) {
			check((mark(context, -3, y, -32) & 7) == y + 51, "sugar cane at " + y + " should count the blocks below it");
		}
		check((mark(context, 0, -51, -32) & 7) == 7, "hanging plants should count up to 7 blocks");
		check(mark(context, 6, -51, -32) == 0, "plants under water should not be marked");
		server.runCommand("tp @p 1 -47.5 -41 0 5");
		context.waitTicks(40);
		for (int i = 0; i < 3; i++) {
			context.takeScreenshot("plants-long-" + i);
			context.waitTicks(9);
		}
	}

	/** So far from the spawn that floats only count in steps of 2 blocks. */
	private static void farAway(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute in minecraft:overworld run tp @a 20000000.5 -59.3 -20000000.5 0 0");
		context.waitTicks(100);
		server.runCommand("fillbiome 19999980 -64 -20000010 20000010 -40 -19999980 minecraft:desert");
		server.runCommand("fill 19999995 -60 -19999990 20000005 -56 -19999990 minecraft:gray_concrete");
		for (int i = -4; i <= 4; i++) {
			int x = 20000000 + i;
			if (i % 2 == 0) {
				tall(server, x, -19999995, "sunflower");
			} else {
				set(server, x, -60, -19999995, "poppy");
			}
		}
		context.waitTicks(60);
		int far = moving(context, "far");
		MoreThanEverWeather.LOGGER.info("Moving pixels in 1000 at 20 million blocks: {}", far);
		check(far > 3, "plants should move far away from the spawn, but only " + far + " in 1000 pixels changed");
	}

	private static void nether(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute in minecraft:the_nether run tp @a 0 90 0");
		context.waitTicks(60);
		server.runCommand("execute in minecraft:the_nether run fill -5 85 -5 5 95 8 minecraft:glowstone hollow");
		server.runCommand("execute in minecraft:the_nether run fill -4 86 3 4 86 3 minecraft:crimson_roots strict");
		server.runCommand("execute in minecraft:the_nether run tp @a 0.5 87 0.5 0 10");
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(40);
		check(mark(context, 0, 86, 3) == 0, "there is no wind in the nether");
	}

	private static void garden(TestServerContext server, int x) {
		server.runCommand("fill " + (x - 5) + " -61 4 " + (x + 5) + " -61 10 minecraft:gray_concrete");
		server.runCommand("fill " + (x - 5) + " -61 6 " + (x + 3) + " -61 7 minecraft:grass_block");
		server.runCommand("fill " + (x - 5) + " -60 11 " + (x + 5) + " -56 11 minecraft:gray_concrete");
		set(server, x, -60, 6, "short_grass");
		tall(server, x + 1, 6, "tall_grass");
		set(server, x + 2, -60, 6, "poppy");
		set(server, x - 1, -60, 6, "oxeye_daisy");
		tall(server, x - 2, 7, "sunflower");
		tall(server, x + 2, 7, "rose_bush");
		set(server, x - 3, -60, 6, "fern");
		set(server, x - 4, -60, 6, "oak_sapling");
		set(server, x, -61, 7, "farmland");
		set(server, x, -60, 7, "wheat[age=7]");
		set(server, x + 4, -61, 7, "sand");
		// Sugar cane may stand next to this, and unlike water it does not move.
		set(server, x + 4, -61, 6, "frosted_ice");
		for (int y = -60; y < -57; y++) {
			set(server, x + 4, y, 7, "sugar_cane");
		}
		set(server, x - 3, -56, 8, "stone");
		set(server, x - 3, -57, 8, "pale_hanging_moss[tip=false]");
		set(server, x - 3, -58, 8, "pale_hanging_moss[tip=true]");
		set(server, x - 1, -58, 10, "vine[south=true]");
		set(server, x + 1, -57, 9, "oak_leaves[persistent=true]");
		set(server, x + 2, -57, 9, "oak_leaves[persistent=true]");
	}

	private static void set(TestServerContext server, int x, int y, int z, String block) {
		server.runCommand("setblock " + x + " " + y + " " + z + " minecraft:" + block + " strict");
	}

	private static void tall(TestServerContext server, int x, int z, String block) {
		set(server, x, -60, z, block + "[half=lower]");
		set(server, x, -59, z, block + "[half=upper]");
	}

	private static void view(TestServerContext server, int x) {
		server.runCommand("tp @p " + (x + 0.5) + " -59.3 1.5 0 0");
	}

	/** A row of plants for a view from the side, a field and a tree. */
	private static void field(TestServerContext server) {
		server.runCommand("fill 50 -60 -15 90 -60 15 minecraft:short_grass strict");
		server.runCommand("fill 66 -60 -4 75 -60 5 minecraft:air");
		int[] at = {68, 69, 70, 71, 72};
		String[] plants = {"poppy", "short_grass", "tall", "fern", "dandelion"};
		for (int i = 0; i < at.length; i++) {
			if (plants[i].equals("tall")) {
				tall(server, at[i], 0, "sunflower");
			} else {
				set(server, at[i], -60, 0, plants[i]);
			}
		}
		server.runCommand("fill 70 -60 36 70 -54 36 minecraft:oak_log");
		server.runCommand("fill 67 -56 33 73 -54 39 minecraft:oak_leaves[persistent=true] keep");
		server.runCommand("fill 68 -53 34 72 -52 38 minecraft:oak_leaves[persistent=true] keep");
	}

	private static int mark(ClientGameTestContext context, int x, int y, int z) {
		return context.computeOnClient(minecraft -> {
			BlockPos pos = new BlockPos(x, y, z);
			return PlantSway.mark(minecraft.level, pos, minecraft.level.getBlockState(pos));
		});
	}

	/** How many pixels in 1000 look different half a second later. The most of a few tries, because gusts come and go. */
	private static int moving(ClientGameTestContext context, String name) {
		int most = 0;
		for (int i = 0; i < 4; i++) {
			most = Math.max(most, movingOnce(context, name));
			context.waitTicks(5);
		}
		return most;
	}

	private static int movingOnce(ClientGameTestContext context, String name) {
		BufferedImage before = read(context.takeScreenshot("plants-moving-" + name + "-0"));
		context.waitTicks(10);
		BufferedImage after = read(context.takeScreenshot("plants-moving-" + name + "-1"));
		return changed(before, after);
	}

	private static int changed(BufferedImage before, BufferedImage after) {
		int changed = 0;
		for (int y = 0; y < before.getHeight(); y++) {
			for (int x = 0; x < before.getWidth(); x++) {
				int a = before.getRGB(x, y);
				int b = after.getRGB(x, y);
				int difference = Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255));
				// Compared with how bright the pixels are, because storms are dark.
				int light = (a >> 16 & 255) + (a >> 8 & 255) + (a & 255) + (b >> 16 & 255) + (b >> 8 & 255) + (b & 255);
				changed += difference > 20 && difference * 8 > light ? 1 : 0;
			}
		}
		return Math.round(1000F * changed / (before.getWidth() * before.getHeight()));
	}

	private static BufferedImage read(Path picture) {
		try {
			return ImageIO.read(picture.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
