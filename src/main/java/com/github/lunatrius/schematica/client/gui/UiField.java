package com.github.lunatrius.schematica.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** A field to write in, of dark wood with an edge of brass. */
final class UiField extends EditBox {
    UiField(final Font font, final int x, final int y, final int width, final int height, final Component message) {
        super(font, x, y, width, height, message);
        setTextColor(Ui.LIGHT);
        setTextColorUneditable(Ui.LIGHT_FAINT);
    }

    /** Says no only while it is drawn, so that the grey box of the game is left out. */
    private boolean drawing;

    @Override
    public boolean isBordered() {
        return !this.drawing && super.isBordered();
    }

    @Override
    public int getInnerWidth() {
        return this.width - 8;
    }

    @Override
    public void renderWidget(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        if (isVisible()) {
            Ui.box(graphics, getX(), getY(), getWidth(), getHeight(), Ui.DARK, isFocused() ? Ui.ACCENT : Ui.BRASS);
        }
        this.drawing = true;
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        this.drawing = false;
    }
}
