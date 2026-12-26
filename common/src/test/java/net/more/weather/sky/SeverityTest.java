package net.more.weather.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SeverityTest {
	@Test
	void moreRainIsAlwaysWorse() {
		for (int i = 1; i <= 100; i++) {
			assertTrue(Severity.landing(i / 100.0, 2) > Severity.landing((i - 1) / 100.0, 2));
			assertTrue(Severity.fogEnd(i / 100.0, 64) < Severity.fogEnd((i - 1) / 100.0, 64));
			assertTrue(Severity.falling(i / 100.0) >= Severity.falling((i - 1) / 100.0) && Severity.falling(i / 100.0) <= 1);
		}
	}

	@Test
	void theWorstIsWhatIsSet() {
		assertEquals(0, Severity.falling(0), 1e-9);
		assertEquals(1, Severity.falling(0.65), 1e-9);
		assertEquals(64, Severity.fogEnd(1, 64), 1e-9);
		assertEquals(2, Severity.landing(1, 2), 1e-9);
		assertTrue(Severity.fogEnd(0.1, 64) > 500);
	}
}
