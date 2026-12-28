package com.github.lunatrius.schematica.client;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.item.Item;

/** All holograms together. What one of them ignores is not counted for that one. */
final class MaterialSum implements MaterialView {
    /** No file is called like that. */
    private static final String NAME = "*";

    private final Materials own = new Materials(NAME, Map.of());

    private static List<Materials> parts() {
        return ClientSchematic.all().stream().map(Placement::getMaterials).toList();
    }

    private static List<Materials> partsWith(final Item item) {
        return parts().stream().filter(part -> part.getRequired(item) > 0).toList();
    }

    private static List<Materials> counted(final Item item) {
        final List<Materials> all = partsWith(item);
        final List<Materials> needed = all.stream().filter(part -> !part.has(Materials.Mark.IGNORED, item)).toList();
        return needed.isEmpty() ? all : needed;
    }

    @Override
    public Set<Item> getItems() {
        final Set<Item> items = new HashSet<>();
        parts().forEach(part -> items.addAll(part.getItems()));
        return items;
    }

    @Override
    public int getRequired(final Item item) {
        return counted(item).stream().mapToInt(part -> part.getRequired(item)).sum();
    }

    @Override
    public int getPlaced(final Item item) {
        return counted(item).stream().mapToInt(part -> part.getPlaced(item)).sum();
    }

    @Override
    public int getAvailable(final Item item) {
        return this.own.getAvailable(item);
    }

    @Override
    public boolean has(final Materials.Mark mark, final Item item) {
        return mark == Materials.Mark.IGNORED ? partsWith(item).stream().allMatch(part -> part.has(mark, item)) : this.own.has(mark, item);
    }

    @Override
    public void toggle(final Materials.Mark mark, final Item item) {
        if (mark != Materials.Mark.IGNORED) {
            this.own.toggle(mark, item);
            return;
        }
        final boolean before = has(mark, item);
        for (final Materials part : partsWith(item)) {
            // Copies of the same file share their marks.
            if (part.has(mark, item) == before) {
                part.toggle(mark, item);
            }
        }
    }

    @Override
    public void startCounting() {
        parts().forEach(Materials::startCounting);
    }

    @Override
    public boolean isCounting() {
        return parts().stream().anyMatch(Materials::isCounting);
    }

    @Override
    public boolean continueCounting(final long nanos) {
        final long deadline = System.nanoTime() + nanos;
        boolean completed = false;
        for (final Materials part : parts()) {
            completed |= part.continueCounting(deadline - System.nanoTime());
        }
        return completed;
    }
}
