package com.github.lunatrius.schematica.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

/** A tick box with its text. */
class ToggleRow extends UiButton {
    static final int HEIGHT = 13;

    ToggleRow(final int x, final int y, final int width, final Component text, final BooleanSupplier on, final Runnable toggle) {
        super(x, y, width, HEIGHT, text, toggle);
        selectedIf(on);
    }

    @Override
    protected void renderWidget(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        final boolean lit = this.active && isHoveredOrFocused();
        Ui.box(graphics, getX(), getY() + 1, 11, 11, isSelected() ? Ui.BUTTON_CHOSEN : Ui.INSET, lit ? Ui.ACCENT : isSelected() ? Ui.EDGE : Ui.LINE);
        if (isSelected()) {
            Ui.glyph(graphics, Ui.CHECK, getX() + 1, getY() + 3, 0xFFFFFFFF);
        }
        Ui.text(graphics, Minecraft.getInstance().font, getMessage(), getX() + 16, getY() + 3, getWidth() - 16, !this.active ? Ui.FAINT : lit ? Ui.BLUE : Ui.TEXT);
    }
}
