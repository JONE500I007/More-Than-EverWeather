#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

layout(location = 0) in vec3 position;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

void main() {
    float dist = fog_spherical_distance(position);
    // Fades into the distance like the clouds of the game, and close to the camera, so that it can fly into a box without a jump.
    float alpha = vertexColor.a * (1.0 - linear_fog_value(dist, 0.0, FogCloudsEnd)) * smoothstep(0.0, 24.0, dist);
    #ifdef DEPTH_ONLY
    if (alpha < 0.05) {
        discard;
    }
    #endif
    fragColor = vec4(vertexColor.rgb, alpha);
}
