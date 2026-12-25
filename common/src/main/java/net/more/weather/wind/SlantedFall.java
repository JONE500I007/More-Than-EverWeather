package net.more.weather.wind;

/** Where rain or snow that falls at a slant ends. */
public final class SlantedFall {
	private SlantedFall() {
	}

	/**
	 * Follows a slanted column down, and returns the height of the first ground in its way. Without this it would end at the
	 * ground under its middle, inside a neighbouring block or through a wall.
	 *
	 * @param x where the column is at the height {@code pivotY}
	 * @param slopeX how far it moves for each block of fall
	 * @return a height above {@code top} if the column starts inside the ground, or {@code bottom} if there is no ground
	 */
	public static int surface(double x, double z, double slopeX, double slopeZ, double pivotY, int top, int bottom, Ground ground) {
		for (int y = top; y > bottom; y--) {
			double fallen = pivotY - y;
			int surface = ground.heightAt((int) Math.floor(x + slopeX * fallen), (int) Math.floor(z + slopeZ * fallen));
			if (surface >= y) {
				// Hit from the side, the ground is higher than where the column has got to.
				return y == top ? surface : Math.min(surface, y + 1);
			}
		}
		return bottom;
	}

	/** The height of the first free block above the ground. */
	@FunctionalInterface
	public interface Ground {
		int heightAt(int x, int z);
	}
}
