package net.more.weather.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;

import net.more.weather.wind.DustFlow;
import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Wind;

/** Dust that flows around blocks. Where a lot of it is held up it gathers into a cloud, until there is enough to spill over. */
final class DustParticle extends WindParticle {
	private static final int STALLED_TICKS = 5;
	private static final int FULL = 14;
	private static final int CLOUD_FRAME_TICKS = 3;

	/** The cloud in each place where dust is gathering. */
	private static final Map<BlockPos, DustParticle> CLOUDS = new HashMap<>();

	private final Solids solids;
	private final DustFlow flow;
	private final double speed;
	private int stalledTicks;
	/** How many specks are in this cloud, or 0 for a single speck. */
	private int gathered;
	private BlockPos cloudPos;
	private long lastTick;

	DustParticle(ClientLevel level, double x, double y, double z, List<TextureAtlasSprite> frames, int lifetime, double speed) {
		super(level, x, y, z, frames, lifetime);
		this.solids = new Solids(level);
		this.flow = new DustFlow(x, y, z, this.random.nextBoolean() ? 1 : -1);
		this.speed = speed;
	}

	@Override
	public void tick() {
		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
		this.lastTick = this.level.getGameTime();
		if (this.age++ >= this.lifetime || this.solids.at(this.x, this.y, this.z)) {
			this.remove();
			return;
		}

		Wind wind = ClientWind.at(this.level, 1);
		double strength = wind.strength() * WindField.gust(this.level.getGameTime(), this.x, this.z);
		// A cloud is carried higher the more dust is in it, so in the end it spills over the wall that held it up.
		double lift = 1 + 2.5 * strength + (this.gathered >= FULL ? 8 : 0);
		this.flow.tick(wind.x(), wind.z(), this.speed * strength, lift, this.solids);
		this.setPos(this.flow.x(), this.flow.y(), this.flow.z());

		if (this.gathered > 0) {
			this.tickCloud();
		} else {
			this.showFrameForAge();
			this.stalledTicks = this.flow.isStalled() ? this.stalledTicks + 1 : 0;
			if (this.stalledTicks >= STALLED_TICKS) {
				this.gather();
			}
		}
	}

	/** Joins the cloud that is already here, or becomes one. */
	private void gather() {
		BlockPos here = BlockPos.containing(this.x, this.y, this.z);
		DustParticle cloud = CLOUDS.get(here);
		if (cloud != null && cloud.isGatheringIn(this.level)) {
			cloud.gathered++;
			cloud.lifetime = Math.min(cloud.lifetime + 8, cloud.age + 60);
			this.remove();
			return;
		}

		List<TextureAtlasSprite> frames = WindSprites.DUST_CLOUD.get();
		if (!frames.isEmpty()) {
			CLOUDS.values().removeIf(other -> !other.isGatheringIn(this.level));
			CLOUDS.put(here, this);
			this.cloudPos = here;
			this.gathered = 1;
			this.frames = frames;
			this.lifetime = this.age + 40;
			this.quadSize = 0.3F;
		}
	}

	private void tickCloud() {
		this.setSprite(this.frames.get(this.age / CLOUD_FRAME_TICKS % this.frames.size()));
		float size = 0.3F + 0.5F * Math.min(this.gathered, FULL) / FULL;
		this.quadSize += (size - this.quadSize) * 0.2F;
		this.alpha = Math.min(1, (this.lifetime - this.age) / 15F);
		if (this.gathered >= FULL && this.cloudPos != null) {
			// Lets go, and leaves room for the next cloud.
			CLOUDS.remove(this.cloudPos, this);
			this.cloudPos = null;
			this.lifetime = this.age + 50;
		}
	}

	/** Clouds stop ticking without being removed when the world is left or particles are cleared. */
	private boolean isGatheringIn(ClientLevel level) {
		return this.isAlive() && this.cloudPos != null && this.level == level && level.getGameTime() - this.lastTick <= 1;
	}

	int gathered() {
		return this.gathered;
	}
}
