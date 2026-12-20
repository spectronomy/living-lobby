package dev.spectronomy.livinglobby.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * the few ways the menu draws that differ between the versions: 1.21.1 draws at once, with a 4x4 pose, a z and a shader
 * color; 26.x collects what's drawn, flat (a 3x2 pose, strata instead of a z) with each piece's color its own. render thread
 */
public final class Gfx {
    static void push(GuiGraphics g) {
        //? if <1.21.11 {
        g.pose().pushPose();
        //?} else
        /*g.pose().pushMatrix();*/
    }

    static void pop(GuiGraphics g) {
        //? if <1.21.11 {
        g.pose().popPose();
        //?} else
        /*g.pose().popMatrix();*/
    }

    static void move(GuiGraphics g, float x, float y) {
        //? if <1.21.11 {
        g.pose().translate(x, y, 0);
        //?} else
        /*g.pose().translate(x, y);*/
    }

    /** moved and over what's drawn so far, text too (1.21.1: lifted by z, the text's batch comes after the fills; 26.x: the next stratum) */
    static void over(GuiGraphics g, float x, float y, float z) {
        //? if <1.21.11 {
        g.pose().translate(x, y, z);
        //?} else {
        /*g.nextStratum();
        g.pose().translate(x, y);
        *///?}
    }

    static void scale(GuiGraphics g, float s) {
        //? if <1.21.11 {
        g.pose().scale(s, s, 1);
        //?} else
        /*g.pose().scale(s, s);*/
    }

