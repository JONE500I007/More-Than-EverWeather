package net.more.weather.sky;

/** Kinds of weather on top of the three of the game. Each belongs to one of those, and ends together with it. */
public enum SkyKind {
	/** Whatever the game does by itself. */
	NORMAL("normal", false, false),
	/** Only a few drops or snowflakes. */
	DRIZZLE("drizzle", true, false),
	/** Rain or snow driven almost sideways: a rainstorm, and a blizzard where it snows. */
	STORM("storm", true, true),
	/** Many clouds, but dry. */
	CLOUDY("cloudy", false, false),
	/** The sky is closed and it gets darker, but it stays dry. */
	OVERCAST("overcast", false, false);

	private static final SkyKind[] VALUES = values();

	private final String id;
	private final boolean raining;
	private final boolean thundering;

	SkyKind(String id, boolean raining, boolean thundering) {
		this.id = id;
		this.raining = raining;
		this.thundering = thundering;
	}

	public String id() {
		return this.id;
	}

	public boolean isRaining() {
		return this.raining;
	}

	public boolean isThundering() {
		return this.thundering;
	}

	/** Whether it can go on with this weather of the game. */
	public boolean fits(boolean raining, boolean thundering) {
		return this == NORMAL || this.raining == raining && this.thundering == thundering;
	}

	/** Never fails, so that a newer version on the server does not matter. */
	public static SkyKind byNumber(int number) {
		return number >= 0 && number < VALUES.length ? VALUES[number] : NORMAL;
	}

	public static SkyKind byId(String id) {
		for (SkyKind kind : VALUES) {
			if (kind.id.equals(id)) {
				return kind;
			}
		}
		return NORMAL;
	}
}
