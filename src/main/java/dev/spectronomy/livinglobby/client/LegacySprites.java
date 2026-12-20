package dev.spectronomy.livinglobby.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/** 1.20.1 reads the same GUI resources and nine-slice metadata without a vanilla GUI atlas. */
final class LegacySprites {
    private static final Map<ResourceLocation, Sprite> SPRITES = new HashMap<>();

    private record Sprite(ResourceLocation texture, int textureWidth, int textureHeight, int width, int height,
                          int left, int top, int right, int bottom, boolean tile, boolean stretchInner) {}

    static void clear() { SPRITES.clear(); }

    static boolean has(ResourceLocation id) { return sprite(id) != null; }

    static int border(ResourceLocation id) {
        Sprite sprite = sprite(id);
        return sprite == null ? 0 : sprite.left;
    }

    private static Sprite sprite(ResourceLocation id) {
        if (SPRITES.containsKey(id)) return SPRITES.get(id);
        ResourceLocation texture = id.withPath(path -> "textures/gui/sprites/" + path + ".png");
        var manager = Minecraft.getInstance().getResourceManager();
        Sprite sprite = null;
        try (var in = manager.open(texture); NativeImage image = NativeImage.read(in)) {
            int left = 0, top = 0, right = 0, bottom = 0;
            int width = image.getWidth(), height = image.getHeight();
            boolean tile = false, stretchInner = true;
            var metadata = manager.getResource(texture.withPath(path -> path + ".mcmeta"));
            if (metadata.isPresent()) try (var reader = metadata.get().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                if (json.has("gui") && json.getAsJsonObject("gui").has("scaling")) {
                    JsonObject scaling = json.getAsJsonObject("gui").getAsJsonObject("scaling");
                    String type = scaling.has("type") ? scaling.get("type").getAsString() : "stretch";
                    tile = type.equals("tile") || type.equals("nine_slice");
                    stretchInner = !tile || scaling.has("stretch_inner") && scaling.get("stretch_inner").getAsBoolean();
                    if (scaling.has("width")) width = scaling.get("width").getAsInt();
                    if (scaling.has("height")) height = scaling.get("height").getAsInt();
                    if (scaling.has("border")) {
                        var border = scaling.get("border");
                        if (border.isJsonPrimitive()) left = top = right = bottom = border.getAsInt();
                        else {
                            JsonObject edges = border.getAsJsonObject();
                            left = edges.get("left").getAsInt();
                            top = edges.get("top").getAsInt();
                            right = edges.get("right").getAsInt();
                            bottom = edges.get("bottom").getAsInt();
                        }
                    }
                }
            }
            if (width <= 0 || height <= 0 || left < 0 || top < 0 || right < 0 || bottom < 0
                    || left + right > width || top + bottom > height) throw new IllegalArgumentException("invalid sprite dimensions");
            sprite = new Sprite(texture, image.getWidth(), image.getHeight(), width, height, left, top, right, bottom, tile, stretchInner);
        } catch (Exception ignored) {
            // Missing or malformed optional pack sprites stay absent until the next reload.
        }
        SPRITES.put(id, sprite);
        return sprite;
    }

    static void draw(GuiGraphics g, ResourceLocation id, int x, int y, int width, int height, int color) {
        Sprite s = sprite(id);
        if (s == null) return;
        int left = Math.min(s.left, width / 2), right = Math.min(s.right, width / 2);
        int top = Math.min(s.top, height / 2), bottom = Math.min(s.bottom, height / 2);
        int[] xs = {x, x + left, x + width - right, x + width};
        int[] ys = {y, y + top, y + height - bottom, y + height};
        int[] us = {0, s.left, s.width - s.right, s.width};
        int[] vs = {0, s.top, s.height - s.bottom, s.height};
        // cap the same small-tile explosion as Theme's atlas path, especially the full-screen viewfinder.
        int midWidth = s.width - s.left - s.right, midHeight = s.height - s.top - s.bottom;
        long cols = midWidth <= 0 ? Integer.MAX_VALUE : (width + (long) midWidth - 1) / midWidth;
        long rows = midHeight <= 0 ? Integer.MAX_VALUE : (height + (long) midHeight - 1) / midHeight;
        boolean tile = s.tile && (cols + 2) * (rows + 2) <= 64;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
        for (int col = 0; col < 3; col++)
            for (int row = 0; row < 3; row++)
                if (xs[col + 1] > xs[col] && ys[row + 1] > ys[row] && us[col + 1] > us[col] && vs[row + 1] > vs[row])
                    piece(g, s, xs[col], ys[row], xs[col + 1] - xs[col], ys[row + 1] - ys[row],
                            us[col], vs[row], us[col + 1] - us[col], vs[row + 1] - vs[row],
                            tile && col == 1 && (row != 1 || !s.stretchInner),
                            tile && row == 1 && (col != 1 || !s.stretchInner));
        g.setColor(1, 1, 1, 1);
    }

    private static void piece(GuiGraphics g, Sprite s, int x, int y, int width, int height,
                              int u, int v, int sourceWidth, int sourceHeight, boolean tileX, boolean tileY) {
        int stepX = tileX ? sourceWidth : width, stepY = tileY ? sourceHeight : height;
        float scaleX = s.textureWidth / (float) s.width, scaleY = s.textureHeight / (float) s.height;
        for (int dy = 0; dy < height; dy += stepY)
            for (int dx = 0; dx < width; dx += stepX) {
                int w = Math.min(stepX, width - dx), h = Math.min(stepY, height - dy);
                int sw = Math.round((tileX ? w : sourceWidth) * scaleX), sh = Math.round((tileY ? h : sourceHeight) * scaleY);
                g.blit(s.texture, x + dx, y + dy, w, h, u * scaleX, v * scaleY, sw, sh, s.textureWidth, s.textureHeight);
            }
    }

    private LegacySprites() {}
}
