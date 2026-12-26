package net.more.weather.client;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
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
import net.more.weather.cloud.CloudLayer;
import net.more.weather.cloud.CloudMesh;
import net.more.weather.cloud.CloudMesh.View;
import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Gusts;

/** Draws several layers of clouds in place of the one of the game. */
public final class CloudLayers implements AutoCloseable {
	/** The clouds change shape in steps of this many ticks, which are too small to see. */
	private static final int STEP = 100;
	private static final int WEATHER_STEPS = 24;
	/** Cells that the camera may move before the clouds are built around it again. */
	private static final int REACH = 2;
	/** The game makes clouds nearly black in a storm. That is too dark now that they cover the whole sky. */
	private static final float STORM_LIGHT = 1.9F;
	private static final int VERTEX_SIZE = DefaultVertexFormat.POSITION_COLOR.getVertexSize();

	private static final RenderPipeline FANCY = pipeline("cloud_layers", true);
	private static final RenderPipeline FAST = pipeline("cloud_layers_flat", false);

	/** Only for comparing the speed with the clouds of the game. */
	static boolean enabled = true;

	private final Layer[] layers = Arrays.stream(CloudLayer.values()).map(Layer::new).toArray(Layer[]::new);

	/** The game's own object for clouds, which keeps these. */
	public interface Holder {
		CloudLayers moreThanEverWeather$layers();
	}

	/** Shader packs bring their own clouds, or change those of the game. */
	public static boolean isUsed() {
		return enabled && !ShaderPacks.inUse();
	}

	private static RenderPipeline pipeline(String name, boolean cull) {
		Identifier shader = Identifier.fromNamespaceAndPath(MoreThanEverWeather.MOD_ID, "core/cloud_layers");
		return RenderPipeline.builder()
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withVertexShader(shader)
				.withFragmentShader(shader)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.withDepthStencilState(DepthStencilState.DEFAULT)
				.withCull(cull)
				.withLocation(Identifier.fromNamespaceAndPath(MoreThanEverWeather.MOD_ID, "pipeline/" + name))
				.build();
	}

	public void prepare(int color, CloudStatus status, float height, int range, Vec3 camera, long gameTime, float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		Gusts gusts = WindField.gusts((double) gameTime + partialTick);
		int rain = Math.round(level.getRainLevel(partialTick) * WEATHER_STEPS);
		int thunder = Math.round(level.getThunderLevel(partialTick) * WEATHER_STEPS);
		for (Layer layer : this.layers) {
			layer.prepare(color, status == CloudStatus.FAST, height, range * 16, camera, gusts, gameTime, rain, thunder);
		}
		// The farthest first, because clouds hide what is drawn after them.
		Arrays.sort(this.layers, Comparator.comparingDouble(layer -> -Math.abs(layer.offset.y)));
	}

	public void render(CloudStatus status, RenderPass renderPass) {
		renderPass.pushDebugGroup(() -> "Cloud layers");
		RenderSystem.bindDefaultUniforms(renderPass);
		renderPass.setPipeline(RenderSystem.getCompiledPipeline(status == CloudStatus.FAST ? FAST : FANCY, renderPass.activeSubpass()));
		for (Layer layer : this.layers) {
			layer.render(renderPass);
		}
		renderPass.popDebugGroup();
	}

	/** The number of faces of a layer, for tests. */
	int faces(CloudLayer type) {
		return Arrays.stream(this.layers).filter(layer -> layer.type == type).mapToInt(layer -> layer.faces).sum();
	}

	@Override
	public void close() {
		for (Layer layer : this.layers) {
			layer.close();
		}
	}

	/** What a mesh was built for. */
	private record Shape(int cellX, int cellZ, int radius, long step, int rain, int thunder, View view, boolean flat) {
		private boolean isCloseTo(Shape other) {
			int reach = this.view == View.INSIDE ? 0 : REACH;
			return Math.abs(this.cellX - other.cellX) <= reach && Math.abs(this.cellZ - other.cellZ) <= reach && this.radius == other.radius && this.step == other.step
					&& this.rain == other.rain && this.thunder == other.thunder && this.view == other.view && this.flat == other.flat;
		}
	}

	private static final class Layer {
		private final CloudLayer type;
		private final Vector3f offset = new Vector3f();
		private final Vector4f color = new Vector4f();

		private @Nullable Shape shape;
		private @Nullable GpuBuffer vertices;
		private int faces;