    static void turn(GuiGraphics g, float degrees) {
        //? if <1.21.11 {
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(degrees));
        //?} else
        /*g.pose().rotate((float) Math.toRadians(degrees));*/
    }

    /** where this point of the menu is on screen, with the pose as it is now */
    static float[] onScreen(GuiGraphics g, float x, float y) {
        //? if <1.21.11 {
        org.joml.Vector3f v = g.pose().last().pose().transformPosition(x, y, 0, new org.joml.Vector3f());
        //?} else
        /*org.joml.Vector2f v = g.pose().transformPosition(x, y, new org.joml.Vector2f());*/
        return new float[]{v.x, v.y};
    }

    /** a gui sprite, tinted argb */
    static void sprite(GuiGraphics g, ResourceLocation id, int x, int y, int w, int h, int argb) {
        //? if <1.21 {
        /*LegacySprites.draw(g, id, x, y, w, h, argb);*/
        //?} else if <1.21.11 {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        g.blitSprite(id, x, y, w, h);
        g.setColor(1, 1, 1, 1);
        //?} else
        /*g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, id, x, y, w, h, argb);*/
    }

    /** an atlas's sprite (a block's face), faded */
    static void sprite(GuiGraphics g, net.minecraft.client.renderer.texture.TextureAtlasSprite s, int x, int y, int w, int h, float alpha) {
        //? if <1.21.11 {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(x, y, 0, w, h, s, 1, 1, 1, alpha);
        //?} else
        /*g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, s, x, y, w, h, alpha(alpha));*/
    }

    /** a part (u, v, its size in the texture) of a whole texture, stretched to w by h, faded */
    static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, float u, float v, int uw, int vh, int texW, int texH, float alpha) {
        //? if <1.21.11 {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blit(tex, x, y, w, h, u, v, uw, vh, texW, texH);
        g.setColor(1, 1, 1, 1);
        //?} else
        /*g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, alpha(alpha));*/
    }

    /** a player's face (the hat over it), faded */
    static void face(GuiGraphics g, ResourceLocation skin, int x, int y, int size, float alpha) {
        blit(g, skin, x, y, size, size, 8, 8, 8, 8, 64, 64, alpha);
        blit(g, skin, x, y, size, size, 40, 8, 8, 8, 64, 64, alpha);
    }

    static boolean pauseMenu(net.minecraft.client.gui.screens.PauseScreen pause) {
        //? if <1.21 {
        /*return ((dev.spectronomy.livinglobby.mixin.PauseScreenAccessor) pause).livinglobby$showPauseMenu();*/
        //?} else
        return pause.showsPauseMenu();
    }

    static void bounds(net.minecraft.client.gui.components.AbstractWidget widget, int w, int h, int x, int y) {
        widget.setWidth(w);
        widget.setX(x);
        widget.setY(y);
        //? if >=1.21 {
        widget.setHeight(h);
        //?} else
        /*((dev.spectronomy.livinglobby.mixin.WidgetAccessor) widget).livinglobby$height(h);*/
    }

    static ResourceLocation skin(net.minecraft.client.multiplayer.PlayerInfo player) {
        //? if <1.21 {
        /*return player.getSkinLocation();*/
        //?} else
        return player.getSkin().texture();
    }

    static ResourceLocation skin(net.minecraft.client.player.AbstractClientPlayer player) {
        //? if <1.21 {
        /*return player.getSkinTextureLocation();*/
        //?} else
        return player.getSkin().texture();
    }

    static ResourceLocation defaultSkin(java.util.UUID player) {
        //? if <1.21 {
        /*return net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin(player);*/
        //?} else if >=1.21.11 {
        /*return net.minecraft.client.resources.DefaultPlayerSkin.get(player).body().texturePath();*/
        //?} else
        return net.minecraft.client.resources.DefaultPlayerSkin.get(player).texture();
    }

    static void item(GuiGraphics g, ItemStack stack, int x, int y) {
        //? if <26 {
        g.renderItem(stack, x, y);
        //?} else
        /*g.item(stack, x, y);*/
    }

    /** a tooltip at the mouse, shown over everything once this frame is drawn */
    static void tooltip(GuiGraphics g, Font font, Component c, int mx, int my) {
        //? if <1.21.11 {
        net.minecraft.client.gui.screens.Screen screen = net.minecraft.client.Minecraft.getInstance().screen;
        if (screen != null) screen.setTooltipForNextRenderPass(font.split(c, 200));
        //?} else {
        /*int width = Math.max(1, Math.min(200, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2));
        g.setTooltipForNextFrame(font, font.split(c, width), mx, my);
        *///?}
    }

    static void tooltip(GuiGraphics g, Font font, List<FormattedCharSequence> lines, int mx, int my) {
        //? if <1.21.11 {
        net.minecraft.client.gui.screens.Screen screen = net.minecraft.client.Minecraft.getInstance().screen;
        if (screen != null) screen.setTooltipForNextRenderPass(lines);
        //?} else
        /*g.setTooltipForNextFrame(font, lines, mx, my);*/
    }

    //? if >=26.4
    /*private static final java.util.Map<ResourceLocation, net.minecraft.client.renderer.texture.TextureResources> OURS = new java.util.HashMap<>();*/

    /** a picture of ours as a texture under this id (the image is the texture's now); smooth: drawn smaller than it is, not pixel-sampled */
    static void texture(ResourceLocation id, com.mojang.blaze3d.platform.NativeImage img, boolean smooth) {
        //? if <1.21.5 {
        net.minecraft.client.renderer.texture.DynamicTexture t = new net.minecraft.client.renderer.texture.DynamicTexture(img);
        t.setFilter(smooth, false);
        net.minecraft.client.Minecraft.getInstance().getTextureManager().register(id, t);
        //?} else if <26.4 {
        /*var t = new net.minecraft.client.renderer.texture.DynamicTexture(() -> "livinglobby " + id, img);
        net.minecraft.client.Minecraft.getInstance().getTextureManager().register(id, t);
        *///?} else {
        /*release(id);
        var t = net.minecraft.client.renderer.texture.TextureResources.from2dImage(() -> "livinglobby " + id, img,
                com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().getClampToEdge(smooth ? com.mojang.renderpearl.api.textures.FilterMode.LINEAR : com.mojang.renderpearl.api.textures.FilterMode.NEAREST));
        img.close(); // uploaded
        OURS.put(id, t);
        net.minecraft.client.Minecraft.getInstance().getTextureManager().registerProvider(id, new net.minecraft.client.renderer.texture.ExternalTextureProvider(t));
        *///?}
    }

    static void release(ResourceLocation id) {
        net.minecraft.client.Minecraft.getInstance().getTextureManager().release(id);
        //? if >=26.4 {
        /*var t = OURS.remove(id);
        if (t != null) t.close();
        *///?}
    }

    /** the system's file browser or viewer on this */
    static void open(java.io.File f) {
        //? if <26.3 {
        net.minecraft.Util.getPlatform().openFile(f);
        //?} else
        /*com.mojang.blaze3d.Blaze3D.openPath(f.toPath());*/
    }

    // ---------------------------------------------------------------- the game's widgets, handed what 1.21.1 handed them

    //? if >=1.21.11 {
    /*public static net.minecraft.client.input.KeyEvent keyEvent(int key, int scan, int mods) {
        //? if >=26.4 {
        return new net.minecraft.client.input.KeyEvent(key, scan, mods, false);
        //?} else
        return new net.minecraft.client.input.KeyEvent(key, scan, mods);
    }
    *///?}

    //? if >=1.21.11 {
    /*public static net.minecraft.client.input.CharacterEvent characterEvent(char c, int mods) {
        //? if >=26 {
        return new net.minecraft.client.input.CharacterEvent(c);
        //?} else
        return new net.minecraft.client.input.CharacterEvent(c, mods);
    }
    *///?}

    static boolean key(net.minecraft.client.gui.components.events.GuiEventListener w, int key, int scan, int mods) {
        //? if <1.21.11 {
        return w.keyPressed(key, scan, mods);
        //?} else
        /*return w.keyPressed(Gfx.keyEvent(key, scan, mods));*/
    }

    static boolean typed(net.minecraft.client.gui.components.events.GuiEventListener w, char c, int mods) {
        //? if <1.21.11 {
        return w.charTyped(c, mods);
        //?} else
        /*return w.charTyped(characterEvent(c, mods));*/
    }

    // 26.x numbers the mouse's buttons its own way (left 1, middle 2, right 3); ours are glfw's, as 1.21's (left 0, right 1, middle 2)
    static int button(int b26) {
        //? if >=26.3 {
        /*return b26 == 1 ? 0 : b26 == 3 ? 1 : b26 == 2 ? 2 : b26 - 1;*/
        //?} else
        return b26;
    }
    static int button26(int b) {
        //? if >=26.3 {
        /*return b == 0 ? 1 : b == 1 ? 3 : b == 2 ? 2 : b + 1;*/
        //?} else
        return b;
    }

    static boolean click(net.minecraft.client.gui.components.events.GuiEventListener w, double x, double y, int button) {
        //? if <1.21.11 {
        return w.mouseClicked(x, y, button);
        //?} else
        /*return w.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button26(button), 0)), false);*/
    }

    static boolean release(net.minecraft.client.gui.components.events.GuiEventListener w, double x, double y, int button) {
        //? if <1.21.11 {
        return w.mouseReleased(x, y, button);
        //?} else
        /*return w.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button26(button), 0)));*/
    }

    static boolean keyUp(net.minecraft.client.gui.components.events.GuiEventListener w, int key, int scan, int mods) {
        //? if <1.21.11 {
        return w.keyReleased(key, scan, mods);
        //?} else
        /*return w.keyReleased(Gfx.keyEvent(key, scan, mods));*/
    }

    /** a button pressed as by enter */
    static void press(net.minecraft.client.gui.components.AbstractButton b) {
        //? if <1.21.11 {
        b.onPress();
        //?} else
        /*b.onPress(Gfx.keyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0));*/
    }

    /** a line in the game's chat, from this client */
    static void chat(Component c) {
        //? if <1.21.9 {
        net.minecraft.client.Minecraft.getInstance().gui.getChat().addMessage(c);
        //?} else if <26 {
        /*net.minecraft.client.Minecraft.getInstance().gui.getChat().addMessage(c);*/
        //?} else
        /*net.minecraft.client.Minecraft.getInstance().gui.getChat().addClientSystemMessage(c);*/

    }

    /** a widget drawn where it is (26.x takes the mouse from g) */
    static void draw(net.minecraft.client.gui.components.Renderable w, GuiGraphics g, int mx, int my) {
        //? if >=26.4 {
        /*w.extractRenderState(g);*/
        //?} else
        w.render(g, mx, my, 0);
    }

    static boolean key(net.minecraft.client.gui.components.CommandSuggestions s, int key, int scan, int mods) {
        //? if <1.21.11 {
        return s.keyPressed(key, scan, mods);
        //?} else
        /*return s.keyPressed(Gfx.keyEvent(key, scan, mods));*/
    }

    static boolean click(net.minecraft.client.gui.components.CommandSuggestions s, double x, double y, int button) {
        //? if <1.21.11 {
        return s.mouseClicked(x, y, button);
        //?} else
        /*return s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button26(button), 0)));*/
    }

    // shortcut: 26.x's suggestions take the mouse from g, not moved by dy: their hover may sit a line off where the chat's lifted
    static void draw(net.minecraft.client.gui.components.CommandSuggestions s, GuiGraphics g, int mx, int my) {
        //? if >=26.4 {
        /*s.extractRenderState(g);*/
        //?} else
        s.render(g, mx, my);
    }

    static void visible(net.minecraft.client.gui.components.AbstractWidget w, boolean on) {
        //? if <26.4 {
        w.visible = on;
        //?} else
        /*w.setVisible(on);*/
    }

    static boolean visible(net.minecraft.client.gui.components.AbstractWidget w) {
        //? if <26.4 {
        return w.visible;
        //?} else
        /*return w.isVisible();*/
    }

    /** whether a key is down now (1.21.1 asks glfw by the window, 26.x sdl) */
    static boolean down(int key) {
        //? if <1.21.11 {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(), key);
        //?} else if <26.3 {
        /*return com.mojang.blaze3d.platform.InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow(), key);*/
        //?} else
        /*return com.mojang.blaze3d.platform.InputConstants.isKeyDown(key);*/
    }

    // ---------------------------------------------------------------- styled text under the mouse

    /** the style of the text at mx in this line drawn from x (its row is the caller's to check) */
    static net.minecraft.network.chat.@org.jetbrains.annotations.Nullable Style styleAt(Font font, FormattedCharSequence line, int x, int y, double mx, double my) {
        //? if <1.21.11 {
        return font.getSplitter().componentStyleAtWidth(line, (int) Math.floor(mx) - x);
        //?} else {
        /*net.minecraft.network.chat.Style[] found = {null};
        net.minecraft.client.gui.ActiveTextCollector.findElementUnderCursor(new net.minecraft.client.renderer.state.gui.GuiTextRenderState(font, line, new org.joml.Matrix3x2f(), x, y, -1, 0, false, true, null),
                (float) mx, (float) my, s -> found[0] = s);
        return found[0];
        *///?}
    }

    /** what the game shows for a style's hover: its text, an item, an entity (with advanced tooltips) */
    static void hover(GuiGraphics g, Font font, net.minecraft.network.chat.Style s, int mx, int my) {
        //? if <1.21.11 {
        g.renderComponentHoverEffect(font, s, mx, my);
        //?} else {
        /*switch (s.getHoverEvent()) {
            case net.minecraft.network.chat.HoverEvent.ShowItem(var item) -> {
                //? if >=26 {
                g.setTooltipForNextFrame(font, item.create(), mx, my);
                //?} else
                g.setTooltipForNextFrame(font, item, mx, my);
            }
            case net.minecraft.network.chat.HoverEvent.ShowEntity(var entity) -> {
                if (net.minecraft.client.Minecraft.getInstance().options.advancedItemTooltips) g.setComponentTooltipForNextFrame(font, entity.getTooltipLines(), mx, my);
            }
            case net.minecraft.network.chat.HoverEvent.ShowText(var text) -> g.setTooltipForNextFrame(font, font.split(text, Math.max(g.guiWidth() / 2, 200)), mx, my);
            case null, default -> {}
        }
        *///?}
    }

    private static int alpha(float a) { return Math.round(Math.max(0, Math.min(1, a)) * 255) << 24 | 0xFFFFFF; }

    private Gfx() {}
}
