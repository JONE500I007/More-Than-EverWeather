package net.more.weather.wind;

/**
 * A speck of dust that the wind carries around blocks instead of through them: over what is low, round the side of what is
 * high, and to a standstill where it can do neither.
 */
public final class DustFlow {
	private static final double[] LOOK_AHEAD = {0.3, 0.6, 0.9};
	/** How far to look sideways for a way round. */
	private static final double LOOK_ASIDE = 4;
	/** Kept between the speck and the block it moves towards. */
	private static final double MARGIN = 0.2;
	private static final double STEP = 0.1;
	private static final double SINKING = -0.03;

	private double x;
	private double y;
	private double z;
	private double speedX;
	private double speedY;
	private double speedZ;
	/** The side it is going round: 1 or -1, or 0 when nothing is in the way. */
	private int side;
	private final int preferredSide;
	private boolean stalled;

	public DustFlow(double x, double y, double z, int preferredSide) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.preferredSide = preferredSide;
	}

	/**
	 * Moves on by one tick.
	 *
	 * @param windX the unit direction the wind blows towards
	 * @param speed blocks per tick in the open
	 * @param lift the highest obstacle, in blocks, that the wind can carry this over
	 */
	public void tick(double windX, double windZ, double speed, double lift, Solid solid) {
		double goalX = windX * speed;
		double goalY = SINKING;
		double goalZ = windZ * speed;
		this.stalled = false;

		if (!this.blockedAhead(this.x, this.y, this.z, windX, windZ, solid)) {
			this.side = 0;
		} else if (this.canRise(windX, windZ, lift, solid)) {
			this.side = 0;
			goalX *= 0.25;
			goalY = 0.05 + speed * 0.8;
			goalZ *= 0.25;
		} else {
			double wayRound = this.chooseSide(windX, windZ, solid);
			// With no way round in reach the wind has nowhere to go either, so dust gathers there.
			this.stalled = wayRound >= LOOK_ASIDE;
			double aside = this.side * speed * (this.stalled ? 0.3 : 0.9);
			goalX = -windZ * aside;
			goalZ = windX * aside;
		}

		this.speedX += (goalX - this.speedX) * 0.35;
		this.speedY += (goalY - this.speedY) * 0.35;
		this.speedZ += (goalZ - this.speedZ) * 0.35;
		this.move(solid);
	}

	private boolean blockedAhead(double fromX, double fromY, double fromZ, double windX, double windZ, Solid solid) {
		for (double distance : LOOK_AHEAD) {
			if (solid.at(fromX + windX * distance, fromY, fromZ + windZ * distance)) {
				return true;
			}
		}
		return false;
	}

	private boolean canRise(double windX, double windZ, double lift, Solid solid) {
		for (double height = 0.25; height <= lift; height += 0.25) {
			if (solid.at(this.x, this.y + height, this.z)) {
				return false;
			}
			if (!this.blockedAhead(this.x, this.y + height, this.z, windX, windZ, solid)) {
				return true;
			}
		}
		return false;
	}

	/** Sets the side with the nearest way round, and returns how far away that is, or infinity if both sides are closed. */
	private double chooseSide(double windX, double windZ, Solid solid) {
		int first = this.side != 0 ? this.side : this.preferredSide;
		double firstDistance = this.wayRound(first, windX, windZ, solid);
		// Keeps going the way it went unless that is a dead end, so it does not waver in front of a wall.
		if (this.side != 0 && firstDistance < Double.POSITIVE_INFINITY) {
			return firstDistance;
		}
		double otherDistance = this.wayRound(-first, windX, windZ, solid);
		if (Math.min(firstDistance, otherDistance) == Double.POSITIVE_INFINITY) {
			this.side = 0;
		} else {
			this.side = otherDistance < firstDistance ? -first : first;
		}
		return Math.min(firstDistance, otherDistance);
	}

	private double wayRound(int side, double windX, double windZ, Solid solid) {
		for (double distance = 0.5; distance < LOOK_ASIDE; distance += 0.5) {
			double besideX = this.x - windZ * side * distance;
			double besideZ = this.z + windX * side * distance;
			if (solid.at(besideX, this.y, besideZ)) {
				return Double.POSITIVE_INFINITY;
			}
			if (!this.blockedAhead(besideX, this.y, besideZ, windX, windZ, solid)) {
				return distance;
			}
		}
		return LOOK_ASIDE;
	}

	/** Moves in small steps, one axis at a time, so it slides along surfaces and cannot skip through thin ones. */
	private void move(Solid solid) {
		double longest = Math.max(Math.abs(this.speedX), Math.max(Math.abs(this.speedY), Math.abs(this.speedZ)));
		int steps = Math.max(1, (int) Math.ceil(longest / STEP));
		for (int i = 0; i < steps; i++) {
			double nextX = this.x + this.speedX / steps;
			if (solid.at(nextX, this.y, this.z) || solid.at(nextX + Math.signum(this.speedX) * MARGIN, this.y, this.z)) {
				this.speedX = 0;
			} else {
				this.x = nextX;
			}
			double nextY = this.y + this.speedY / steps;
			if (solid.at(this.x, nextY, this.z)) {
				this.speedY = 0;
			} else {
				this.y = nextY;
			}
			double nextZ = this.z + this.speedZ / steps;
			if (solid.at(this.x, this.y, nextZ) || solid.at(this.x, this.y, nextZ + Math.signum(this.speedZ) * MARGIN)) {
				this.speedZ = 0;
			} else {
				this.z = nextZ;
			}
		}
	}

	public double x() {
		return this.x;
	}

	public double y() {
		return this.y;
	}

	public double z() {
		return this.z;
	}

	/** Whether it is held against something too high to rise over and too wide to go round. */
	public boolean isStalled() {
		return this.stalled;
	}

	/** Tells whether a point is inside a block. */
	@FunctionalInterface
	public interface Solid {
		boolean at(double x, double y, double z);
	}
}
