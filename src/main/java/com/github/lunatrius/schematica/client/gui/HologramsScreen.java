package com.github.lunatrius.schematica.client.gui;

import java.util.List;

import com.github.lunatrius.schematica.client.ClientSchematic;
import com.github.lunatrius.schematica.client.Placement;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** All schematics that are placed in the world. The other tabs and the tool belong to the one chosen here. */
public class HologramsScreen extends ModScreen {
    private static final int LINE = 26;

    private HologramList list;
    private EditBox name;
    private UiButton duplicate;
    private UiButton remove;
    /** To notice those that are still being loaded. */
    private List<Placement> shown = List.of();

    public HologramsScreen() {
        super(Tab.HOLOGRAMS);
    }

    @Override
    void initContent() {
        final double scroll = this.list == null ? 0 : this.list.getScrollAmount();
        this.list = addRenderableWidget(new HologramList(this.x, this.y + 12, this.w, this.h - 12 - 44));
        this.name = addRenderableWidget(new EditBox(this.font, this.x + 40, bottom() - 40, this.w - 40, 16, Component.translatable("schematica.gui.hologramname")));
        this.name.setMaxLength(Placement.MAX_NAME);
        this.name.setResponder(text -> {
            if (this.placement != null && !text.equals(this.placement.getName())) {
                this.placement.rename(text);
            }
        });
        final int width = (this.w - 2 * GAP) / 3;
        addRenderableWidget(new UiButton(this.x, bottom() - 20, width, 20, Component.translatable("schematica.gui.hologramadd"),
                () -> this.minecraft.setScreen(Tab.LOAD.open())).fill(Ui.GO));
        this.duplicate = addRenderableWidget(new UiButton(this.x + width + GAP, bottom() - 20, width, 20, Component.translatable("schematica.gui.hologramcopy"),
                () -> ClientSchematic.duplicate(this.placement)).tooltip(Component.translatable("schematica.gui.hologramcopy.tooltip")));
        this.remove = addRenderableWidget(new UiButton(this.x + this.w - width, bottom() - 20, width, 20, Component.translatable("schematica.gui.unload"),
                () -> ClientSchematic.remove(this.placement)).fill(Ui.STOP));
        fill();
        this.list.setScrollAmount(scroll);
    }

    private void fill() {
        this.shown = List.copyOf(ClientSchematic.all());
        this.list.fill();
        choose(ClientSchematic.get());
    }

    private void choose(final Placement chosen) {
        this.placement = chosen;
        this.name.setValue(chosen == null ? "" : chosen.getName());
        this.name.moveCursorToStart(false);
        this.name.setEditable(chosen != null);
        updateButtons();
    }

    private void updateButtons() {
        this.duplicate.active = this.placement != null;
        this.remove.active = this.placement != null && !this.placement.isLocked();
    }

    @Override
    public void tick() {
        if (!this.shown.equals(ClientSchematic.all()) || this.placement != ClientSchematic.get()) {
            fill();
        }
    }

    @Override
    void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        final Component title = ClientSchematic.isRestoring() ? Component.translatable("schematica.gui.hologramsloading")
                : Component.translatable("schematica.gui.holograms", this.shown.size());
        Ui.text(graphics, this.font, title, this.x, this.y, this.w, Ui.DIM);
        label(graphics, Component.translatable("schematica.gui.hologramname"), this.x, bottom() - 36, Ui.DIM);
        if (this.shown.isEmpty() && !ClientSchematic.isRestoring()) {
            graphics.drawCenteredString(this.font, Component.translatable("schematica.gui.hologramsempty"), this.x + this.w / 2, this.y + this.h / 2 - 16, Ui.DIM);
        }
    }

    private final class HologramList extends UiList<HologramEntry> {
        HologramList(final int x, final int y, final int width, final int height) {
            super(x, y, width, height, LINE);
        }

        void fill() {
            replaceEntries(ClientSchematic.all().stream().map(HologramEntry::new).toList());
            clampScrollAmount();
        }
    }

    private final class HologramEntry extends ContainerObjectSelectionList.Entry<HologramEntry> {
        private final Placement target;
        private final UiButton select;
        private final UiButton visible;
        private final UiButton locked;

        HologramEntry(final Placement target) {
            this.target = target;
            this.select = new UiButton(0, 0, 100, LINE - 3, Component.literal(target.getName()), () -> {
                ClientSchematic.select(target);
                choose(target);
            }) {
                @Override
                protected void renderWidget(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
                    final boolean active = ClientSchematic.get() == target;
                    if (active || isHoveredOrFocused()) {
                        Ui.box(graphics, getX(), getY(), getWidth(), getHeight(), active ? 0xFF2A5B8F : Ui.BUTTON, active ? Ui.ACCENT : Ui.LINE);
                    }
                    final var font = HologramsScreen.this.font;
                    Ui.text(graphics, font, Component.literal(target.getName()), getX() + 4, getY() + 3, getWidth() - 8, target.isHere() ? Ui.TEXT : Ui.FAINT);
                    final Component place = target.isHere() || target.getDimension() == null ? Component.literal(target.getOrigin().toShortString())
                            : Component.literal(target.getOrigin().toShortString() + "  " + target.getDimension().location().getPath());
                    Ui.text(graphics, font, place, getX() + 4, getY() + 13, getWidth() - 8, active ? 0xB9CDE6 : Ui.DIM);
                }
            };
            this.visible = new UiButton(0, 0, 18, 18, CommonComponents.EMPTY, () -> {
                target.toggleVisible();
                update();
            });
            this.locked = new UiButton(0, 0, 18, 18, CommonComponents.EMPTY, () -> {
                target.toggleLocked();
                update();
                updateButtons();
            });
            update();
        }

        private void update() {
            showEye(this.visible, this.target);
            showLock(this.locked, this.target);
        }

        @Override
        public void render(final GuiGraphics graphics, final int index, final int top, final int left, final int width, final int height,
                final int mouseX, final int mouseY, final boolean hovering, final float partialTick) {
            this.select.setPosition(left, top - 1);
            this.select.setWidth(width - 42);
            this.select.render(graphics, mouseX, mouseY, partialTick);
            this.visible.setPosition(left + width - 39, top + 2);
            this.visible.render(graphics, mouseX, mouseY, partialTick);
            this.locked.setPosition(left + width - 19, top + 2);
            this.locked.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.select, this.visible, this.locked);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.select, this.visible, this.locked);
        }
    }

    static void showEye(final UiButton button, final Placement placement) {
        final Component text = Component.translatable(placement.isVisible() ? "schematica.gui.hidepreview" : "schematica.gui.showpreview");
        button.setMessage(text);
        button.glyph(Ui.EYE, placement.isVisible() ? Ui.TEXT : Ui.FAINT).tooltip(text);
    }

    static void showLock(final UiButton button, final Placement placement) {
        final Component text = Component.translatable(placement.isLocked() ? "schematica.gui.unlock" : "schematica.gui.lock");
        button.setMessage(text);
        button.glyph(placement.isLocked() ? Ui.LOCKED : Ui.UNLOCKED, placement.isLocked() ? Ui.YELLOW : Ui.FAINT).tooltip(text);
    }
}
