package net.more.weather.wind;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.more.weather.wind.DustFlow.Solid;
import org.junit.jupiter.api.Test;

/** Dust starts at 0.5, 0.1, 0.5 on flat ground at height 0. Unless a test says otherwise the wind blows towards +x. */
class DustFlowTest {
	private static final double SPEED = 0.3;

	private double highest;
	private double furthestAside;
	private boolean stalled;

	private DustFlow blow(int ticks, double windX, double windZ, double lift, int side, Solid blocks) {
		Solid solid = (x, y, z) -> y < 0 || blocks.at(x, y, z);
		DustFlow dust = new DustFlow(0.5, 0.1, 0.5, side);
		this.highest = 0;
		this.furthestAside = 0;
		this.stalled = false;
		for (int i = 0; i < ticks; i++) {
			dust.tick(windX, windZ, SPEED, lift, solid);
			assertFalse(solid.at(dust.x(), dust.y(), dust.z()), "dust is inside a block at " + dust.x() + " " + dust.y() + " " + dust.z());
			this.highest = Math.max(this.highest, dust.y());
			this.furthestAside = Math.max(this.furthestAside, Math.abs(dust.z() - 0.5));
			this.stalled |= dust.isStalled();
		}
		return dust;
	}

	private static Solid box(double x0, double y0, double z0, double x1, double y1, double z1) {
		return (x, y, z) -> x >= x0 && x < x1 && y >= y0 && y < y1 && z >= z0 && z < z1;
	}

	@Test
	void blowsStraightAcrossOpenGround() {
		DustFlow dust = this.blow(60, 1, 0, 2, 1, (x, y, z) -> false);
		assertTrue(dust.x() > 14);
		assertTrue(this.highest < 0.2 && this.furthestAside < 0.01);
	}

	@Test
	void risesOverALowWallAndComesDownBehindIt() {
		DustFlow dust = this.blow(120, 1, 0, 2, 1, box(5, 0, -50, 6, 1, 50));
		assertTrue(this.highest > 1, "highest " + this.highest);
		assertTrue(dust.x() > 8, "x " + dust.x());
		assertTrue(dust.y() < 0.5, "it should come down again, y " + dust.y());
		assertTrue(this.furthestAside < 0.01);
	}

	@Test
	void climbsStairs() {
		DustFlow dust = this.blow(150, 1, 0, 2, 1, (x, y, z) -> x >= 4 && y < Math.min(6, Math.floor(x) - 3));
		assertTrue(dust.x() > 11 && dust.y() >= 6, "x " + dust.x() + " y " + dust.y());
	}

	@Test
	void goesRoundATallPillarOnTheNearestSide() {
		for (int side : new int[] {-1, 1}) {
			DustFlow dust = this.blow(150, 1, 0, 2, side, box(5, 0, 0, 7, 20, 4));
			assertTrue(dust.x() > 9, "x " + dust.x());
			assertTrue(dust.z() < 0, "the near end is at z 0, but it went to " + dust.z());
			assertTrue(this.highest < 0.5);
		}
	}

	@Test
	void goesRoundWhenTheWindIsAtAnAngle() {
		double diagonal = Math.sqrt(0.5);
		DustFlow dust = this.blow(200, diagonal, diagonal, 2, 1, box(4, 0, 4, 7, 20, 7));
		assertTrue(dust.x() + dust.z() > 16, "x " + dust.x() + " z " + dust.z());
	}

	@Test
	void stopsInAPocketItCannotLeave() {
		Solid pocket = (x, y, z) -> x > -2 && x < 6 && !(x < 5 && z >= 0 && z < 1);
		DustFlow dust = this.blow(150, 1, 0, 2, 1, pocket);
		assertTrue(dust.x() < 5 && dust.isStalled());
	}

	@Test
	void gathersInFrontOfALongHighWall() {
		DustFlow dust = this.blow(60, 1, 0, 2, 1, box(5, 0, -100, 6, 20, 100));
		assertTrue(dust.x() < 5 && this.stalled);
	}

	@Test
	void doesNotRiseThroughACeiling() {
		Solid tunnelEnd = (x, y, z) -> y >= 1 || x >= 5;
		DustFlow dust = this.blow(80, 1, 0, 5, 1, tunnelEnd);
		assertTrue(dust.x() < 5 && this.highest < 1);
	}

	@Test
	void doesNotSlipThroughAThinPane() {
		DustFlow dust = this.blow(200, 1, 0, 0, 1, box(5.4375, 0, -100, 5.5625, 20, 100));
		assertTrue(dust.x() < 5.5, "x " + dust.x());
	}

	@Test
	void falls() {
		DustFlow dust = this.blow(200, 1, 0, 2, 1, (x, y, z) -> false);
		assertTrue(dust.y() >= 0 && dust.y() < 0.1);
	}
}
