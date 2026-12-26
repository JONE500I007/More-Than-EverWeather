package net.more.weather.cloud;

/**
 * Builds the faces of one layer around a cell. Positions are in blocks from the corner of that cell, at the height of the layer.
 */
public final class CloudMesh {
	/** Where the camera is, which decides about the faces that can be seen. */
	public enum View {
		BELOW, INSIDE, ABOVE
	}

	public interface Output {
		/** @param alpha from 0 to 1 */
		void vertex(float x, float y, float z, float brightness, float alpha);
	}

	/** Down, up, north, south, west and east: the corners in the order in which the game draws them. */
	private static final int[][] CORNERS = {
			{1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0, 0},
			{0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0},
			{0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0},
			{1, 0, 1, 1, 1, 1, 0, 1, 1, 0, 0, 1},
			{0, 0, 1, 0, 1, 1, 0, 1, 0, 0, 0, 0},
			{1, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1}
	};
	private static final float[] BRIGHTNESS = {0.94F, 1, 0.92F, 0.92F, 0.96F, 0.96F};
	/** How much darker the bottom of the densest clouds is. */
	private static final float SHADOW = 0.18F;

	private final CloudLayer layer;
	private final int radius;
	private final int width;
	private final float[] density;
	private final Output output;

	private CloudMesh(CloudLayer layer, int centerX, int centerZ, int radius, double time, double rain, double thunder, Output output) {
		this.layer = layer;
		this.radius = radius;
		this.output = output;
		// One more on each side for the neighbours.
		this.width = 2 * radius + 3;
		this.density = new float[this.width * this.width];
		for (int z = -radius - 1; z <= radius + 1; z++) {
			for (int x = -radius - 1; x <= radius + 1; x++) {
				this.density[this.index(x, z)] = (float) CloudField.density(layer, centerX + x, centerZ + z, time, rain, thunder);
			}
		}
	}

	/** @param flat whether to draw clouds without any thickness */
	public static void build(CloudLayer layer, int centerX, int centerZ, int radius, double time, double rain, double thunder, View view, boolean flat, Output output) {
		CloudMesh mesh = new CloudMesh(layer, centerX, centerZ, radius, time, rain, thunder, output);
		// From near to far. Clouds hide what is drawn after them, so there are no edges where one cloud is seen through another.
		for (int ring = 0; ring <= 2 * radius; ring++) {
			for (int x = -Math.min(ring, radius); x <= Math.min(ring, radius); x++) {
				int z = ring - Math.abs(x);
				if (z <= radius && x * x + z * z <= radius * radius) {
					mesh.cell(x, z, view, flat);
					if (z != 0) {
						mesh.cell(x, -z, view, flat);
					}
				}
			}
		}
	}

	private int index(int x, int z) {
		return x + this.radius + 1 + (z + this.radius + 1) * this.width;
	}

	private int top(int x, int z) {
		float density = this.density[this.index(x, z)];
		return density <= 0 ? 0 : this.layer.thickness(density);
	}

	private void cell(int x, int z, View view, boolean flat) {
		float density = this.density[this.index(x, z)];
		if (density <= 0) {
			return;
		}
		int top = this.top(x, z);
		if (flat) {
			this.face(0, x, z, 0, 0, 1 - SHADOW * density, false);
			return;
		}

		if (view != View.BELOW) {
			this.face(1, x, z, top, top, BRIGHTNESS[1], false);
		}
		if (view != View.ABOVE) {
			this.face(0, x, z, 0, 0, BRIGHTNESS[0] - SHADOW * density, false);
		}
		// Only the sides that face the middle, where the camera is.
		if (z > -2) {
			this.side(2, x, z, this.top(x, z - 1), top);
		}
		if (z < 2) {
			this.side(3, x, z, this.top(x, z + 1), top);
		}
		if (x > -2) {
			this.side(4, x, z, this.top(x - 1, z), top);
		}
		if (x < 2) {
			this.side(5, x, z, this.top(x + 1, z), top);
		}
		if (view == View.INSIDE && Math.abs(x) <= 1 && Math.abs(z) <= 1) {
			for (int direction = 0; direction < 6; direction++) {
				this.face(direction, x, z, direction == 1 ? top : 0, direction == 0 ? 0 : top, BRIGHTNESS[direction], true);
			}
		}
	}

	/** The part of a side that is above the cloud next to it. */
	private void side(int direction, int x, int z, int neighbour, int top) {
		if (neighbour < top) {
			this.face(direction, x, z, neighbour, top, BRIGHTNESS[direction], false);
		}
	}

	private void face(int direction, int x, int z, int bottom, int top, float brightness, boolean inside) {
		int[] corners = CORNERS[direction];
		for (int i = 0; i < 4; i++) {
			int corner = 3 * (inside ? 3 - i : i);
			int cornerX = x + corners[corner];
			int cornerZ = z + corners[corner + 2];
			this.output.vertex(cornerX * this.layer.cell, corners[corner + 1] == 0 ? bottom : top, cornerZ * this.layer.cell, brightness, this.alpha(cornerX, cornerZ));
		}
	}

	/** Every corner takes the mean of the four cells around it, so clouds fade out towards their edges without any steps. */
	private float alpha(int x, int z) {
		float mean = (this.density[this.index(x - 1, z - 1)] + this.density[this.index(x, z - 1)] + this.density[this.index(x - 1, z)] + this.density[this.index(x, z)]) / 4;
		return (float) this.layer.solidity * Math.min(1, 0.06F + 1.25F * mean);
	}
}
