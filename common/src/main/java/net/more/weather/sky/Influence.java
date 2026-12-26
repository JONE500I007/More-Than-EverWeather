package net.more.weather.sky;

import net.more.weather.sky.Climate.Draw;

/** What the server has drawn for the weather at the moment, and what special weather and commands change about it. The kinds go from 0 to 1. */
public record Influence(Draw draw, double drizzle, double storm, double cloudy, double overcast, Dial rain, Dial wind, Dial clouds, Dial direction) {
	public static final Influence NONE = new Influence(Draw.NONE, 0, 0, 0, 0, Dial.AUTO, Dial.AUTO, Dial.AUTO, Dial.AUTO);

	/** Something that a command can set. @param set from 0 to 1, how much the value counts */
	public record Dial(double set, double value) {
		public static final Dial AUTO = new Dial(0, 0);

		/** @param told the value, or a negative number if nobody has set it */
		public static Dial of(float told) {
			return told >= 0 ? new Dial(1, told) : AUTO;
		}

		double over(double usual) {
			return usual + this.set * (this.value - usual);
		}
	}
}
