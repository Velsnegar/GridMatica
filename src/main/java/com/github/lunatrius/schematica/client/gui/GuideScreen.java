package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.KeyBindings;
import com.github.lunatrius.schematica.station.StationContent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * An open book. At the left a picture and what the chapter is about, at the right what to do, step by step. The texts are
 * in the language files: title, intro, and as many numbered steps as there are.
 */
public final class GuideScreen extends Screen {
    static final int INK = 0xFF3B2A1A;
    static final int ACCENT = 0xFF2F62B5;
    /** Keys, buttons and slots. */
    private static final int MARKED = 0x1F3F7A;
    private static final int LEATHER = 0xFF6B3F20;
    private static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "textures/gui/guide/book.png");
    /** How far the cover sticks out around the pages. */
    private static final int COVER = 7;

    private static final int WIDTH = 316;
    private static final int HEIGHT = 212;
    private static final int TEXT_WIDTH = GuidePicture.WIDTH;
    private static final int LINE = 9;
    /** Below this the pages have only the buttons. */
    private static final int TEXT_BOTTOM = HEIGHT - 28;
    private static final int ROW = 14;
    private static final int ROWS = 11;

    private record Chapter(String name, GuidePicture picture, KeyMapping... keys) {
        String key(final String part) {
            return "schematica.guide." + this.name + "." + part;
        }

        Component text(final String part) {
            return mark(I18n.get(key(part), Arrays.stream(this.keys).map(key -> "«" + key.getTranslatedKeyMessage().getString() + "»").toArray()));
        }
    }

    /**
     * Makes what is between « and » stand out: a key, or what is written on a button or a slot. For those the text has the
     * name of their translation, so that both are always the same.
     */
    private static Component mark(final String text) {
        final MutableComponent result = Component.empty();
        int at = 0;
        for (int start = text.indexOf('«'); start >= 0; start = text.indexOf('«', at)) {
            final int end = text.indexOf('»', start);
            if (end < 0) {
                break;
            }
            final String marked = text.substring(start + 1, end);
            result.append(text.substring(at, start));
            result.append(Component.literal((I18n.exists(marked) ? I18n.get(marked) : marked).toUpperCase(Locale.ROOT)).withStyle(style -> style.withBold(true).withColor(MARKED)));
            at = end + 1;
        }
        return result.append(text.substring(at));
    }

    private static final List<Chapter> CHAPTERS = chapters();
    /** Where the player stopped reading. 0 is the list of chapters. */
    private static int page;

    private int left;
    private int top;

    public GuideScreen() {
        super(Component.translatable("item.schematica.guide_book"));
    }

    private static List<Chapter> chapters() {
        final List<Chapter> chapters = new ArrayList<>(List.of(
                new Chapter("what", GuidePicture.photo("printing")),
                new Chapter("words", GuidePicture.items(() -> List.of(Items.FILLED_MAP, StationContent.STATION_ITEM, StationContent.WAND))),
                new Chapter("wrench", GuidePicture.recipes("wrench")),
                new Chapter("select", GuidePicture.photo("select")),
                new Chapter("save", GuidePicture.button("schematica.gui.save"), KeyBindings.SAVE),
                new Chapter("load", GuidePicture.button("schematica.gui.load"), KeyBindings.LOAD),
                new Chapter("place", GuidePicture.photo("hologram")),
                new Chapter("station", GuidePicture.recipes("print_station")),
                new Chapter("cable", GuidePicture.recipes("print_cable")),
                new Chapter("chests", GuidePicture.photo("station")),
                new Chapter("fuel", GuidePicture.items(() -> List.of(Items.COAL, Items.CHARCOAL, Items.LAVA_BUCKET))),
                new Chapter("liquid", GuidePicture.recipes("liquid_plug")),
                new Chapter("print", GuidePicture.button("schematica.gui.startprint")),
                new Chapter("light", GuidePicture.lamps()),
                new Chapter("inway", GuidePicture.items(() -> List.of(Items.CHEST, Items.BARRIER))),
                new Chapter("upgrade", GuidePicture.recipes("speed_upgrade_1", "speed_upgrade_2", "speed_upgrade_3", "speed_upgrade_4", "speed_upgrade_5")),
                new Chapter("create", GuidePicture.recipes("rotation_hitch")),
                new Chapter("wand", GuidePicture.recipes("emerald_wand")),
                new Chapter("swap", GuidePicture.photo("wand"), KeyBindings.WAND_GROW, KeyBindings.WAND_SHRINK, KeyBindings.WAND_UNDO),
                new Chapter("care", GuidePicture.items(() -> List.of(StationContent.WAND, Items.OBSIDIAN, Items.DIAMOND_ORE))),
                new Chapter("help", GuidePicture.items(() -> List.of(StationContent.WRENCH, StationContent.CABLE_ITEM, Items.CHEST)))));
        if (!ModList.get().isLoaded("create")) {
            chapters.removeIf(chapter -> chapter.name.equals("create"));
        }
        return List.copyOf(chapters);
    }

    @Override
    protected void init() {
        this.left = (this.width - WIDTH) / 2;
        this.top = (this.height - HEIGHT) / 2;
        final int y = this.top + HEIGHT - 26;
        if (page > 0) {
            addRenderableWidget(new UiButton(this.left + 12, y, 60, 16, Component.translatable("schematica.guide.back"), () -> turnTo(page - 1)).fill(LEATHER));
            addRenderableWidget(new UiButton(this.left + 86, y, 60, 16, Component.translatable("schematica.guide.index"), () -> turnTo(0)).fill(LEATHER));
        }
        if (page < CHAPTERS.size()) {
            addRenderableWidget(new UiButton(this.left + WIDTH - 82, y, 70, 16,
                    Component.translatable(page == 0 ? "schematica.guide.start" : "schematica.guide.next"), () -> turnTo(page + 1)).fill(Ui.GO));
        }
    }

    private void turnTo(final int next) {
        final int target = Math.clamp(next, 0, CHAPTERS.size());
        if (target != page) {
            page = target;
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1));
            rebuildWidgets();
        }
    }

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        final int width = WIDTH + 2 * COVER;
        final int height = HEIGHT + 2 * COVER;
        graphics.blit(BOOK, this.left - COVER, this.top - COVER, 0, 0, width, height, width, height);
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (page == 0) {
            renderIndex(graphics, mouseX, mouseY);
            return;
        }
        final Chapter chapter = CHAPTERS.get(page - 1);
        final ItemStack hovered = layOut(graphics, chapter, mouseX, mouseY).hovered();
        final String number = page + " / " + CHAPTERS.size();
        graphics.drawString(this.font, number, this.left + WIDTH / 2 + 12, this.top + HEIGHT - 21, 0xFF7A6238, false);
        if (!hovered.isEmpty()) {
            graphics.renderTooltip(this.font, hovered, mouseX, mouseY);
        }
    }

    /** @param bottom of the longer page, seen from the top of the book */
    private record Drawn(ItemStack hovered, int bottom) {}

    private Drawn layOut(final GuiGraphics graphics, final Chapter chapter, final int mouseX, final int mouseY) {
        final int first = this.left + 12;
        int y = lines(graphics, chapter.text("title").copy().withStyle(ChatFormatting.BOLD), first, this.top + 10, TEXT_WIDTH, ACCENT);
        final ItemStack hovered = chapter.picture.draw(graphics, first, y + 4, mouseX, mouseY);
        final int leftBottom = lines(graphics, chapter.text("intro"), first, y + 4 + GuidePicture.HEIGHT + 6, TEXT_WIDTH, INK);

        final int second = this.left + WIDTH / 2 + 12;
        y = this.top + 10;
        for (int step = 1; I18n.exists(chapter.key(String.valueOf(step))); step++) {
            final String number = String.valueOf(step);
            graphics.fill(second, y, second + 13, y + 13, ACCENT);
            graphics.drawString(this.font, number, second + 7 - this.font.width(number) / 2, y + 3, 0xFFFFFFFF, false);
            y = Math.max(y + 13, lines(graphics, chapter.text(number), second + 18, y + 2, TEXT_WIDTH - 18, INK)) + 5;
        }
        return new Drawn(hovered, Math.max(leftBottom, y - 5) - this.top);
    }

    /** Returns where the text ends. */
    private int lines(final GuiGraphics graphics, final Component text, final int x, final int y, final int width, final int color) {
        int at = y;
        for (final FormattedCharSequence line : this.font.split(text, width)) {
            graphics.drawString(this.font, line, x, at, color, false);
            at += LINE;
        }
        return at;
    }

    private void renderIndex(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        graphics.drawString(this.font, this.title.copy().withStyle(ChatFormatting.BOLD), this.left + 12, this.top + 10, ACCENT, false);
        graphics.drawString(this.font, Component.translatable("schematica.guide.choose"), this.left + WIDTH / 2 + 12, this.top + 10, INK, false);
        final int hovered = chapterAt(mouseX, mouseY);
        for (int i = 0; i < CHAPTERS.size(); i++) {
            final int x = this.left + 12 + i / ROWS * (WIDTH / 2);
            final int y = this.top + 26 + i % ROWS * ROW;
            if (i == hovered) {
                graphics.fill(x - 2, y - 3, x + TEXT_WIDTH + 2, y + ROW - 3, 0x30805020);
            }
            final String number = String.valueOf(i + 1);
            graphics.drawString(this.font, number, x + 12 - this.font.width(number), y, ACCENT, false);
            final FormattedCharSequence title = this.font.split(CHAPTERS.get(i).text("title"), TEXT_WIDTH - 18).getFirst();
            graphics.drawString(this.font, title, x + 18, y, INK, false);
        }
    }

    private int chapterAt(final double mouseX, final double mouseY) {
        for (int i = 0; page == 0 && i < CHAPTERS.size(); i++) {
            final int x = this.left + 12 + i / ROWS * (WIDTH / 2);
            final int y = this.top + 23 + i % ROWS * ROW;
            if (mouseX >= x - 2 && mouseX < x + TEXT_WIDTH + 2 && mouseY >= y && mouseY < y + ROW) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        final int chapter = button == 0 ? chapterAt(mouseX, mouseY) : -1;
        if (chapter >= 0) {
            turnTo(chapter + 1);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY) {
        turnTo(page + (scrollY < 0 ? 1 : scrollY > 0 ? -1 : 0));
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_LEFT) {
            turnTo(page + (keyCode == GLFW.GLFW_KEY_RIGHT ? 1 : -1));
            return true;
        }
        if (this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
