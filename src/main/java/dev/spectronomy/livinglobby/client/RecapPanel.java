package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.Messages;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * the rest stop's recap (Messages.RECAP): a card for each player, what they did since the last stop under the lines'
 * items, and the titles they won under their name (recap.<namespace>.<name>.award). it opens by itself once, under its
 * button in the top row (LobbyScreen); a click elsewhere puts it away. drawn from the panel sprite, the theme's colors
 */
final class RecapPanel {
    private static final int COL = 30, ROW = 12, HEAD = 18;
    static @Nullable Messages.Recap recap;
    static boolean open;
    private static long openedAt;
    private static List<ItemStack> icons = List.of();
    private static int x, y, w, h; // where it was drawn last (the clicks)

    /** the server's recap, as the rest stop opens: shown at once */
    static void show(Messages.Recap r) {
        recap = r;
        List<ItemStack> list = new ArrayList<>();
        for (Messages.Line l : r.lines()) list.add(new ItemStack(BuiltInRegistries.ITEM.getOptional(l.icon()).orElse(net.minecraft.world.item.Items.PAPER)));
        icons = list;
        toggle(true);
    }

    static void reset() {
        recap = null;
        open = false;
    }

    static boolean has() { return recap != null && !recap.cards().isEmpty(); }

    static void toggle(boolean on) {
        open = on && has();
        openedAt = Util.getMillis();
    }

    /** a click inside it stays there; outside it, it closes (and the click goes on) */
    static boolean mouseClicked(double mx, double my) {
        if (!open) return false;
        if (mx >= x && mx < x + w && my >= y && my < y + h) return true;
        toggle(false);
        return false;
    }

    /** the panel under its button (bx, by: the button's bottom left), on the screen */
    static void render(GuiGraphics g, Font font, int bx, int by, int screenW, int mx, int my, float a) {
        if (!open || recap == null) return;
        float t = Mth.clamp((Util.getMillis() - openedAt) / 140f, 0, 1), e = 1 - (1 - t) * (1 - t), pa = a * e;
        if (pa < 0.02f) return;
        List<Messages.Card> cards = recap.cards();
        int names = 0;
        for (Messages.Card c : cards) {
            names = Math.max(names, 12 + font.width(c.name()));
            names = Math.max(names, font.width(awards(c)) + 4);
        }
        int cols = recap.lines().size();
        w = names + 12 + Math.max(1, cols) * COL;
        h = HEAD + 6;
        for (Messages.Card c : cards) h += ROW + (c.awards().isEmpty() ? 0 : 10) + 2;
        x = Mth.clamp(bx, 8, screenW - 8 - w);
        y = by + 6;
        Gfx.push(g);
        Gfx.over(g, 0, (1 - e) * -4, 200); // over the text under it
        Theme.sprite(g, LobbyScreen.PANEL, x, y, w, h, pa);
        int cx = x + 6 + names + 6;
        Component tip = null;
        if (cols == 0) g.drawString(font, Component.translatable("livinglobby.recap.none"), x + 6, y + 6, Theme.color("text_dim", pa), Theme.shadow());
        for (int i = 0; i < cols; i++) { // the lines' items along the top
            int ix = cx + i * COL + (COL - 16) / 2;
            if (pa > 0.5f) Gfx.item(g, icons.get(i), ix, y + 2);
            if (mx >= ix && mx < ix + 16 && my >= y + 2 && my < y + 18) tip = line(recap.lines().get(i));
        }
        int ry = y + HEAD + 4;
        for (Messages.Card c : cards) {
            Gfx.face(g, skin(c), x + 6, ry + 2, 8, pa);
            g.drawString(font, c.name(), x + 18, ry + 2, Theme.color("text", pa), Theme.shadow());
            for (int i = 0; i < cols && i < c.values().size(); i++) {
                long v = c.values().get(i);
                String s = shortly(v);
                boolean won = c.awards().contains(recap.lines().get(i).id());
                int sx = cx + i * COL + (COL - font.width(s)) / 2;
                g.drawString(font, s, sx, ry + 2, Theme.color(won ? "crown" : v == 0 ? "text_off" : "text", pa), Theme.shadow());
                if (mx >= cx + i * COL && mx < cx + (i + 1) * COL && my >= ry && my < ry + ROW)
                    tip = Component.translatable("livinglobby.recap.value", line(recap.lines().get(i)), v);
            }
            ry += ROW;
            if (!c.awards().isEmpty()) {
                g.drawString(font, awards(c), x + 6, ry + 1, Theme.color("crown", pa * 0.9f), Theme.shadow());
                ry += 10;
            }
            ry += 2;
        }
        Gfx.pop(g);
        if (tip != null) Gfx.tooltip(g, font, tip, mx, my);
    }

    /** its titles, in a line under the name */
    private static Component awards(Messages.Card c) {
        if (c.awards().isEmpty()) return Component.empty();
        var out = Component.literal("★ ");
        for (int i = 0; i < c.awards().size(); i++) {
            if (i > 0) out.append(", ");
            ResourceLocation id = c.awards().get(i);
            out.append(Component.translatable("recap." + id.getNamespace() + "." + id.getPath() + ".award"));
        }
        return out;
    }

    private static Component line(Messages.Line l) { return Component.translatable("recap." + l.id().getNamespace() + "." + l.id().getPath()); }

    /** 950, 1.2k, 12k, 3.4M */
    static String shortly(long v) {
        if (v < 1000) return String.valueOf(v);
        if (v < 10_000) return String.format(java.util.Locale.ROOT, "%.1fk", v / 1000.0);
        if (v < 1_000_000) return v / 1000 + "k";
        return String.format(java.util.Locale.ROOT, "%.1fM", v / 1_000_000.0);
    }

    private static ResourceLocation skin(Messages.Card c) {
        var conn = Minecraft.getInstance().getConnection();
        PlayerInfo p = conn == null ? null : conn.getPlayerInfo(c.player());
        return p != null ? Gfx.skin(p) : Gfx.defaultSkin(c.player());
    }

    private RecapPanel() {}
}
