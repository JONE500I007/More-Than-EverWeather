package net.more.weather.wind;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

import net.more.weather.wind.WindField.Wind;
import org.junit.jupiter.api.Test;

/** Lets particles loose in many random worlds, and looks for anything impossible or odd. */
class ParticleSimulationTest {
	/** ./gradlew :common:test -Pworlds=1000 tries ten times as many. */
	private static final int WORLDS_OF_EACH_KIND = Integer.getInteger("worlds", 100);
	private static final int SPECKS = 12;
	private static final int TICKS = 200;

	/** What is counted while watching specks. All but the first two are odd rather than impossible. */
	private static final class Tally {
		long ticks;
		int specks;
		int insideBlocks;
		int throughBlocks;
		int trembling;
		int hanging;
		int againstWind;
		int tooHigh;
		String example = "";

		void odd(String what, long seed, DustFlow dust) {
			if (this.example.isEmpty()) {
				this.example = String.format("%s seed %d at %.2f %.2f %.2f", what, seed, dust.x(), dust.y(), dust.z());
			}
		}
	}

	@Test
	void dustBehavesInRandomWorlds() {
		Map<RandomWorld.Kind, Tally> tallies = new EnumMap<>(RandomWorld.Kind.class);
		long start = System.nanoTime();
		for (RandomWorld.Kind kind : RandomWorld.Kind.values()) {
			Tally tally = new Tally();
			tallies.put(kind, tally);
			for (int world = 0; world < WORLDS_OF_EACH_KIND; world++) {
				long seed = kind.ordinal() * 100_000L + world;
				simulate(kind, seed, tally);
			}
		}
		double microseconds = (System.nanoTime() - start) / 1000.0;

		long ticks = 0;
		Tally all = new Tally();
		System.out.printf("%-13s %6s %7s %8s %10s %8s %12s %8s  %s%n", "world", "specks", "inside", "through", "trembling", "hanging", "against wind", "too high", "first oddity");
		for (Map.Entry<RandomWorld.Kind, Tally> entry : tallies.entrySet()) {
			Tally t = entry.getValue();
			System.out.printf("%-13s %6d %7d %8d %10d %8d %12d %8d  %s%n", entry.getKey(), t.specks, t.insideBlocks, t.throughBlocks, t.trembling, t.hanging, t.againstWind, t.tooHigh, t.example);
			ticks += t.ticks;
			all.specks += t.specks;
			all.insideBlocks += t.insideBlocks;
			all.throughBlocks += t.throughBlocks;
			all.trembling += t.trembling;
			all.hanging += t.hanging;
			all.againstWind += t.againstWind;
			all.tooHigh += t.tooHigh;
		}
		System.out.printf("%d specks, %d steps, %.2f microseconds a step with the checks%n", all.specks, ticks, microseconds / ticks);

		assertEquals(0, all.insideBlocks, "dust went into blocks");
		assertEquals(0, all.throughBlocks, "dust went through blocks");
		double few = all.specks * 0.01;
		assertTrue(all.trembling <= few, "trembling: " + all.trembling);
		assertTrue(all.hanging <= few, "hanging in the air: " + all.hanging);
		assertTrue(all.againstWind <= few, "blown against the wind: " + all.againstWind);
		assertTrue(all.tooHigh <= few, "too high: " + all.tooHigh);
	}

	private static void simulate(RandomWorld.Kind kind, long seed, Tally tally) {
		Random random = new Random(seed);
		RandomWorld world = new RandomWorld(kind, random);
		double time = random.nextDouble() * 1e6;
		double rain = random.nextInt(3) == 0 ? 0 : 1;
		double thunder = rain * random.nextInt(2);

		for (int i = 0; i < SPECKS; i++) {
			double x = random.nextDouble() * RandomWorld.SIZE;
			double z = random.nextDouble() * RandomWorld.SIZE;
			double hover = random.nextDouble() * random.nextDouble() * 3;
			double y = world.heightAt((int) x, (int) z) + 0.1 + hover;
			// Some start under roofs and in tunnels, which dust can be blown into.
			if (random.nextInt(3) == 0) {
				y = 0.1 + random.nextInt(4);
			}
			if (world.at(x, y, z)) {
				continue;
			}
			tally.specks++;
			watch(world, new DustFlow(x, y, z, random.nextBoolean() ? 1 : -1), time, rain, thunder, 0.32 + random.nextDouble() * 0.16, hover, seed, tally);
		}
	}

