#version 330
#extension GL_ARB_separate_shader_objects : require

// the photo's look on the world, 26.x and on (older games use shaders/post/look.json and the game's color_convolve):
// color_convolve's sums with the look's numbers, which client/Photo writes into LookConfig

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform LookConfig {
    vec3 RedMatrix;
    vec3 GreenMatrix;
    vec3 BlueMatrix;
    vec3 Offset;
    vec3 ColorScale;
    float Saturation;
};

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 InTexel = texture(InSampler, texCoord);
    vec3 OutColor = vec3(dot(InTexel.rgb, RedMatrix), dot(InTexel.rgb, GreenMatrix), dot(InTexel.rgb, BlueMatrix)) * ColorScale + Offset;
    float Luma = dot(OutColor, vec3(0.3, 0.59, 0.11));
    fragColor = vec4((OutColor - Luma) * Saturation + Luma, 1.0);
}
