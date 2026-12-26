#version 330
#extension GL_ARB_separate_shader_objects : require

// Light, and nothing but light: black is nothing, and fog doesn't lie over it but takes it away.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 6) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

void main() {
    vec3 light = texture(Sampler0, texCoord0).rgb * vertexColor.rgb * vertexColor.a * ColorModulator.rgb;
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(light * (1.0 - fog * FogColor.a), 1.0);
}