	private static void watch(RandomWorld world, DustFlow dust, double time, double rain, double thunder, double speed, double hover, long seed, Tally tally) {
		double[] xs = new double[TICKS + 1];
		double[] ys = new double[TICKS + 1];
		double[] zs = new double[TICKS + 1];
		double[] walked = new double[TICKS + 1];
		xs[0] = dust.x();
		ys[0] = dust.y();
		zs[0] = dust.z();
		boolean trembled = false;
		boolean hung = false;
		boolean wentBack = false;
		boolean flewHigh = false;
		int highTicks = 0;
		int freeTicks = 0;
		int[] turns = new int[TICKS + 1];
		for (int t = 1; t <= TICKS; t++) {
			Wind wind = WindField.at(time + t, rain, thunder);
			Wind local = WindField.gusts(time + t).local(wind, dust.x(), dust.z());
			double strength = local.strength();
			double lift = 1 + 2.5 * strength;
			dust.tick(local.x(), local.z(), speed * strength * DustFlow.nearGround(hover), hover, lift, world);
			tally.ticks++;
			xs[t] = dust.x();
			ys[t] = dust.y();
			zs[t] = dust.z();
			double step = Math.sqrt(square(xs[t] - xs[t - 1]) + square(ys[t] - ys[t - 1]) + square(zs[t] - zs[t - 1]));
			walked[t] = walked[t - 1] + step;
			turns[t] = turns[t - 1] + (t > 1 && turnsBack(xs, ys, zs, t) ? 1 : 0);

			if (!Double.isFinite(step) || step > 1 || world.at(xs[t], ys[t], zs[t])) {
				tally.insideBlocks++;
				tally.odd("inside", seed, dust);
				return;
			}
			if (crosses(world, xs[t - 1], ys[t - 1], zs[t - 1], xs[t], ys[t], zs[t])) {
				tally.throughBlocks++;
				tally.odd("through", seed, dust);
				return;
			}

			freeTicks = dust.isStalled() || dust.isSheltered() ? 0 : freeTicks + 1;
			if (t >= 30) {
				if (!trembled && turns[t] - turns[t - 30] >= 6) {
					trembled = true;
					tally.trembling++;
					tally.odd("trembling", seed, dust);
				}
				if (!hung && freeTicks > 30 && walked[t] - walked[t - 30] < 0.1 && !world.at(xs[t], ys[t] - 0.3 - hover, zs[t])) {
					hung = true;
					tally.hanging++;
					tally.odd("hanging", seed, dust);
				}
			}
			if (t >= 60 && !wentBack && (xs[t] - xs[t - 60]) * wind.x() + (zs[t] - zs[t - 60]) * wind.z() < -1.5) {
				wentBack = true;
				tally.againstWind++;
				tally.odd("against wind", seed, dust);
			}
			boolean high = true;
			for (double down = 0; down < lift + hover + 1.5; down += 0.25) {
				high &= !world.at(xs[t], ys[t] - down, zs[t]);
			}
			// Coming down from a high place takes a while, and is not odd.
			highTicks = high && t > 10 && ys[t] > ys[t - 10] - 0.5 ? highTicks + 1 : 0;
			if (!flewHigh && highTicks > 40) {
				flewHigh = true;
				tally.tooHigh++;
				tally.odd("too high", seed, dust);
			}
		}
	}

	private static double square(double value) {
		return value * value;
	}

	/** Whether it suddenly goes back the way it came. Swinging round slowly in an eddy is fine. */
	private static boolean turnsBack(double[] xs, double[] ys, double[] zs, int t) {
		double beforeX = xs[t - 1] - xs[t - 2];
		double beforeY = ys[t - 1] - ys[t - 2];
		double beforeZ = zs[t - 1] - zs[t - 2];
		double nowX = xs[t] - xs[t - 1];
		double nowY = ys[t] - ys[t - 1];
		double nowZ = zs[t] - zs[t - 1];
		return beforeX * nowX + beforeY * nowY + beforeZ * nowZ < -0.0002;
	}

	/** Whether there is a block in the way whichever axis it moved along first. */
	private static boolean crosses(RandomWorld world, double x0, double y0, double z0, double x1, double y1, double z1) {
		int[][] orders = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}};
		double[] to = {x1, y1, z1};
		for (int[] order : orders) {
			double[] at = {x0, y0, z0};
			boolean free = true;
			for (int axis : order) {
				double from = at[axis];
				for (int i = 1; i <= 20 && free; i++) {
					at[axis] = from + (to[axis] - from) * i / 20;
					free = !world.at(at[0], at[1], at[2]);
				}
			}
			if (free) {
				return false;
			}
		}
		return true;
	}

	@Test
	void rainAndSnowColumnsEndAtTheFirstBlock() {
		Random random = new Random(1);
		int columns = 0;
		int tooLow = 0;
		int tooHigh = 0;
		for (RandomWorld.Kind kind : RandomWorld.Kind.values()) {
			for (int i = 0; i < 100; i++) {
				RandomWorld world = new RandomWorld(kind, random);
				double angle = random.nextDouble() * 2 * Math.PI;
				double slope = random.nextDouble() * 0.8;
				double slopeX = Math.cos(angle) * slope;
				double slopeZ = Math.sin(angle) * slope;
				double pivot = random.nextDouble() * 12;
				for (int n = 0; n < 200; n++) {
					double x = random.nextInt(RandomWorld.SIZE) + 0.5;
					double z = random.nextInt(RandomWorld.SIZE) + 0.5;
					int top = RandomWorld.HEIGHT + 1;
					int end = SlantedFall.surface(x, z, slopeX, slopeZ, pivot, top, -3, world);
					// Followed again in tiny steps, to find where it really meets the ground.
					double real = top;
					while (real > -3 && world.heightAt((int) Math.floor(x + slopeX * (pivot - real)), (int) Math.floor(z + slopeZ * (pivot - real))) <= real) {
						real -= 0.02;
					}
					columns++;
					tooLow += end < real - 1.05 ? 1 : 0;
					tooHigh += end > real + 1.05 ? 1 : 0;
				}
			}
		}
		System.out.printf("%d columns, %d end more than a block too low, %d too high%n", columns, tooLow, tooHigh);
		assertTrue(tooLow + tooHigh < columns * 0.01, tooLow + " too low, " + tooHigh + " too high");
	}
}
