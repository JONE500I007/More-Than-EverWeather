package net.more.weather.client;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

import net.more.weather.MoreThanEverWeather;
import net.more.weather.cloud.CloudBand;
import net.more.weather.cloud.CloudBoxes;
import net.more.weather.cloud.CloudLook;

/** Draws clouds at many heights in place of the one layer of the game. */
public final class CloudLayers implements AutoCloseable {
	/** The clouds change shape in steps of this many ticks, which are too small to see. */
	private static final int STEP = 100;
	private static final int WEATHER_STEPS = 24;
	/** Cells that the camera may move before the clouds are built around it again. */
	private static final int REACH = 2;
	/** The game makes clouds nearly black in a storm. That is too dark now that they cover the whole sky. */
	private static final float STORM_LIGHT = 1.9F;
	/** The corners of a box, with the indices for four corners of each face. */
	private static final int INDICES = 36;
	private static final VertexFormat BOX = VertexFormat.builder(1)
			.addAttribute("BoxPosition", GpuFormat.RGB32_FLOAT)
			.addAttribute("BoxSize", GpuFormat.RGB32_FLOAT)
			.addAttribute("Color", GpuFormat.RGBA8_UNORM)
			.build();

	/** Boxes do not hide each other, so this does not write any depth. */
	private static final RenderPipeline COLOR = pipeline("cloud_layers", new ColorTargetState(BlendFunction.TRANSLUCENT), false).build();
	/** For the improved transparency of the game, which has to know how far away the clouds are. */
	private static final RenderPipeline DEPTH = pipeline("cloud_layers_depth", new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE), true)
			.withShaderDefine("DEPTH_ONLY").build();

	/** Only for comparing the speed with the clouds of the game. */
	static boolean enabled = true;

	private final Layer[] layers = CloudBand.ALL.stream().map(Layer::new).toArray(Layer[]::new);

	/** The game's own object for clouds, which keeps these. */
	public interface Holder {
		CloudLayers moreThanEverWeather$layers();
	}

	/** Shader packs bring their own clouds, or change those of the game. */
	public static boolean isUsed() {
		return enabled && Settings.NEW_CLOUDS.get() && !ShaderPacks.inUse();
	}

	private static RenderPipeline.Builder pipeline(String name, ColorTargetState color, boolean writeDepth) {
		Identifier shader = Identifier.fromNamespaceAndPath(MoreThanEverWeather.MOD_ID, "core/cloud_layers");
		return RenderPipeline.builder()
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withVertexShader(shader)
				.withFragmentShader(shader)
				.withVertexBinding(0, BOX)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withColorTargetState(color)
				.withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), writeDepth))
				.withLocation(Identifier.fromNamespaceAndPath(MoreThanEverWeather.MOD_ID, "pipeline/" + name));
	}

	public void prepare(int color, CloudStatus status, float height, int range, Vec3 camera, long gameTime, float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		Vec3 drift = ClientWind.travelled(gameTime, partialTick);
		int rain = (int) Math.round(ClientSky.cloudRain(level.getRainLevel(partialTick)) * WEATHER_STEPS);
		int thunder = (int) Math.round(ClientSky.cloudThunder(level.getThunderLevel(partialTick)) * WEATHER_STEPS);
		float light = Mth.lerp(level.getThunderLevel(partialTick), 1, STORM_LIGHT);
		CloudLook look = Settings.cloudLook();
		height += Settings.CLOUD_HEIGHT.get();
		for (Layer layer : this.layers) {
			if (!isShown(layer.type)) {
				layer.close();
				continue;
			}
			layer.prepare(look, color, light, status == CloudStatus.FAST, height, range * 16, camera, drift, gameTime, rain, thunder);
		}
		RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(INDICES);
		// The farthest first, so that nearer clouds are drawn over them.
		Arrays.sort(this.layers, Comparator.comparingDouble(layer -> -Math.abs(layer.offset.y)));
	}

	/** Low clouds are those up to Y 154, and high ones those from Y 235. */
	private static boolean isShown(CloudBand type) {
		return type.index < 2 ? Settings.LOW_CLOUDS.get() : type.index < 5 || Settings.HIGH_CLOUDS.get();
	}

	public void render(RenderPass renderPass) {
		renderPass.pushDebugGroup(() -> "Cloud layers");
		RenderSystem.bindDefaultUniforms(renderPass);
		this.render(renderPass, COLOR);
		if (Minecraft.getInstance().gameRenderer.useImprovedTransparency()) {
			this.render(renderPass, DEPTH);
		}
		renderPass.popDebugGroup();
	}

	private void render(RenderPass renderPass, RenderPipeline pipeline) {
		renderPass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, renderPass.activeSubpass()));
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		renderPass.setIndexBuffer(indices.getBuffer(), indices.type());
		for (Layer layer : this.layers) {
			layer.render(renderPass);
		}
	}

	/** The number of boxes of a layer, for tests. */
	int boxes(CloudBand type) {
		return Arrays.stream(this.layers).filter(layer -> layer.type == type).mapToInt(layer -> layer.boxes).sum();
	}

	@Override
	public void close() {
		for (Layer layer : this.layers) {
			layer.close();
		}
	}

	/** What the boxes were built for. */
	private record Shape(CloudLook look, int cellX, int cellZ, int radius, long step, int rain, int thunder, boolean below, boolean flat) {
		private boolean isCloseTo(Shape other) {
			return this.look.equals(other.look) && Math.abs(this.cellX - other.cellX) <= REACH && Math.abs(this.cellZ - other.cellZ) <= REACH && this.radius == other.radius && this.step == other.step
					&& this.rain == other.rain && this.thunder == other.thunder && this.below == other.below && this.flat == other.flat;
		}
	}

	private static final class Layer {
		private final CloudBand type;
		private final Vector3f offset = new Vector3f();
		private final Vector4f color = new Vector4f();

		private @Nullable Shape shape;
		private @Nullable GpuBuffer vertices;
		private int boxes;

		private @Nullable Shape nextShape;
		private @Nullable CompletableFuture<Boxes> next;

		private Layer(CloudBand type) {
			this.type = type;
		}

		private void prepare(CloudLook look, int color, float light, boolean flat, float height, int range, Vec3 camera, Vec3 drift, long gameTime, int rain, int thunder) {
			ARGB.vector4fFromARGB32(color).get(this.color);
			this.color.mul(light, light, light, 1);
			// The position in the pattern of the clouds, which moves with the wind.
			double x = camera.x - drift.x * this.type.drift;
			double z = camera.z - drift.z * this.type.drift;
			double bottom = (double) height + this.type.bottom - camera.y;
			boolean below = bottom + (this.type.top - this.type.bottom + this.type.thickest() * look.thickness()) / 2 > 0;
			// Not all layers in the same frame.
			long step = (gameTime + this.type.index * (STEP / CloudBand.ALL.size())) / STEP;
			Shape wanted = new Shape(look, Mth.floor(x / this.type.spacing), Mth.floor(z / this.type.spacing), Mth.ceil((float) range / this.type.spacing), step, rain, thunder, below, flat);

			if (this.next != null && this.next.isDone()) {
				this.finish();
			}
			if (this.next == null && (this.shape == null || !this.shape.isCloseTo(wanted))) {
				this.nextShape = wanted;
				this.next = CompletableFuture.supplyAsync(() -> Boxes.build(this.type, wanted), Util.backgroundExecutor());
			}
			if (this.shape != null) {
				this.offset.set((float) ((double) this.shape.cellX * this.type.spacing - x), (float) bottom, (float) ((double) this.shape.cellZ * this.type.spacing - z));
			}
		}

		/** Takes over the boxes that were built in the background. */
		private void finish() {
			try (Boxes boxes = this.next.join()) {
				if (this.vertices != null) {
					this.vertices.close();
					this.vertices = null;
				}
				this.boxes = boxes.count();
				if (this.boxes > 0) {
					this.vertices = RenderSystem.getDevice().createBuffer(() -> "More Than EverWeather clouds " + this.type, GpuBuffer.USAGE_VERTEX, boxes.data());
				}
			}
			this.shape = this.nextShape;
			this.next = null;
		}

		private void render(RenderPass renderPass) {
			if (this.vertices == null) {
				return;
			}
			renderPass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(),
					this.color, this.offset, new Matrix4f()));
			renderPass.setVertexBuffer(0, this.vertices.slice());
			renderPass.drawIndexed(INDICES, this.boxes, 0, 0, 0);
		}

		private void close() {
			if (this.next != null) {
				this.next.thenAccept(Boxes::close);
				this.next = null;
			}
			if (this.vertices != null) {
				this.vertices.close();
				this.vertices = null;
			}
			this.boxes = 0;
			this.shape = null;
		}
	}

	/** Boxes in memory that has to be freed. */
	private static final class Boxes implements CloudBoxes.Output, AutoCloseable {
		private static final int SIZE = BOX.getVertexSize();

		private ByteBuffer buffer = MemoryUtil.memAlloc(1 << 16);

		private static Boxes build(CloudBand type, Shape shape) {
			Boxes boxes = new Boxes();
			try {
				CloudBoxes.build(type, shape.look, shape.cellX, shape.cellZ, shape.radius, (double) shape.step * STEP, (double) shape.rain / WEATHER_STEPS,
						(double) shape.thunder / WEATHER_STEPS, shape.below, shape.flat, boxes);
			} catch (Throwable e) {
				boxes.close();
				throw e;
			}
			return boxes;
		}

		@Override
		public void box(double x, double y, double z, double width, double height, double depth, double brightness, double alpha) {
			if (this.buffer.remaining() < SIZE) {
				this.buffer = MemoryUtil.memRealloc(this.buffer, this.buffer.capacity() * 2);
			}
			byte light = (byte) Math.round(brightness * 255);
			this.buffer.putFloat((float) (x - width / 2)).putFloat((float) y).putFloat((float) (z - depth / 2));
			this.buffer.putFloat((float) width).putFloat((float) height).putFloat((float) depth);
			this.buffer.put(light).put(light).put(light).put((byte) Math.round(alpha * 255));
		}

		private int count() {
			return this.buffer.position() / SIZE;
		}

		private ByteBuffer data() {
			return this.buffer.flip();
		}

		@Override
		public void close() {
			MemoryUtil.memFree(this.buffer);
		}
	}
}
