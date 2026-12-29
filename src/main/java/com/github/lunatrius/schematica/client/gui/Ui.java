package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.text.NumberFormat;

/** The colours and shapes shared by all screens of the mod. */
public final class Ui {
    private static final ResourceLocation PAPER = texture("paper");
    private static final ResourceLocation LEATHER = texture("leather");
    private static final ResourceLocation STAIN = texture("stain");
    private static final int TILE = 128;
    private static final int STAIN_SIZE = 48;

    /** Something set into the paper, such as a list or a slot. */
    static final int INSET = 0xFFDDCFA9;
    static final int LINE = 0xFFA08355;
    /** Something set into the leather. */
    static final int DARK = 0xFF20140C;
    static final int EDGE = 0xFF20140C;
    static final int BUTTON = 0xFF6B3F20;
    static final int BUTTON_HOVER = 0xFF85522C;
    static final int BUTTON_OFF = 0xFF9A8466;
    static final int BUTTON_CHOSEN = 0xFF96701F;
    /** A line of a list, under the mouse and chosen. */
    static final int ROW_HOVER = 0xFFEDE0BD;
    static final int ROW_CHOSEN = 0xFFEBCB74;
    static final int BRASS = 0xFF8C7041;
    public static final int ACCENT = 0xFFDCAD39;
    static final int GO = 0xFF2C7A45;
    static final int STOP = 0xFF9C3329;

    // Ink, to be read on paper.
    static final int TEXT = 0x3B2A1A;
    static final int DIM = 0x75593A;
    static final int FAINT = 0xA38C67;
    static final int GREEN = 0x23702F;
    static final int YELLOW = 0x8F5A00;
    static final int RED = 0xA5261C;
    static final int BLUE = 0x2A559C;

    // To be read on leather, on buttons and in the world.
    static final int LIGHT = 0xFCF8EE;
    static final int LIGHT_DIM = 0xD2B98C;
    static final int LIGHT_FAINT = 0xCDBB99;
    static final int LIGHT_GOLD = 0xF2CB66;
    static final int LIGHT_GREEN = 0x8CEB9B;
    static final int LIGHT_YELLOW = 0xFFD75E;
    static final int LIGHT_RED = 0xFF9284;

    private Ui() {}

    /** A box with a border around it. */
    public static void box(final GuiGraphics graphics, final int x, final int y, final int width, final int height, final int fill, final int border) {
        graphics.fill(x, y, x + width, y + height, border);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
    }

