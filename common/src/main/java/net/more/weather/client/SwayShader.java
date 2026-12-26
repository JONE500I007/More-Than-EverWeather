package net.more.weather.client;

import net.more.weather.MoreThanEverWeather;

/**
 * Adds the sway to the terrain vertex shader of the game, or that of Sodium, when it is loaded. Fabric and NeoForge each bring their own version of that
 * file, and so do some resource packs, so replacing it would break what they changed.
 */
public final class SwayShader {
	private static final String MAIN = "void main() {";
	private static final String POSITION = "vec3 pos = vertexData.position + (ChunkPosition - CameraBlockPos) + CameraOffset;";
	private static final String INCLUDE = "#include <" + MoreThanEverWeather.MOD_ID + ":sway.glsl>\n\n";
	private static final String SWAY = """

		    int swayFace = int(texelFetch(TerrainVertexBuffer, BufferStartOffsets.x + (gl_VertexIndex >> 2) * PER_FACE_INCREMENT).x);
		    pos += sway(swayFace, vertexData.position, unpackPosition(swayFace), ChunkPosition - CameraBlockPos, vertexData.UV2.y);
		""".stripTrailing();

	private static final String SODIUM_POSITION = "vec3 position = (_vert_position + translation) - u_CameraOffset;";
	private static final String SODIUM_SWAY = """

		    position += sway_sodium(a_LightAndData[2], a_Position, position, float(a_LightAndData[1]) / 256.0);
		""".stripTrailing();

	/** Only for comparing the speed with and without. Needs a reload. */
	static boolean enabled = true;

	private static boolean sodiumReady;
	private static boolean applied;
	private static boolean appliedToSodium;
	private static boolean warned;

	private SwayShader() {
	}

	public static String patch(String source) {
		String patched = patch(source, POSITION, SWAY);
		applied = patched != source;
		return patched;
	}

	public static String patchSodium(String source) {
		// Without the uniform the shader could not be used at all.
		if (!sodiumReady) {
			return source;
		}
		String patched = patch(source, SODIUM_POSITION, SODIUM_SWAY);
		appliedToSodium = patched != source;
		return patched;
	}

	/** Called once the pipelines of Sodium have the uniform. */
	public static void setSodiumReady() {
		sodiumReady = true;
	}

	/** Leaves a shader that it does not recognise as it is. Then plants stand still, but the game still works. */
	private static String patch(String source, String anchor, String sway) {
		if (!enabled) {
			return source;
		}
		int main = source.indexOf(MAIN);
		int position = source.indexOf(anchor, Math.max(0, main));
		if (main < 0 || position < 0) {
			if (!warned) {
				MoreThanEverWeather.LOGGER.warn("Plants will not move with the wind, because something else has changed the terrain shader");
				warned = true;
			}
			return source;
		}
		int end = position + anchor.length();
		return source.substring(0, main) + INCLUDE + source.substring(main, end) + sway + source.substring(end);
	}

	static boolean isApplied() {
		return applied;
	}

	static boolean isAppliedToSodium() {
		return appliedToSodium;
	}
}
