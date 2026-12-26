package net.more.weather.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SeverityTest {
	@Test
	void worseWeatherIsAlwaysWorse() {
		for (int time = 0; time < 200000; time += 100) {
			double[] kinds = {Severity.at(time, 0, 1, 0), Severity.at(time, 0, 0, 0), Severity.at(time, 1, 0, 0), Severity.at(time, 1, 0, 1)};
			for (int i = 1; i < kinds.length; i++) {
				assertTrue(kinds[i] > kinds[i - 1] + 0.05);
				assertTrue(Severity.landing(kinds[i], 2) > Severity.landing(kinds[i - 1], 2));
				assertTrue(Severity.fogEnd(kinds[i], 64) < Severity.fogEnd(kinds[i - 1], 64));
			}
			assertEquals(1, Severity.falling(kinds[2]), 1e-9);
			// Slow enough that nobody sees it change.
			assertEquals(kinds[1], Severity.at(time + 20, 0, 0, 0), 0.01);
		}
	}

	@Test
	void rainIsSometimesLightAndSometimesHeavy() {
		double least = 1;
		double most = 0;
		for (int time = 0; time < 200000; time += 100) {
			double falling = Severity.falling(Severity.at(time, 0, 0, 0));
			least = Math.min(least, falling);
			most = Math.max(most, falling);
		}
		assertTrue(least < 0.65 && most > 0.95, least + " to " + most);
	}

	@Test
	void stormsEndAtTheDistanceThatIsSet() {
		assertEquals(0.15, Severity.falling(Severity.at(0, 0, 1, 0)), 1e-9);
		assertEquals(64, Severity.fogEnd(1, 64), 1e-9);
		assertEquals(2, Severity.landing(1, 2), 1e-9);
		assertTrue(Severity.fogEnd(Severity.at(0, 0, 1, 0), 64) > 500);
	}
}
