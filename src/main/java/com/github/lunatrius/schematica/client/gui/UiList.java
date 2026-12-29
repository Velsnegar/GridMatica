package com.github.lunatrius.schematica.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.util.Mth;

/** A list inside the panel instead of across the whole screen. */
abstract class UiList<E extends ContainerObjectSelectionList.Entry<E>> extends ContainerObjectSelectionList<E> {
    UiList(final int x, final int y, final int width, final int height, final int itemHeight) {
        super(Minecraft.getInstance(), width, height, y, itemHeight);
        setX(x);
    }

    @Override
    public int getRowWidth() {
        return this.width - 14;
    }

    @Override
    public int getRowLeft() {
        return getX() + 3;
    }

    @Override
    protected int getScrollbarPosition() {
        return getRight() - 7;
    }

    /** Draws the bar of the mod over that of the game. It has the same place and size. */
    @Override
    public void renderWidget(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        if (this.visible && scrollbarVisible()) {
            final int left = getScrollbarPosition();
            final int size = Mth.clamp(this.height * this.height / getMaxPosition(), 32, this.height - 8);
            final int top = Math.max(getY(), (int) getScrollAmount() * (this.height - size) / getMaxScroll() + getY());
            graphics.fill(left, getY() + 1, left + 6, getBottom() - 1, Ui.LINE);
            Ui.box(graphics, left, top, 6, size, Ui.BUTTON, Ui.EDGE);
            graphics.fill(left + 1, top + 1, left + 2, top + size - 1, Ui.ACCENT);
        }
    }

    @Override
    protected void renderListBackground(final GuiGraphics graphics) {
        Ui.box(graphics, getX(), getY(), getWidth(), getHeight(), Ui.INSET, Ui.LINE);
    }

    @Override
    protected void enableScissor(final GuiGraphics graphics) {
        graphics.enableScissor(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1);
    }

    @Override
    protected void renderListSeparators(final GuiGraphics graphics) {}
}
