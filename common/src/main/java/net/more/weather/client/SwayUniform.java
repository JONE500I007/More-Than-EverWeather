package net.more.weather.client;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Gusts;
import net.more.weather.wind.WindField.Wind;

/** Sends the wind to sway.glsl once per frame. */
public final class SwayUniform {
	public static final String NAME = "MoreThanEverWeatherSway";

	private static final int SIZE = new Std140SizeCalculator().putVec4().putIVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec2().putVec2().get();
	/**
	 * Two slow waves that roll through fields and two quick ones that make single plants tremble: radians per block, and per second.
	 * The speeds never change, only how far things move. Otherwise the waves would jump whenever the wind changes.
	 */
	private static final double[] WAVE_X = {0.35, -0.25, 1.9, -1.3};
	private static final double[] WAVE_Z = {0.2, 0.45, 1.1, 2.3};
	private static final double[] WAVE_SPEED = {1.7, 2.4, 5.3, 6.9};

	private static @Nullable GpuBuffer buffer;

	private SwayUniform() {
	}

	public static @Nullable GpuBuffer buffer() {
		return buffer;
	}

	/** The same uniforms and this one. */
	public static BindGroupLayout addTo(BindGroupLayout layout) {
		List<BindGroupLayout.UniformDescription> uniforms = new ArrayList<>(layout.uniforms());
		uniforms.addAll(BindGroupLayout.builder().withUniform(NAME, UniformType.UNIFORM_BUFFER).build().uniforms());
		return new BindGroupLayout(uniforms);
	}

	public static void update(long gameTime, float partialTick, Vec3 camera) {
		if (buffer == null) {
			buffer = RenderSystem.getDevice().createBuffer(() -> "More Than EverWeather sway", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		}

		ClientLevel level = Minecraft.getInstance().level;
		Wind wind = level == null ? new Wind(1, 0, 0) : ClientWind.at(level, partialTick);
		double time = (double) gameTime + partialTick;
		int cameraX = Mth.floor(camera.x);
		int cameraZ = Mth.floor(camera.z);

		// Everything that needs the position in the world is worked out here, because floats are too coarse for it far from the spawn.
		Gusts gusts = ClientWind.gusts(gameTime, partialTick);
		double u = (cameraX - gusts.travelledX()) / WindField.GUST_SIZE;
		double v = (cameraZ - gusts.travelledZ()) / WindField.GUST_SIZE;
		double smallU = u * WindField.SMALL_GUSTS + WindField.SMALL_GUSTS_X;
		double smallV = v * WindField.SMALL_GUSTS + WindField.SMALL_GUSTS_Z;
		float[] phase = new float[4];
		for (int i = 0; i < 4; i++) {
			phase[i] = (float) ((WAVE_X[i] * cameraX + WAVE_Z[i] * cameraZ - WAVE_SPEED[i] * time / 20) % (2 * Math.PI));
		}

		try (MemoryStack stack = MemoryStack.stackPush()) {
			ByteBuffer data = Std140Builder.onStack(stack, SIZE)
					.putVec4((float) wind.x(), (float) wind.z(), (float) wind.strength(), 0)
					.putIVec4(Mth.floor(u), Mth.floor(v), Mth.floor(smallU), Mth.floor(smallV))
					.putVec4((float) Mth.frac(u), (float) Mth.frac(v), (float) Mth.frac(smallU), (float) Mth.frac(smallV))
					.putVec4((float) WAVE_X[0], (float) WAVE_X[1], (float) WAVE_X[2], (float) WAVE_X[3])
					.putVec4((float) WAVE_Z[0], (float) WAVE_Z[1], (float) WAVE_Z[2], (float) WAVE_Z[3])
					.putVec4(phase[0], phase[1], phase[2], phase[3])
					.putVec4((float) Mth.frac(camera.x), (float) camera.y, (float) Mth.frac(camera.z), Mth.floor(camera.y))
					.putVec2((float) (1 / WindField.GUST_SIZE), (float) (WindField.SMALL_GUSTS / WindField.GUST_SIZE))
					.putVec2((float) Settings.factor(Settings.PLANT_SWAY), (float) Settings.factor(Settings.LEAF_SWAY))
					.get();
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
		}
	}
}
