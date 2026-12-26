package net.more.weather.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.more.weather.sky.Climate.Draw;
import net.more.weather.sky.Influence.Dial;
import net.more.weather.wind.WindField.Wind;

class SkyWindTest {
	private static final Influence STORM = new Influence(Draw.NONE, 0, 1, 0, 0, Dial.AUTO, Dial.AUTO, Dial.AUTO, Dial.AUTO);
	private static final Influence DRIZZLE = new Influence(Draw.NONE, 1, 0, 0, 0, Dial.AUTO, Dial.AUTO, Dial.AUTO, Dial.AUTO);

	@Test
	void onlyStormsAreExtreme() {
		for (int time = 0; time < 36000; time += 100) {
			assertEquals(0, SkyWind.extreme(SkyWind.at(time, 1, 1, Influence.NONE).strength()), 1e-9);
			assertTrue(SkyWind.extreme(SkyWind.at(time, 1, 1, STORM).strength()) > 0.99);
			assertTrue(SkyWind.at(time, 1, 0, DRIZZLE).strength() < SkyWind.at(time, 1, 0, Influence.NONE).strength());
		}
	}

	@Test
	void commandsSetTheWind() {
		for (int degrees = 0; degrees < 360; degrees += 45) {
			Wind wind = SkyWind.at(1234, 1, 1, new Influence(Draw.NONE, 0, 1, 0, 0, Dial.AUTO, Dial.of(0.25F), Dial.AUTO, Dial.of(degrees)));
			assertEquals(0.25, wind.strength(), 1e-9);
			assertEquals(Math.cos(Math.toRadians(degrees)), wind.x(), 1e-6);
			assertEquals(Math.sin(Math.toRadians(degrees)), wind.z(), 1e-6);
		}
	}

	@Test
	void theWindTurnsTheShortWay() {
		Wind before = SkyWind.at(0, 0, 0, Influence.NONE);
		double angle = Math.toDegrees(Math.atan2(before.z(), before.x()));
		Wind half = SkyWind.at(0, 0, 0, new Influence(Draw.NONE, 0, 0, 0, 0, Dial.AUTO, Dial.AUTO, Dial.AUTO, new Dial(0.5, Math.floorMod(Math.round(angle + 90), 360))));
		assertEquals(Math.cos(Math.toRadians(45)), half.x() * before.x() + half.z() * before.z(), 0.02);
		assertEquals(1, Math.hypot(half.x(), half.z()), 1e-9);
	}

	@Test
	void kindsEndWithTheirWeather() {
		assertTrue(SkyKind.STORM.fits(true, true));
		assertTrue(!SkyKind.STORM.fits(true, false));
		assertTrue(!SkyKind.DRIZZLE.fits(false, false));
		assertTrue(!SkyKind.OVERCAST.fits(true, false));
		assertTrue(SkyKind.NORMAL.fits(true, true));
		assertEquals(SkyKind.NORMAL, SkyKind.byNumber(99));
		assertEquals(SkyKind.STORM, SkyKind.byId("storm"));
	}
}
