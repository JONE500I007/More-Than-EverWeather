// Moves plants and leaves with the wind. SwayShader puts this into the terrain vertex shader of the game, or that of Sodium.
// Plants are marked by PlantSway, and SwayUniform fills in the wind.

layout(std140) uniform MoreThanEverWeatherSway {
    // Direction the wind blows towards, and its strength.
    vec4 SwayWind;
    // Where the camera's block is in the noise of the large (xy) and small (zw) gusts: whole cells and the rest.
    ivec4 SwayGustCell;
    vec4 SwayGustOffset;
    // Four waves that roll over the land. The phase is that of the camera's block at this moment.
    vec4 SwayWaveX;
    vec4 SwayWaveZ;
    vec4 SwayWavePhase;
    // The camera: x and z in its block, y in the world. Last the height of its block.
    vec4 SwayCamera;
    // Noise cells per block, for the large and small gusts.
    vec2 SwayGustScale;
    // What the player has set: how much plants (x) and leaves (y) move, 1 is usual.
    vec2 SwayAmount;
};

const int SWAY_SOFT = 1;
const int SWAY_STIFF = 2;
const int SWAY_HANGING = 3;
const int SWAY_LEAVES = 4;
const int SWAY_VINE = 5;

// The same as WindField.corner.
float sway_corner(ivec2 cell) {
    uint hash = uint(cell.x) * 0x9E3779B9u ^ uint(cell.y) * 0x85EBCA6Bu;
    hash = (hash ^ (hash >> 15u)) * 0x2C1B3C6Du;
    hash = (hash ^ (hash >> 12u)) * 0x297A2D39u;
    hash ^= hash >> 15u;
    return float(hash >> 8u) / 16777216.0;
}

float sway_noise(ivec2 cell, vec2 position) {
    vec2 whole = floor(position);
    vec2 t = position - whole;
    t = t * t * (3.0 - 2.0 * t);
    cell += ivec2(whole);
    float near = mix(sway_corner(cell), sway_corner(cell + ivec2(1, 0)), t.x);
    float far = mix(sway_corner(cell + ivec2(0, 1)), sway_corner(cell + ivec2(1, 1)), t.x);
    return mix(near, far, t.y);
}

// The same as WindField.Gusts.at, so plants bend under the gusts that carry the dust and slant the rain.
float sway_gust(vec2 fromCamera) {
    return 0.5 + 0.7 * sway_noise(SwayGustCell.xy, SwayGustOffset.xy + fromCamera * SwayGustScale.x)
        + 0.3 * sway_noise(SwayGustCell.zw, SwayGustOffset.zw + fromCamera * SwayGustScale.y);
}

// at is where to look up the wind: x and z from the camera's block, and y in the world. Heights are small enough for that, and it
// must not depend on the height of the camera, or the leaves would jump when the player does.
// height is the height above the root, or for hanging plants the length below the ceiling.
vec3 sway_move(int kind, float open, float height, vec3 at, float skyLight) {
    float strength = SwayWind.z * sway_gust(at.xz);
    vec4 wave = SwayWavePhase + SwayWaveX * at.x + SwayWaveZ * at.z;
    float roll = 0.6 * sin(wave.x) + 0.4 * sin(wave.y);
    vec2 across = vec2(-SwayWind.y, SwayWind.x);

    if (kind == SWAY_LEAVES || kind == SWAY_VINE) {
        open = smoothstep(0.0, 0.35, skyLight);
        vec3 rustle = sin(wave.zwz + vec3(1.3, 1.7, -1.1) * at.y);
        if (kind == SWAY_VINE) {
            // Vines are only 0.05 blocks away from their wall.
            return min(1.0, SwayAmount.y) * open * min(0.03, 0.01 + 0.03 * strength) * vec3(rustle.x, 0.0, rustle.y);
        }
        vec3 offset = (0.008 + 0.03 * strength) * rustle;
        offset.xz += SwayWind.xy * strength * (0.03 + 0.05 * roll);
        return SwayAmount.y * open * offset;
    }

    height = clamp(height, 0.0, 7.0);
    if (height <= 0.0) {
        return vec3(0.0);
    }

    vec2 flutter = sin(wave.zw);
    float lean = strength * (0.45 + 0.28 * roll) + 0.03 * roll + 0.07 * strength * flutter.x;
    float side = (0.015 + 0.08 * strength) * flutter.y;
    // Bends more towards the tip.
    float bend = SwayAmount.x * height * height / (height + 0.6);
    if (kind == SWAY_STIFF) {
        bend *= 0.15;
    } else if (kind == SWAY_HANGING) {
        bend *= 0.45;
    }
    vec2 offset = open * bend * (SwayWind.xy * lean + across * side);
    float far = length(offset);
    offset *= min(1.0, 0.65 * height / max(far, 0.0001));
    far = min(far, 0.65 * height);
    // The tip goes round instead of only sideways, so plants do not get longer.
    float drop = height - sqrt(height * height - far * far);
    return vec3(offset.x, kind == SWAY_HANGING ? drop : -drop, offset.y);
}

// For the terrain shader of the game. packedFace has the position of the block in its lower 24 bits and the mark of PlantSway in
// the upper 8. vertex and block are positions in the section, and section is the position of that section from the camera's block.
vec3 sway(int packedFace, vec3 vertex, vec3 block, ivec3 section, float skyLight) {
    int mark = (packedFace >> 24) & 0xFF;
    if (mark == 0) {
        return vec3(0.0);
    }
    int kind = mark >> 5;
    // Each plant moves as one piece. Leaves move by the position of each corner, so the blocks of a tree stay joined.
    vec3 at = vec3(section) + (kind == SWAY_LEAVES || kind == SWAY_VINE ? vertex : floor(block + 0.5));
    at.y += SwayCamera.w;
    float inBlock = vertex.y - block.y;
    float height = float(mark & 7) + (kind == SWAY_HANGING ? 1.0 - inBlock : inBlock);
    return sway_move(kind, float((mark >> 3) & 3) / 3.0, height, at, skyLight);
}

// For Sodium, which does not keep the position of the block. The upper 5 bits of the material have the kind and how open it is, and
// the upper 2 bits of both halves of the position have the height. See PlantSway.sodiumHeight.
vec3 sway_sodium(uint material, uvec2 packedPosition, vec3 fromCamera, float skyLight) {
    int mark = int(material >> 3u);
    if (mark == 0) {
        return vec3(0.0);
    }
    int kind = mark >> 2;
    float height = float((packedPosition.x >> 30u) | ((packedPosition.y >> 30u) << 2u)) / (kind == SWAY_SOFT ? 7.0 : 2.0);
    return sway_move(kind, float(mark & 3) / 3.0, height, fromCamera + SwayCamera.xyz, skyLight);
}
