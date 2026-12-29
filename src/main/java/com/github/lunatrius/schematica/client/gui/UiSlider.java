package com.github.lunatrius.schematica.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

/** A setting in percent, in steps of five. */
class UiSlider extends AbstractSliderButton {
    private static final int STEP = 5;

    private final String key;
    private final int least;
    private final int most;
    private final ModConfigSpec.IntValue setting;

    UiSlider(final int x, final int y, final int width, final String key, final int least, final int most, final ModConfigSpec.IntValue setting) {
        super(x, y, width, 18, CommonComponents.EMPTY, 0);
        this.key = key;
        this.least = least;
        this.most = most;
        this.setting = setting;
        refresh();
    }

    /** Shows what the setting is now. */
    void refresh() {
        this.value = (double) (this.setting.get() - this.least) / (this.most - this.least);
        updateMessage();
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.translatable(this.key, this.setting.get()));
    }

    @Override
    protected void applyValue() {
        final int percent = STEP * (int) Math.round((this.least + this.value * (this.most - this.least)) / STEP);
        if (percent != this.setting.get()) {
            this.setting.set(percent);
        }
    }

    @Override
    public void renderWidget(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        final boolean lit = isHoveredOrFocused();
        final int handle = getX() + 1 + (int) (this.value * (getWidth() - 8));
        Ui.box(graphics, getX(), getY(), getWidth(), getHeight(), Ui.DARK, lit ? Ui.ACCENT : Ui.LINE);
        graphics.fill(getX() + 1, getY() + 1, handle, getBottom() - 1, Ui.BUTTON);
        Ui.box(graphics, handle, getY() + 1, 6, getHeight() - 2, lit ? 0xFF000000 | Ui.LIGHT_GOLD : Ui.ACCENT, Ui.EDGE);
        renderScrollingString(graphics, Minecraft.getInstance().font, 3, 0xFF000000 | Ui.LIGHT);
    }
}
