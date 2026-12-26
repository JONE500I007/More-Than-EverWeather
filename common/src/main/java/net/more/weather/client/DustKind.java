package net.more.weather.client;

/** The sizes dust comes in. The harder the wind blows, the bigger the dust it can carry. */
enum DustKind {
	GRAIN(true, false),
	PUFF(true, false),
	/** A cloud that swells and breaks up. */
	BILLOW(false, false),
	/** A little whirlwind that turns until it fades. Nothing makes these for now. */
	WHIRL(false, true);

	/** Whether it comes down and lies on the ground in the end. The others fade in the air. */
	final boolean settles;
	/** Whether its frames go round, instead of being played once. */
	final boolean loops;

	DustKind(boolean settles, boolean loops) {
		this.settles = settles;
		this.loops = loops;
	}
}
