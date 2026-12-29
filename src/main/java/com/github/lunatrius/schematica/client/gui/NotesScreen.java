package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.client.ToolHandler;
import com.github.lunatrius.schematica.config.ClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** How strong and how large the notes in the world are. One of them is shown where it always is, and changes at once. */
public class NotesScreen extends Screen {
    private static final int WIDTH = 236;
    private static final int HEIGHT = 92;

    private final Screen parent;
    private int left;
    private int top;

    NotesScreen(final Screen parent) {
        super(Component.translatable("schematica.gui.notes"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.left = (this.width - WIDTH) / 2;
        this.top = this.height - HEIGHT - 6;
        final int x = this.left + 10;
        final int inner = WIDTH - 20;
        final List<UiSlider> sliders = List.of(
                addRenderableWidget(new UiSlider(x, this.top + 22, inner, "schematica.gui.notes.opacity", 0, 100, ClientConfig.NOTE_OPACITY)),
                addRenderableWidget(new UiSlider(x, this.top + 43, inner, "schematica.gui.notes.size", 50, 150, ClientConfig.NOTE_SIZE)));
        final int half = (inner - 4) / 2;
        addRenderableWidget(new UiButton(x, this.top + 65, half, 18, Component.translatable("schematica.gui.notes.reset"), () -> {
            ClientConfig.NOTE_OPACITY.set(ClientConfig.NOTE_OPACITY.getDefault());
            ClientConfig.NOTE_SIZE.set(ClientConfig.NOTE_SIZE.getDefault());
            sliders.forEach(UiSlider::refresh);
        }));
        addRenderableWidget(new UiButton(x + inner - half, this.top + 65, half, 18, Component.translatable("gui.done"), this::onClose).fill(Ui.GO));
    }

    /** The world stays sharp, because the note has to be judged in front of it. */
    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        ToolHandler.renderNote(graphics);
        Ui.cover(graphics, this.left, this.top, WIDTH, HEIGHT);
        Ui.paper(graphics, this.left + ModScreen.PAGE, this.top + 17, WIDTH - 2 * ModScreen.PAGE, HEIGHT - 17 - ModScreen.PAGE);
        Ui.light(graphics, this.font, this.title, this.left + 9, this.top + 6, WIDTH - 18, Ui.LIGHT_GOLD);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void removed() {
        ClientConfig.NOTE_OPACITY.save();
        ClientConfig.NOTE_SIZE.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
