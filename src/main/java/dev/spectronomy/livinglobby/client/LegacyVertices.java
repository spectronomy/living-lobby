package dev.spectronomy.livinglobby.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** 1.20.1's bulk quad writer has no alpha argument. */
final class LegacyVertices implements VertexConsumer {
    private final VertexConsumer out;
    private final float alpha;

    LegacyVertices(VertexConsumer out, float alpha) { this.out = out; this.alpha = alpha; }
    @Override public VertexConsumer vertex(double x, double y, double z) { out.vertex(x, y, z); return this; }
    @Override public VertexConsumer color(int r, int g, int b, int a) { out.color(r, g, b, Math.round(a * alpha)); return this; }
    @Override public VertexConsumer uv(float u, float v) { out.uv(u, v); return this; }
    @Override public VertexConsumer overlayCoords(int u, int v) { out.overlayCoords(u, v); return this; }
    @Override public VertexConsumer uv2(int u, int v) { out.uv2(u, v); return this; }
    @Override public VertexConsumer normal(float x, float y, float z) { out.normal(x, y, z); return this; }
    @Override public void endVertex() { out.endVertex(); }
    @Override public void defaultColor(int r, int g, int b, int a) { out.defaultColor(r, g, b, Math.round(a * alpha)); }
    @Override public void unsetDefaultColor() { out.unsetDefaultColor(); }
}
