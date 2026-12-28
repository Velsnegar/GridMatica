package com.github.lunatrius.schematica.client;

import java.util.Set;

import net.minecraft.world.item.Item;

/** What one hologram needs, or all of them together. */
public interface MaterialView {
    Set<Item> getItems();

    int getRequired(Item item);

    /** As of the last complete count. */
    int getPlaced(Item item);

    /** In the inventory and in the supply chests. */
    int getAvailable(Item item);

    default int getMissing(final Item item) {
        return Math.max(0, getRequired(item) - getPlaced(item) - getAvailable(item));
    }

    boolean has(Materials.Mark mark, Item item);

    void toggle(Materials.Mark mark, Item item);

    /** Begins to look for what is already placed. The last results stay until the new ones are complete. */
    void startCounting();

    boolean isCounting();

    /** Looks at every block, so it stops when the time is up. Returns true when it completed the results. */
    boolean continueCounting(long nanos);
}
