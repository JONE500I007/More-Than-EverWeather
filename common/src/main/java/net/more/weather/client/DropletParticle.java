package net.more.weather.client;

import java.util.List;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** A droplet thrown up by a raindrop. It falls back, and may bounce once more. */
final class DropletParticle extends WindParticle {
	private static final double GRAVITY = 0.035;

	private final Solids solids;
	private boolean bounced;

	DropletParticle(ClientLevel level, double x, double y, double z, double speedX, double speedY, double speedZ, TextureAtlasSprite sprite) {
		super(level, x, y, z, List.of(sprite), 24);
		this.solids = new Solids(level);
		this.xd = speedX;
		this.yd = speedY;
		this.zd = speedZ;
		this.quadSize = 0.2F;
	}

	@Override
	public void tick() {
		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
		if (this.age++ >= this.lifetime) {
			this.remove();
			return;
		}

		this.yd -= GRAVITY;
		if (this.solids.at(this.x + this.xd, this.y + this.yd, this.z + this.zd)) {
			boolean onTop = this.yd < 0 && !this.solids.at(this.x + this.xd, this.y, this.z + this.zd);
			if (this.bounced || !onTop || this.random.nextBoolean()) {
				this.remove();
				return;
			}
			this.bounced = true;
			this.yd *= -0.4;
			this.xd *= 0.6;
			this.zd *= 0.6;
		} else {
			this.setPos(this.x + this.xd, this.y + this.yd, this.z + this.zd);
		}
	}
}
