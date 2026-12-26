package net.more.weather.cloud;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class CloudTest {
	private static final int SIZE = 400;

	private static double cover(CloudLayer layer, double time, double rain, double thunder) {
		int covered = 0;
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				covered += CloudField.density(layer, x - 150, z - 250, time, rain, thunder) > 0 ? 1 : 0;
			}
		}
		return (double) covered / (SIZE * SIZE);
	}

	@ParameterizedTest
	@EnumSource
	void rainBringsClouds(CloudLayer layer) {
		double clear = 0;
		double rain = 0;
		double storm = 0;
		for (int day = 0; day < 6; day++) {
			clear += cover(layer, day * 24000, 0, 0) / 6;
			rain += cover(layer, day * 24000, 1, 0) / 6;
			storm += cover(layer, day * 24000, 1, 1) / 6;
		}
		System.out.printf("%s covers %.2f of a clear sky, %.2f in rain and %.2f in a storm%n", layer, clear, rain, storm);
		assertTrue(clear > 0.1 && clear < 0.55, "clear sky: " + clear);
		assertTrue(rain > clear && storm > rain);
	}

	@Test
	void stormsCloseTheLowestLayer() {
		assertTrue(cover(CloudLayer.LOW, 5000, 1, 1) > 0.95);
	}

	@ParameterizedTest
	@EnumSource
	void cloudsHaveManyDensities(CloudLayer layer) {
		int[] tenths = new int[11];
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				double density = CloudField.density(layer, x, z, 777, 0, 0);
				assertTrue(density >= 0 && density <= 1);
				tenths[(int) (density * 10)]++;
			}
		}
		for (int i = 0; i < 10; i++) {
			assertTrue(tenths[i] > 0, "no cloud has a density of about 0." + i);
		}
	}

	@ParameterizedTest
	@EnumSource
	void cloudsChangeSlowly(CloudLayer layer) {
		double most = 0;
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				most = Math.max(most, Math.abs(CloudField.density(layer, x, z, 9000, 0, 0) - CloudField.density(layer, x, z, 9100, 0, 0)));
			}
		}
		assertTrue(most < 0.25, "a cloud changed by " + most + " in one step");
	}

	@ParameterizedTest
	@EnumSource
	void boxesStayInBounds(CloudLayer layer) {
		for (boolean below : new boolean[] {false, true}) {
			int[] count = new int[1];
			CloudBoxes.build(layer, -7, 100000, 40, 300, 1, 1, below, false, (x, y, z, width, height, depth, brightness, alpha) -> {
				count[0]++;
				assertTrue(Math.abs(x) <= 42 * layer.spacing && Math.abs(z) <= 42 * layer.spacing);
				assertTrue(y >= 0 && height > 0 && y + height <= layer.thickest() * 1.2, "a box reaches up to " + (y + height));
				assertTrue(width > layer.spacing / 2.0 && depth > layer.spacing / 2.0);
				assertTrue(brightness > 0.7 && brightness <= 1 && alpha > 0 && alpha <= 1);
			});
			assertTrue(count[0] > 0);
		}
	}

	/** How much of the light from above is stopped by all layers together, on average. */
	private static double hidden(double rain, double thunder) {
		double sum = 0;
		int samples = 0;
		for (int day = 0; day < 6; day++) {
			double[] light = new double[900];
			java.util.Arrays.fill(light, 1);
			for (CloudLayer layer : CloudLayer.values()) {
				CloudBoxes.build(layer, day * 100, 0, 400 / layer.spacing + 2, day * 24000, rain, thunder, true, false, (x, y, z, width, height, depth, brightness, alpha) -> {
					for (int i = 0; i < light.length; i++) {
						double sampleX = (i % 30 - 14.5) * 20;
						double sampleZ = (i / 30 - 14.5) * 20;
						if (Math.abs(sampleX - x) < width / 2 && Math.abs(sampleZ - z) < depth / 2) {
							light[i] *= 1 - alpha;
						}
					}
				});
			}
			for (double left : light) {
				sum += 1 - left;
				samples++;
			}
		}
		return sum / samples;
	}

	@Test
	void stormsHideTheSky() {
		double clear = hidden(0, 0);
		double rain = hidden(1, 0);
		double storm = hidden(1, 1);
		System.out.printf("Clouds hide %.2f of the sky when it is clear, %.2f in rain and %.2f in a storm%n", clear, rain, storm);
		assertTrue(clear < 0.45 && rain > clear + 0.15 && storm > 0.9);
	}

	/** Prints how long it takes with the farthest clouds of the options. */
	@Test
	void speed() {
		for (int round = 0; round < 4; round++) {
			for (CloudLayer layer : CloudLayer.values()) {
				int[] count = new int[1];
				long start = System.nanoTime();
				CloudBoxes.build(layer, 0, 0, 2048 / layer.spacing + 1, 300, 1, 1, true, false, (x, y, z, width, height, depth, brightness, alpha) -> count[0]++);
				if (round == 3) {
					System.out.printf("%s in a storm: %d boxes in %.1f ms%n", layer, count[0], (System.nanoTime() - start) / 1e6);
				}
			}
		}
	}
}
