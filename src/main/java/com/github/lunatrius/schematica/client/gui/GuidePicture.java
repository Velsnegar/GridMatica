package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.Schematica;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.ItemLike;

import java.util.List;
import java.util.function.Supplier;

/** What the guide shows on the left page, in an area of {@link #WIDTH} x {@link #HEIGHT}. */
interface GuidePicture {
    int WIDTH = 134;
    int HEIGHT = 84;

    /** Returns what is under the mouse, or an empty stack. */
    ItemStack draw(GuiGraphics graphics, int x, int y, int mouseX, int mouseY);

    /** A photo from the game, three times as large as it is shown. */
    static GuidePicture photo(final String name) {
        final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "textures/gui/guide/" + name + ".png");
        return (graphics, x, y, mouseX, mouseY) -> {
            graphics.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, GuideScreen.INK);
            graphics.blit(texture, x, y, WIDTH, HEIGHT, 0, 0, WIDTH * 3, HEIGHT * 3, WIDTH * 3, HEIGHT * 3);
            return ItemStack.EMPTY;
        };
    }

    /** Recipes in turn, as they are in this world: data packs can change them. */
    static GuidePicture recipes(final String... names) {
        return (graphics, x, y, mouseX, mouseY) -> {
            final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Schematica.MODID, names[turn(3000, names.length)]);
            final Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null || !(minecraft.level.getRecipeManager().byKey(id).map(holder -> holder.value()).orElse(null) instanceof CraftingRecipe recipe)) {
                return ItemStack.EMPTY;
            }
            final int columns = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            final List<Ingredient> ingredients = recipe.getIngredients();
            final int left = x + 14;
            final int top = y + (HEIGHT - 54) / 2;
            ItemStack hovered = ItemStack.EMPTY;
            for (int i = 0; i < 9; i++) {
                final int index = i / 3 * columns + i % 3;
                final ItemStack[] choices = i % 3 < columns && index < ingredients.size() ? ingredients.get(index).getItems() : new ItemStack[0];
                final ItemStack stack = choices.length == 0 ? ItemStack.EMPTY : choices[turn(1000, choices.length)];
                hovered = slot(graphics, stack, left + i % 3 * 18, top + i / 3 * 18, mouseX, mouseY, hovered);
            }
            Ui.glyph(graphics, Ui.ARROW, left + 63, top + 24, GuideScreen.INK);
            return slot(graphics, recipe.getResultItem(minecraft.level.registryAccess()), left + 80, top + 18, mouseX, mouseY, hovered);
        };
    }

    /** Large items next to each other. */
    static GuidePicture items(final Supplier<List<? extends ItemLike>> items) {
        return (graphics, x, y, mouseX, mouseY) -> {
            final List<ItemStack> stacks = items.get().stream().map(ItemStack::new).toList();
            final int step = Math.min(44, WIDTH / stacks.size());
            final int left = x + (WIDTH - step * stacks.size()) / 2 + (step - 32) / 2;
            final int top = y + (HEIGHT - 32) / 2;
            ItemStack hovered = ItemStack.EMPTY;
            for (int i = 0; i < stacks.size(); i++) {
                final int at = left + i * step;
                graphics.pose().pushPose();
                graphics.pose().translate(at, top, 0);
                graphics.pose().scale(2, 2, 1);
                graphics.renderItem(stacks.get(i), 0, 0);
                graphics.pose().popPose();
                if (isOver(at, top, 32, mouseX, mouseY)) {
                    hovered = stacks.get(i);
                }
            }
            return hovered;
        };
    }

    /** The button that the player has to look for, just as it is in the window. */
    static GuidePicture button(final String key) {
        return (graphics, x, y, mouseX, mouseY) -> {
            final Font font = Minecraft.getInstance().font;
            Ui.box(graphics, x + 12, y + 32, WIDTH - 24, 20, Ui.GO, Ui.EDGE);
            graphics.fill(x + 13, y + 33, x + WIDTH - 13, y + 34, 0x30FFE2B0);
            graphics.drawCenteredString(font, Component.translatable(key), x + WIDTH / 2, y + 38, 0xFF000000 | Ui.LIGHT);
            // Points at it from below, and moves a little.
            final int down = (int) (Util.getMillis() / 400 % 2);
            for (int i = 0; i < 6; i++) {
                graphics.fill(x + WIDTH / 2 - i - 1, y + 57 + i + down, x + WIDTH / 2 + i + 1, y + 58 + i + down, GuideScreen.ACCENT);
            }
            graphics.fill(x + WIDTH / 2 - 2, y + 63 + down, x + WIDTH / 2 + 2, y + 71 + down, GuideScreen.ACCENT);
            return ItemStack.EMPTY;
        };
    }

    /** The colours of the lamp, from top to bottom. Yellow and red blink. */
    static GuidePicture lamps() {
        final int[] colors = { 0x6EE59A, 0xFFD75E, 0xFF7B7B };
        return (graphics, x, y, mouseX, mouseY) -> {
            final int left = x + WIDTH / 2 - 14;
            Ui.box(graphics, left, y + 3, 28, 80, 0xFF2B303A, GuideScreen.INK);
            final int lit = turn(1200, colors.length);
            for (int i = 0; i < colors.length; i++) {
                final int color = 0xFF000000 | colors[i];
                Ui.box(graphics, left + 4, y + 6 + i * 25, 20, 23, i == lit && (i == 0 || turn(300, 2) == 0) ? color : (color & 0xFEFEFE) >> 1 | 0xFF000000, 0xFF15181E);
            }
            return ItemStack.EMPTY;
        };
    }

    private static int turn(final int millis, final int count) {
        return (int) (Util.getMillis() / millis % count);
    }

    private static boolean isOver(final int x, final int y, final int size, final int mouseX, final int mouseY) {
        return mouseX >= x && mouseY >= y && mouseX < x + size && mouseY < y + size;
    }

    private static ItemStack slot(final GuiGraphics graphics, final ItemStack stack, final int x, final int y, final int mouseX, final int mouseY, final ItemStack hovered) {
        Ui.box(graphics, x, y, 18, 18, 0xFFD9C8A0, 0xFF8A744C);
        graphics.renderItem(stack, x + 1, y + 1);
        graphics.renderItemDecorations(Minecraft.getInstance().font, stack, x + 1, y + 1);
        return isOver(x, y, 18, mouseX, mouseY) ? stack : hovered;
    }
}