    private static ResourceLocation texture(final String name) {
        return ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "textures/gui/menu/" + name + ".png");
    }

    private static void tiles(final GuiGraphics graphics, final ResourceLocation texture, final int x, final int y, final int width, final int height) {
        graphics.blit(texture, x, y, 0, 0, width, height, TILE, TILE);
    }

    /** Leather with a seam of gold and rivets around it, like the cover of the guide. */
    static void cover(final GuiGraphics graphics, final int x, final int y, final int width, final int height) {
        graphics.fill(x, y, x + width, y + height, EDGE);
        tiles(graphics, LEATHER, x + 1, y + 1, width - 2, height - 2);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0x30FFD9A0);
        graphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, 0x50000000);
        rivets(graphics, x + 2, y + height - 4, width - 4, true);
        rivets(graphics, x + 2, y + 2, height - 4, false);
        rivets(graphics, x + width - 4, y + 2, height - 4, false);
        for (final int left : new int[] { x, x + width - 7 }) {
            for (final int top : new int[] { y, y + height - 7 }) {
                corner(graphics, left, top, left == x, top == y);
            }
        }
    }

    /** Evenly spaced, with one at each end. */
    private static void rivets(final GuiGraphics graphics, final int x, final int y, final int length, final boolean across) {
        final int count = Math.max(1, length / 10);
        for (int i = 1; i < count; i++) {
            final int at = (length - 2) * i / count;
            final int left = across ? x + at : x;
            final int top = across ? y : y + at;
            graphics.fill(left, top, left + 2, top + 2, BRASS);
            graphics.fill(left, top, left + 1, top + 1, 0xFFF2CB66);
        }
    }

    /** A golden angle around a corner. */
    private static void corner(final GuiGraphics graphics, final int x, final int y, final boolean left, final boolean top) {
        final int side = left ? x : x + 3;
        final int edge = top ? y : y + 3;
        graphics.fill(x, edge, x + 7, edge + 4, EDGE);
        graphics.fill(side, y, side + 4, y + 7, EDGE);
        graphics.fill(x + 1, edge + 1, x + 6, edge + 3, ACCENT);
        graphics.fill(side + 1, y + 1, side + 3, y + 6, ACCENT);
        graphics.fill(side + 1, edge + 1, side + 2, edge + 2, 0xFFFFE9A8);
    }

    /** A page, darker towards its edges. */
    static void paper(final GuiGraphics graphics, final int x, final int y, final int width, final int height) {
        tiles(graphics, PAPER, x, y, width, height);
        graphics.enableScissor(x, y, x + width, y + height);
        RenderSystem.enableBlend();
        graphics.blit(STAIN, x + width - STAIN_SIZE * 3 / 4, y + height / 3, 0, 0, STAIN_SIZE, STAIN_SIZE, STAIN_SIZE, STAIN_SIZE);
        graphics.blit(STAIN, x - STAIN_SIZE / 4, y + height - STAIN_SIZE * 3 / 4, 0, 0, STAIN_SIZE, STAIN_SIZE, STAIN_SIZE, STAIN_SIZE);
        RenderSystem.disableBlend();
        graphics.disableScissor();
        for (int i = 0; i < 4; i++) {
            graphics.renderOutline(x + i, y + i, width - 2 * i, height - 2 * i, 0x4A - 0x12 * i << 24 | 0x5A3A18);
        }
    }

    /**
     * What is shown beside the crosshair or in a corner of the screen, with a mark in a colour of its own. The player chooses how
     * strong and how large it is; the content is drawn as if it had its usual size.
     */
    public static void note(final GuiGraphics graphics, final int x, final int y, final int width, final int height, final int mark, final Runnable content) {
        final int opacity = ClientConfig.NOTE_OPACITY.get();
        final float size = Math.min(ClientConfig.NOTE_SIZE.get() / 100F, Math.min((graphics.guiWidth() - x - 2F) / width, (graphics.guiHeight() - y - 2F) / height));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(size, size, 1);
        graphics.pose().translate(-x, -y, 0);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, faded(0x29160A, opacity));
        // The edge can still be seen when the inside hardly can.
        final int edge = Math.min(100, opacity * 3 / 2);
        graphics.renderOutline(x, y, width, height, faded(BRASS, edge));
        graphics.fill(x + 1, y + 1, x + 3, y + height - 1, faded(mark, edge));
        content.run();
        graphics.pose().popPose();
    }

    private static int faded(final int color, final int percent) {
        return 255 * percent / 100 << 24 | color & 0xFFFFFF;
    }

    /** Text in ink, without a shadow. */
    static void ink(final GuiGraphics graphics, final Font font, final String text, final int x, final int y, final int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    static void ink(final GuiGraphics graphics, final Font font, final Component text, final int x, final int y, final int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    static void centered(final GuiGraphics graphics, final Font font, final Component text, final int x, final int y, final int color) {
        ink(graphics, font, text, x - font.width(text) / 2, y, color);
    }

    /** Text in ink, cut off with dots if it is too long. */
    static void text(final GuiGraphics graphics, final Font font, final Component text, final int x, final int y, final int width, final int color) {
        text(graphics, font, text, x, y, width, color, false);
    }

    /** The same on leather. */
    static void light(final GuiGraphics graphics, final Font font, final Component text, final int x, final int y, final int width, final int color) {
        text(graphics, font, text, x, y, width, color, true);
    }

    private static void text(final GuiGraphics graphics, final Font font, final Component text, final int x, final int y, final int width, final int color, final boolean shadow) {
        final String full = text.getString();
        final String shown = font.width(full) <= width ? full : font.plainSubstrByWidth(full, Math.max(0, width - font.width("..."))) + "...";
        graphics.drawString(font, shown, x, y, color, shadow);
    }

    static String number(final long value) {
        return NumberFormat.getIntegerInstance().format(value);
    }

    /** Draws a small picture made of characters: '#' in the colour given, anything else is left out. */
    static void glyph(final GuiGraphics graphics, final String[] rows, final int x, final int y, final int color) {
        for (int row = 0; row < rows.length; row++) {
            int start = -1;
            for (int column = 0; column <= rows[row].length(); column++) {
                final boolean filled = column < rows[row].length() && rows[row].charAt(column) == '#';
                if (filled && start < 0) {
                    start = column;
                } else if (!filled && start >= 0) {
                    graphics.fill(x + start, y + row, x + column, y + row + 1, color);
                    start = -1;
                }
            }
        }
    }

    static final String[] CHECK = {
            "........#",
            ".......##",
            "#.....##.",
            "##...##..",
            ".##.##...",
            "..###....",
            "...#....." };
    static final String[] CROSS = {
            "##...##",
            "###.###",
            ".#####.",
            "..###..",
            ".#####.",
            "###.###",
            "##...##" };
    static final String[] GEAR = {
            "...###...",
            ".#######.",
            ".##...##.",
            "##.....##",
            "##.....##",
            "##.....##",
            ".##...##.",
            ".#######.",
            "...###..." };
    static final String[] ARROW = {
            "....#...",
            "....##..",
            "#######.",
            "########",
            "#######.",
            "....##..",
            "....#..." };
    static final String[] EYE = {
            "..#####..",
            ".##...##.",
            "##..#..##",
            "#..###..#",
            "##..#..##",
            ".##...##.",
            "..#####.." };
    static final String[] LOCKED = {
            "..###..",
            ".#...#.",
            ".#...#.",
            "#######",
            "###.###",
            "###.###",
            "#######" };
    static final String[] UNLOCKED = {
            "..###..",
            ".#...#.",
            ".#.....",
            "#######",
            "###.###",
            "###.###",
            "#######" };
    static final String[] BAN = {
            "..#####..",
            ".##..###.",
            "##..##.##",
            "#..##...#",
            "##.#...##",
            ".###..##.",
            "..#####.." };
}
