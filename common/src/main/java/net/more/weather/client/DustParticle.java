package net.more.weather.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;

import net.more.weather.wind.DustFlow;
import net.more.weather.wind.WindField.Wind;

/**
 * Dust that flows around blocks. Where a lot of it is held up it gathers into a cloud, until there is enough to spill over.
 * In the calm behind walls, and when it has flown for long enough, it comes down and lies on the ground until it fades. */
final class DustParticle extends WindParticle {
	private static final int STALLED_TICKS = 5;
	private static final int FULL = 14;
	private static final int CLOUD_FRAME_TICKS = 3;
	private static final int LYING_TICKS = 70;
	/** The last frames of a puff are almost empty, so it lies down as it looks before that. */
	private static final int LAST_FRAME = 4;
	private static final int LOOP_FRAME_TICKS = 2;

	/** The cloud in each place where dust is gathering. */
	private static final Map<BlockPos, DustParticle> CLOUDS = new HashMap<>();

	private final DustKind kind;
	private final Solids solids;
	private final DustFlow flow;
	private final double speed;
	private final double hover;
	private int stalledTicks;
	private boolean settling;
	private int lyingTicks;
	/** How many specks are in this cloud, or 0 for a single speck. */
	private int gathered;
	private BlockPos cloudPos;
	private long lastTick;

	DustParticle(DustKind kind, ClientLevel level, double x, double y, double z, List<TextureAtlasSprite> frames, int lifetime, double speed, double hover) {
		super(level, x, y, z, frames, lifetime);
		this.kind = kind;
		this.solids = new Solids(level);
		this.flow = new DustFlow(x, y, z, this.random.nextBoolean() ? 1 : -1);
		this.speed = speed;
		this.hover = hover;
	}

	@Override
	public void tick() {
		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
		this.lastTick = this.level.getGameTime();
		this.age++;
		if (this.solids.at(this.x, this.y, this.z)) {
			this.remove();
			return;
		}
		if (this.lyingTicks > 0) {
			this.lie();
			return;
		}
		if (this.age >= this.lifetime) {
			// The big kinds and clouds have already faded, and dust that finds no ground to lie on is gone after a while too.
			if (!this.kind.settles || this.gathered > 0 || this.age >= this.lifetime + 60) {
				this.remove();
				return;
			}
			this.settling = true;
		}

		Wind wind = ClientWind.local(this.x, this.z);
		double strength = wind.strength();
		// A cloud is carried higher the more dust is in it, so in the end it spills over the wall that held it up.
		double lift = 1 + 2.5 * strength + (this.gathered >= FULL ? 8 : 0);
		this.flow.tick(wind.x(), wind.z(), this.speed * strength * DustFlow.nearGround(this.hover) * (this.settling ? 0.3 : 1), this.settling ? 0 : this.hover, lift, this.solids);
		this.setPos(this.flow.x(), this.flow.y(), this.flow.z());

		if (this.gathered > 0) {
			this.tickCloud();
		} else if (!this.kind.settles) {
			this.alpha = Math.min(1, Math.min(this.age / 6F, (this.lifetime - this.age) / 12F));
			if (this.kind.loops) {
				this.setSprite(this.frames.get(this.age / LOOP_FRAME_TICKS % this.frames.size()));
			} else {
				this.showFrameForAge();
			}
		} else {
			this.setSprite(this.frames.get(Math.min(this.age * this.frames.size() / this.lifetime, Math.min(LAST_FRAME, this.frames.size() - 1))));
			if ((this.settling || this.flow.isSheltered()) && this.flow.isOnGround(this.solids)) {
				this.lie();
				return;
			}
			this.stalledTicks = this.flow.isStalled() ? this.stalledTicks + 1 : 0;
			if (this.stalledTicks >= STALLED_TICKS) {
				this.gather();
			}
		}
	}

	private void lie() {
		if (this.lyingTicks++ >= LYING_TICKS || !this.flow.isOnGround(this.solids)) {
			this.remove();
		}
		this.alpha = 1 - (float) this.lyingTicks / LYING_TICKS;
	}

	DustKind kind() {
		return this.kind;
	}

	boolean isLying() {
		return this.lyingTicks > 0;
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		float usual = this.alpha;
		this.alpha *= (float) Settings.factor(Settings.DUST_OPACITY);
		if (this.isLying()) {
			this.extractLying(state, camera, partialTick);
		} else {
			super.extract(state, camera, partialTick);
		}
		this.alpha = usual;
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
			this.quadSize = 0.3F * (float) Settings.factor(Settings.DUST_SIZE);
		}
	}

	private void tickCloud() {
		this.setSprite(this.frames.get(this.age / CLOUD_FRAME_TICKS % this.frames.size()));
		float size = (0.3F + 0.5F * Math.min(this.gathered, FULL) / FULL) * (float) Settings.factor(Settings.DUST_SIZE);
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
