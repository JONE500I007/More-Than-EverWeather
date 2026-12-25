package net.more.weather.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.more.weather.wind.DustFlow;

/** What small particles bump into: the real shape of blocks, and the surface of water and lava. */
final class Solids implements DustFlow.Solid {
	private final ClientLevel level;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

	Solids(ClientLevel level) {
		this.level = level;
	}

	@Override
	public boolean at(double x, double y, double z) {
		BlockState state = this.level.getBlockState(this.pos.set(x, y, z));
		if (state.isAir()) {
			return false;
		}
		FluidState fluid = state.getFluidState();
		double insideY = y - this.pos.getY();
		if (!fluid.isEmpty() && insideY < fluid.getHeight(this.level, this.pos)) {
			return true;
		}
		if (state.isCollisionShapeFullBlock(this.level, this.pos)) {
			return true;
		}
		VoxelShape shape = state.getCollisionShape(this.level, this.pos);
		if (!shape.isEmpty()) {
			for (AABB box : shape.toAabbs()) {
				if (box.contains(x - this.pos.getX(), insideY, z - this.pos.getZ())) {
					return true;
				}
			}
		}
		return false;
	}
}
