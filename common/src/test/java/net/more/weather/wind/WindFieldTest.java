package net.more.weather.wind;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.more.weather.wind.WindField.Wind;
import org.junit.jupiter.api.Test;

class WindFieldTest {
	/** A new world, a long-running server, and one that has run for about 1,500 years. */
	private static final double[] START_TIMES = {0, 1e8, 1e12};

	@Test
	void directionIsAlwaysAUnitVectorAndStrengthStaysInRange() {
		for (double start : START_TIMES) {
			for (int t = 0; t < 400_000; t += 37) {
				for (double storm = 0; storm <= 1; storm += 0.5) {
					Wind wind = WindField.at(start + t, storm, storm);
					assertEquals(1, Math.hypot(wind.x(), wind.z()), 1e-9);
					assertTrue(wind.strength() >= 0.07 && wind.strength() <= 1, () -> "strength " + wind.strength());
				}
			}
		}
	}

	@Test
	void windAndGustsNeverJumpBetweenTicks() {
		for (double start : START_TIMES) {
			Wind before = WindField.at(start, 0, 0);
			double gustBefore = WindField.gust(start, 100, -250);
			for (int t = 1; t < 200_000; t++) {
				Wind wind = WindField.at(start + t, 0, 0);
				double gust = WindField.gust(start + t, 100, -250);
				assertTrue(Math.hypot(wind.x() - before.x(), wind.z() - before.z()) < 0.01);
				assertTrue(Math.abs(wind.strength() - before.strength()) < 0.001);
				assertTrue(Math.abs(gust - gustBefore) < 0.08);
				before = wind;
				gustBefore = gust;
			}
		}
	}

	@Test
	void gustsStayInRangeAndDifferFromPlaceToPlace() {
		double min = 2;
		double max = 0;
		for (int x = -500; x < 500; x += 7) {
			for (int z = -500; z < 500; z += 7) {
				double gust = WindField.gust(12345, x, z);
				min = Math.min(min, gust);
				max = Math.max(max, gust);
			}
		}
		assertTrue(min >= 0.5 && max <= 1.5);
		assertTrue(max - min > 0.6, "gusts should be noticeable, range was " + (max - min));
	}

	@Test
	void gustsTravelWithTheWind() {
		for (int t = 0; t < 100_000; t += 997) {
			Wind wind = WindField.at(t, 0, 0);
			double step = 10 * wind.strength() * 1.3;
			// The gust found here now should be found downwind ten ticks later.
			assertEquals(WindField.gust(t, 40, 40), WindField.gust(t + 10, 40 + wind.x() * step, 40 + wind.z() * step), 0.01);
		}
	}

	@Test
	void eddiesBendTheWindButDoNotPileUpAir() {
		for (int t = 0; t < 200; t++) {
			Wind wind = WindField.at(t * 1000, 0, 0);
			WindField.Gusts gusts = WindField.gusts(t * 1000);
			Wind here = gusts.local(wind, t * 3.7, t * 1.3);
			assertEquals(1, Math.hypot(here.x(), here.z()), 0.9);
			assertTrue(here.strength() >= 0 && here.strength() < 2);
			// On the whole it still blows the way the wind does.
			double along = 0;
			for (int i = 0; i < 400; i++) {
				Wind local = gusts.local(wind, i % 20 * 5, i / 20 * 5);
				along += local.x() * wind.x() + local.z() * wind.z();
			}
			assertTrue(along / 400 > 0.85, "along " + along / 400);
		}
	}

	@Test
	void worseWeatherMeansStrongerWind() {
		for (int t = 0; t < 100_000; t += 501) {
			double clear = WindField.at(t, 0, 0).strength();
			double rain = WindField.at(t, 1, 0).strength();
			double storm = WindField.at(t, 1, 1).strength();
			assertTrue(clear < rain && rain < storm);
		}
	}

	@Test
	void directionChangesOverAWorldDay() {
		Wind morning = WindField.at(0, 0, 0);
		double mostDifferent = 1;
		for (int t = 0; t < 36_000; t += 100) {
			Wind wind = WindField.at(t, 0, 0);
			mostDifferent = Math.min(mostDifferent, wind.x() * morning.x() + wind.z() * morning.z());
		}
		assertTrue(mostDifferent < -0.9, "the wind should turn right round, got " + mostDifferent);
	}

	@Test
	void stormsCarryCloudsFaster() {
		double calm = 0;
		double storm = 0;
		for (int time = 0; time < 36000; time += 50) {
			double calmStrength = WindField.at(time, 0, 0).strength();
			assertEquals(1.3 * calmStrength, WindField.cloudSpeed(calmStrength), 1e-9);
			calm += WindField.cloudSpeed(calmStrength);
			storm += WindField.cloudSpeed(WindField.at(time, 1, 1).strength());
			assertTrue(WindField.cloudSpeed(WindField.at(time, 1, 1).strength()) > WindField.cloudSpeed(WindField.at(time, 1, 0).strength()));
		}
		System.out.printf("Clouds at Y 192 move %.2f blocks a second in calm weather and %.2f in a storm%n", calm / 720 * 20 * 0.086, storm / 720 * 20 * 0.086);
		assertTrue(storm > 3 * calm);
	}
}
