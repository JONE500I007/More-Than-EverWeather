#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// One box for each instance.
layout(location = 0) in vec3 BoxPosition;
layout(location = 1) in vec3 BoxSize;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec3 position;
layout(location = 1) out vec4 vertexColor;

// The corners of the bottom, top, north, south, west and east faces, one bit for each corner.
const int CORNER_X = 0xF03CC3;
const int CORNER_Y = 0x6666F0;
const int CORNER_Z = 0xC3F066;

const float[] SHADE = float[](0.93, 1.0, 0.96, 0.96, 0.98, 0.98);

void main() {
    int corner = gl_VertexIndex % 24;
    vec3 inBox = vec3((CORNER_X >> corner) & 1, (CORNER_Y >> corner) & 1, (CORNER_Z >> corner) & 1);
    position = BoxPosition + inBox * BoxSize + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);
    vertexColor = Color * ColorModulator;
    vertexColor.rgb *= SHADE[corner / 4];
}
