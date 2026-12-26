package net.more.weather.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.AzaleaBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.CaveVinesPlantBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.LeafLitterBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.NetherFungusBlock;
import net.minecraft.world.level.block.SporeBlossomBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WeepingVinesBlock;
import net.minecraft.world.level.block.WeepingVinesPlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Decides which blocks move with the wind while a section is built. The result is a mark of 8 bits for sway.glsl, kept in the
 * part of each block face that the game leaves empty:
 *
 * <ul>
 * <li>3 bits for the kind of movement
 * <li>2 bits for how open to the sky the plant is, so plants in caves and houses stay still
 * <li>3 bits for the number of blocks between this one and the root, or the ceiling for hanging plants
 * </ul>
 */
public final class PlantSway {
	private static final int SOFT = 1;
	private static final int STIFF = 2;
	private static final int HANGING = 3;
	private static final int LEAVES = 4;
	private static final int VINE = 5;
	private static final int MAX_HEIGHT = 7;

	/** How far from a section Sodium keeps the blocks that it is building from. The region of the game itself is larger than any plant. */
	private static final int SODIUM_REACH = 2;

	/** Sections are built on several threads. */
	private static final ThreadLocal<Current> CURRENT = ThreadLocal.withInitial(Current::new);

	private PlantSway() {
	}

	/** Marks the faces that this thread adds from now on. */
	public static void begin(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		CURRENT.get().mark = mark(level, pos, state);
	}

	/** @param y the height of the bottom of the block in its section, with the offset of its model */
	public static void beginSodium(BlockAndTintGetter level, BlockPos pos, BlockState state, float y) {
		Current current = CURRENT.get();
		current.mark = mark(level, pos, state);
		int blocks = current.mark & MAX_HEIGHT;
		current.rootY = current.mark >> 5 == HANGING ? y + 1 + blocks : y - blocks;
	}

	public static void end() {
		CURRENT.get().mark = 0;
	}

	/** The mark for the faces that this thread is adding, or 0. */
	public static int current() {
		return CURRENT.get().mark;
	}

	/** The height of a corner in the 4 bits that Sodium has left for it: up to 2 blocks for soft plants and 7 for others. */
	public static int sodiumHeight(float y) {
		Current current = CURRENT.get();
		int kind = current.mark >> 5;
		if (current.mark == 0 || kind == LEAVES || kind == VINE) {
			return 0;
		}
		float height = kind == HANGING ? current.rootY - y : y - current.rootY;
		return Math.clamp(Math.round(height * (kind == SOFT ? 7 : 2)), 0, 15);
	}

	static int mark(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		Block block = state.getBlock();
		if (block instanceof LeavesBlock) {
			return LEAVES << 5;
		} else if (block instanceof SporeBlossomBlock) {
			// Its petals are flat and right below the ceiling, so they only tremble.
			return LEAVES << 5;
		} else if (block instanceof VineBlock) {
			return VINE << 5;
		} else if (!state.getFluidState().isEmpty()) {
			// The wind does not reach plants under water.
			return 0;
		} else if (block instanceof SugarCaneBlock) {
			return mark(level, pos, state, STIFF, -1);
		} else if (block instanceof WeepingVinesBlock || block instanceof WeepingVinesPlantBlock || block instanceof CaveVinesBlock
				|| block instanceof CaveVinesPlantBlock || block instanceof HangingMossBlock) {
			return mark(level, pos, state, HANGING, 1);
		} else if (block instanceof HangingRootsBlock
				|| block instanceof MangrovePropaguleBlock && state.getValue(MangrovePropaguleBlock.HANGING)) {
			return mark(level, pos, state, HANGING, 0);
		} else if (block instanceof DoublePlantBlock) {
			return mark(level, pos, state, SOFT, state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER ? -1 : 0);
		} else if (block instanceof VegetationBlock && !isRigid(block)) {
			return mark(level, pos, state, SOFT, 0);
		}
		return 0;
	}

	/** Plants that are solid, lie flat or are joined to a solid block. */
	private static boolean isRigid(Block block) {
		return block instanceof AzaleaBlock || block instanceof AttachedStemBlock || block instanceof LeafLitterBlock || block instanceof LilyPadBlock
				|| block instanceof MushroomBlock || block instanceof NetherFungusBlock;
	}

	/** @param step the way to the root for plants of several blocks, or 0 */
	private static int mark(BlockAndTintGetter level, BlockPos pos, BlockState state, int kind, int step) {
		int height = 0;
		BlockPos root = pos;
		if (step != 0) {
			BlockPos.MutableBlockPos next = pos.mutable();
			while (height < MAX_HEIGHT && isSamePlant(state, reach(level, height + 1).getBlockState(next.move(0, step, 0)))) {
				height++;
			}
			root = pos.above(step * height);
		}
		// All blocks of a plant use the light at its root, or they would come apart.
		int sky = reach(level, height).getBrightness(LightLayer.SKY, root);
		int open = sky >= 12 ? 3 : sky >= 9 ? 2 : sky >= 6 ? 1 : 0;
		return open == 0 ? 0 : kind << 5 | open << 3 | height;
	}

	/** Something to look up blocks with that are this far above or below the one being built. */
	private static BlockAndTintGetter reach(BlockAndTintGetter level, int distance) {
		ClientLevel whole = Minecraft.getInstance().level;
		return distance <= SODIUM_REACH || level instanceof RenderSectionRegion || whole == null ? level : whole;
	}

	private static boolean isSamePlant(BlockState state, BlockState other) {
		return state.is(other.getBlock()) || state.getBlock() instanceof GrowingPlantBlock && other.getBlock() instanceof GrowingPlantBlock;
	}

	private static final class Current {
		private int mark;
		private float rootY;
	}
}