		private @Nullable Shape nextShape;
		private @Nullable CompletableFuture<Mesh> next;

		private Layer(CloudLayer type) {
			this.type = type;
		}

		private void prepare(int color, boolean flat, float height, int range, Vec3 camera, Gusts gusts, long gameTime, int rain, int thunder) {
			ARGB.vector4fFromARGB32(color).get(this.color);
			float light = Mth.lerp((float) thunder / WEATHER_STEPS, 1, STORM_LIGHT);
			this.color.mul(light, light, light, 1);
			// The position in the pattern of the clouds, which moves with the wind.
			double x = camera.x - gusts.travelledX() * this.type.drift;
			double z = camera.z - gusts.travelledZ() * this.type.drift;
			double bottom = (double) height + this.type.height - camera.y;
			View view = bottom > 0 ? View.BELOW : bottom + this.type.thickest() < 0 ? View.ABOVE : View.INSIDE;
			// Not all layers in the same frame.
			long step = (gameTime + this.type.ordinal() * (STEP / 3)) / STEP;
			Shape wanted = new Shape(Mth.floor(x / this.type.cell), Mth.floor(z / this.type.cell), Mth.ceil((float) range / this.type.cell), step, rain, thunder, view, flat);

			if (this.next != null && this.next.isDone()) {
				this.finish();
			}
			if (this.next == null && (this.shape == null || !this.shape.isCloseTo(wanted))) {
				this.nextShape = wanted;
				this.next = CompletableFuture.supplyAsync(() -> Mesh.build(this.type, wanted), Util.backgroundExecutor());
			}
			if (this.shape != null) {
				this.offset.set((float) ((double) this.shape.cellX * this.type.cell - x), (float) bottom, (float) ((double) this.shape.cellZ * this.type.cell - z));
			}
			if (this.faces > 0) {
				RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(6 * this.faces);
			}
		}

		/** Takes over the mesh that was built in the background. */
		private void finish() {
			try (Mesh mesh = this.next.join()) {
				if (this.vertices != null) {
					this.vertices.close();
					this.vertices = null;
				}
				this.faces = mesh.faces();
				if (this.faces > 0) {
					this.vertices = RenderSystem.getDevice().createBuffer(() -> "More Than EverWeather clouds " + this.type, GpuBuffer.USAGE_VERTEX, mesh.data());
				}
			}
			this.shape = this.nextShape;
			this.next = null;
		}

		private void render(RenderPass renderPass) {
			if (this.vertices == null) {
				return;
			}
			RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			renderPass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(),
					this.color, this.offset, new Matrix4f()));
			renderPass.setIndexBuffer(indices.getBuffer(), indices.type());
			renderPass.setVertexBuffer(0, this.vertices.slice());
			renderPass.drawIndexed(6 * this.faces, 1, 0, 0, 0);
		}

		private void close() {
			if (this.next != null) {
				this.next.thenAccept(Mesh::close);
				this.next = null;
			}
			if (this.vertices != null) {
				this.vertices.close();
				this.vertices = null;
			}
			this.faces = 0;
			this.shape = null;
		}
	}

	/** Vertices in memory that has to be freed. */
	private static final class Mesh implements CloudMesh.Output, AutoCloseable {
		private ByteBuffer buffer = MemoryUtil.memAlloc(1 << 18);

		private static Mesh build(CloudLayer type, Shape shape) {
			Mesh mesh = new Mesh();
			try {
				CloudMesh.build(type, shape.cellX, shape.cellZ, shape.radius, (double) shape.step * STEP, (double) shape.rain / WEATHER_STEPS,
						(double) shape.thunder / WEATHER_STEPS, shape.view, shape.flat, mesh);
			} catch (Throwable e) {
				mesh.close();
				throw e;
			}
			return mesh;
		}

		@Override
		public void vertex(float x, float y, float z, float brightness, float alpha) {
			if (this.buffer.remaining() < VERTEX_SIZE) {
				this.buffer = MemoryUtil.memRealloc(this.buffer, this.buffer.capacity() * 2);
			}
			byte shade = (byte) Math.round(brightness * 255);
			this.buffer.putFloat(x).putFloat(y).putFloat(z).put(shade).put(shade).put(shade).put((byte) Math.round(alpha * 255));
		}

		private int faces() {
			return this.buffer.position() / VERTEX_SIZE / 4;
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
