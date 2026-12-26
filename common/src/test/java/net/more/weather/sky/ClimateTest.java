package net.more.weather.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import net.more.weather.sky.Climate.Draw;
import net.more.weather.sky.Climate.Level;
import net.more.weather.sky.Influence.Dial;

class ClimateTest {
	private static final int COUNT = 400000;

	private static String level(List<Level> levels, double amount) {
		return levels.stream().filter(level -> amount <= level.to() + 1e-6).findFirst().orElseThrow().name();
	}

	@Test
	void eachLevelIsAsRareAsItShouldBe() {
		Random random = new Random(1);
		Map<String, Integer> dry = new TreeMap<>();
		Map<String, Integer> wet = new TreeMap<>();
		Climate climate = Climate.USUAL;
		for (int i = 0; i < COUNT; i++) {
			Draw draw = climate.draw(false, false, random::nextDouble);
			dry.merge(level(climate.wind(), draw.wind()) + " wind, " + level(climate.clouds(), draw.clouds()) + " sky", 1, Integer::sum);
			Draw rainy = climate.draw(true, false, random::nextDouble);
			wet.merge(level(climate.wind(), rainy.wind()) + " wind, " + level(climate.rain(), rainy.rain()) + " rain", 1, Integer::sum);
			assertTrue(rainy.clouds() >= 0.66);
			Draw thunder = climate.draw(true, true, random::nextDouble);
			assertTrue(thunder.rain() >= 0.6 && thunder.wind() >= 0.45 && thunder.clouds() >= 0.95);
		}
		assertEquals(16, dry.size());
		assertEquals(16, wet.size());
		check(dry, climate.wind(), climate.clouds(), " sky");
		check(wet, climate.wind(), climate.rain(), " rain");
	}

	/** Every combination has to come up as often as its two parts together. */
	private static void check(Map<String, Integer> seen, List<Level> winds, List<Level> others, String name) {
		for (Level wind : winds) {
			for (Level other : others) {
				double wanted = wind.weight() * other.weight() / 10000;
				double share = (double) seen.get(wind.name() + " wind, " + other.name() + name) / COUNT;
				System.out.printf("%5.2f%% %s wind, %s%s%n", share * 100, wind.name(), other.name(), name);
				assertEquals(wanted, share, 0.003);
			}
		}
	}

	@Test
	void changesTakeAsLongAsTheyShould() {
		Random random = new Random(2);
		for (int i = 0; i < 1000; i++) {
			long ticks = Climate.USUAL.wait(random::nextDouble);
			assertTrue(ticks >= 12000 && ticks <= 24000);
		}
	}

	@Test
	void whatIsDrawnOnlyMovesALittle() {
		Influence drawn = new Influence(new Draw(0.2F, 0.75F, 0.5F), 0, 0, 0, 0, Dial.AUTO, Dial.AUTO, Dial.AUTO, Dial.AUTO);
		double least = 1;
		double most = 0;
		for (int time = 0; time < 500000; time += 100) {
			assertEquals(0.2, Forecast.rain(time, 0, drawn), 0.041);
			assertEquals(0.5, Forecast.clouds(time, 0, 0, drawn), 0.041);
			double wind = Forecast.wind(time, 0, 0, drawn);
			least = Math.min(least, wind);
			most = Math.max(most, wind);
		}
		assertTrue(least < 0.73 && most > 0.77 && least > 0.7 && most < 0.8);
	}

	@Test
	void levelsWithoutWeightNeverCome() {
		List<Level> onlyGales = Climate.USUAL.wind().stream().map(level -> level.withWeight(level.name().equals("gale") ? 1 : 0)).toList();
		Climate climate = new Climate(onlyGales, Climate.USUAL.clouds(), Climate.USUAL.rain(), 0, 0, 1, 2);
		Random random = new Random(3);
		for (int i = 0; i < 10000; i++) {
			assertTrue(climate.draw(false, false, random::nextDouble).wind() >= 0.8);
		}
	}
}
