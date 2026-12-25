package net.more.weather.wind;

import java.util.Random;

/** A small made-up world for trying out particles without the game. The ground outside it is flat, at height 0. */
final class RandomWorld implements DustFlow.Solid, SlantedFall.Ground {
	enum Kind {
		SCATTERED, HILLS, STAIRS, CLIFFS, CITY, TUNNELS, FOREST, SMALL_SHAPES, ISLANDS, CHAOS
	}

	static final int SIZE = 40;
	static final int HEIGHT = 16;

	private static final int AIR = 0;
	private static final int FULL = 1;
	private static final int SLAB = 2;
	private static final int TOP_SLAB = 3;
	private static final int PANE_X = 4;
	private static final int PANE_Z = 5;
	private static final int POST = 6;

	private final byte[][][] blocks = new byte[SIZE][HEIGHT][SIZE];

	RandomWorld(Kind kind, Random random) {
		switch (kind) {
			case SCATTERED -> this.scatter(random, 0.06, 1 + random.nextInt(3), FULL);
			case HILLS -> this.hills(random, 2 + random.nextInt(7), 5 + random.nextInt(8));
			case STAIRS -> {
				int width = 1 + random.nextInt(3);
				boolean alongX = random.nextBoolean();
				boolean down = random.nextBoolean();
				for (int x = 0; x < SIZE; x++) {
					for (int z = 0; z < SIZE; z++) {
						int along = alongX ? x : z;
						this.column(x, z, Math.min(HEIGHT - 4, (down ? SIZE - 1 - along : along) / width));
					}
				}
			}
			case CLIFFS -> {
				for (int i = 0; i < 6; i++) {
					this.box(random, 6 + random.nextInt(14), 1 + random.nextInt(9), 6 + random.nextInt(14));
				}
			}
			case CITY -> {
				for (int i = 0; i < 14; i++) {
					this.box(random, 3 + random.nextInt(6), 3 + random.nextInt(9), 3 + random.nextInt(6));
				}
			}
			case TUNNELS -> {
				this.hills(random, 3, 12);
				for (int x = 0; x < SIZE; x++) {
					for (int z = 0; z < SIZE; z++) {
						for (int y = 0; y < 8; y++) {
							boolean open = x % 8 < 2 && y < 2 || z % 8 < 2 && y < 3 || x % 16 == 5 && z % 16 == 5;
							this.blocks[x][y][z] = (byte) (open ? AIR : FULL);
						}
					}
				}
			}
			case FOREST -> {
				for (int i = 0; i < 30; i++) {
					int x = 2 + random.nextInt(SIZE - 4);
					int z = 2 + random.nextInt(SIZE - 4);
					int height = 3 + random.nextInt(4);
					this.column(x, z, height);
					for (int dx = -2; dx <= 2; dx++) {
						for (int dz = -2; dz <= 2; dz++) {
							for (int dy = 0; dy < 3; dy++) {
								if (Math.abs(dx) + Math.abs(dz) + dy < 5) {
									this.blocks[x + dx][height + dy][z + dz] = FULL;
								}
							}
						}
					}
				}
			}
			case SMALL_SHAPES -> {
				for (int shape = SLAB; shape <= POST; shape++) {
					this.scatter(random, 0.07, 1 + random.nextInt(3), shape);
				}
			}
			case ISLANDS -> {
				for (int i = 0; i < 12; i++) {
					int x0 = random.nextInt(SIZE - 6);
					int y0 = 2 + random.nextInt(9);
					int z0 = random.nextInt(SIZE - 6);
					for (int x = x0; x < x0 + 6; x++) {
						for (int z = z0; z < z0 + 6; z++) {
							this.blocks[x][y0][z] = FULL;
						}
					}
				}
			}
			case CHAOS -> this.scatter(random, 0.3, 6, FULL);
		}
	}

	private void scatter(Random random, double chance, int height, int shape) {
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				for (int y = 0; y < height; y++) {
					if (random.nextDouble() < chance) {
						this.blocks[x][y][z] = (byte) shape;
					}
				}
			}
		}
	}

	private void hills(Random random, double height, double size) {
		double shiftX = random.nextDouble() * 100;
		double shiftZ = random.nextDouble() * 100;
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				double wave = Math.sin((x + shiftX) / size * 2) + Math.sin((z + shiftZ) / size * 1.7) + Math.sin((x + z + shiftX) / size * 1.3);
				this.column(x, z, (int) Math.max(0, Math.min(HEIGHT - 3, (wave + 2) / 4 * height)));
			}
		}
	}

	private void column(int x, int z, int height) {
		for (int y = 0; y < height; y++) {
			this.blocks[x][y][z] = FULL;
		}
	}

	private void box(Random random, int width, int height, int depth) {
		int x0 = random.nextInt(SIZE - width);
		int z0 = random.nextInt(SIZE - depth);
		for (int x = x0; x < x0 + width; x++) {
			for (int z = z0; z < z0 + depth; z++) {
				this.column(x, z, height);
			}
		}
	}

	@Override
	public boolean at(double x, double y, double z) {
		int blockX = (int) Math.floor(x);
		int blockY = (int) Math.floor(y);
		int blockZ = (int) Math.floor(z);
		if (blockY < 0) {
			return true;
		}
		if (blockX < 0 || blockX >= SIZE || blockY >= HEIGHT || blockZ < 0 || blockZ >= SIZE) {
			return false;
		}
		double inX = x - blockX;
		double inY = y - blockY;
		double inZ = z - blockZ;
		return switch (this.blocks[blockX][blockY][blockZ]) {
			case FULL -> true;
			case SLAB -> inY < 0.5;
			case TOP_SLAB -> inY >= 0.5;
			case PANE_X -> inX >= 0.4375 && inX < 0.5625;
			case PANE_Z -> inZ >= 0.4375 && inZ < 0.5625;
			case POST -> inX >= 0.375 && inX < 0.625 && inZ >= 0.375 && inZ < 0.625;
			default -> false;
		};
	}

	@Override
	public int heightAt(int x, int z) {
		if (x >= 0 && x < SIZE && z >= 0 && z < SIZE) {
			for (int y = HEIGHT - 1; y >= 0; y--) {
				if (this.blocks[x][y][z] != AIR) {
					return y + 1;
				}
			}
		}
		return 0;
	}
}
