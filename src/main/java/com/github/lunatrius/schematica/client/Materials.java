package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** The items a schematic needs, how far the player is with them, and the player's own marks. */
public final class Materials implements MaterialView {
    public enum Mark {
        /** Not shown in the list, but still needed. */
        HIDDEN,
        /** Not placed by the printer and not needed. */
        IGNORED,
        /** Collected, because the player says so. */
        CHECKED
    }

    /** The marks by name, because another version of the mod may know others. */
    private static final JsonStore<TreeMap<String, TreeSet<String>>> STORE = new JsonStore<>(
            FMLPaths.CONFIGDIR.get().resolve("schematica-materials.json"), new TypeToken<>() {});

    /** By file, because all of its holograms share them. */
    private static final Map<String, EnumMap<Mark, TreeSet<String>>> MARKS = new ConcurrentHashMap<>();

    private final String name;
    private final Map<Item, Integer> required = new HashMap<>();
    private Map<Item, Integer> placed = new HashMap<>();
    /** The next results, while they are being counted. */
    @Nullable
    private Map<BlockState, int[]> counting;
    /** Whether the second block does for the first one. */
    private final Map<BlockState, Map<BlockState, Boolean>> same = new IdentityHashMap<>();
    /** What the player has, as of that tick. */
    private final Map<Item, Integer> carried = new HashMap<>();
    private int carriedAt = -1;
    private int column;
    private final EnumMap<Mark, TreeSet<String>> marks;
    /** To know where to look for what is placed. */
    @Nullable
    private final Placement placement;

    Materials(final String name, final Placement placement, final Schematic schematic) {
        this(name, placement, count(schematic));
    }

    Materials(final String name, final Map<Item, Integer> items) {
        this(name, null, items);
    }

    private Materials(final String name, @Nullable final Placement placement, final Map<Item, Integer> items) {
        this.name = name;
        this.placement = placement;
        this.marks = MARKS.computeIfAbsent(name, Materials::readMarks);
        update(items);
    }

    /** All holograms of the same file, on any thread, including those that are being loaded. */
    private static EnumMap<Mark, TreeSet<String>> readMarks(final String name) {
        final EnumMap<Mark, TreeSet<String>> marks = new EnumMap<>(Mark.class);
        final Map<String, TreeSet<String>> saved = STORE.read().get(name);
        for (final Mark mark : Mark.values()) {
            final TreeSet<String> items = saved == null ? null : saved.get(mark.name());
            marks.put(mark, items == null ? new TreeSet<>() : items);
        }
        return marks;
    }

    /** All that are in the world together. */
    public static MaterialView sum() {
        return new MaterialSum();
    }

    /** On any thread. */
    static Map<Item, Integer> count(final Schematic schematic) {
        final Map<Item, Integer> items = new HashMap<>();
        schematic.countStates().forEach((state, amount) -> PrintRules.materials(state).forEach((item, count) -> items.merge(item, count * amount, Integer::sum)));
        return items;
    }

    /** For a schematic whose blocks were exchanged. */
    void update(final Map<Item, Integer> items) {
        this.required.clear();
        this.required.putAll(items);
        this.placed = new HashMap<>();
        this.counting = null;
    }

    @Override
    public Set<Item> getItems() {
        return this.required.keySet();
    }

    @Override
    public int getRequired(final Item item) {
        return this.required.getOrDefault(item, 0);
    }

    @Override
    public int getPlaced(final Item item) {
        return this.placed.getOrDefault(item, 0);
    }

    @Override
    public int getAvailable(final Item item) {
        final Player player = Minecraft.getInstance().player;
        if (this.carriedAt != player.tickCount) {
            // Once for all items, because a list of hundreds asks for each one several times.
            this.carriedAt = player.tickCount;
            this.carried.clear();
            for (final ItemStack stack : player.getInventory().items) {
                if (isUsable(stack, stack.getItem())) {
                    this.carried.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
        }
        return this.carried.getOrDefault(item, 0) + Supplies.count(item);
    }

    public static int countInInventory(final Player player, final Item item) {
        int count = 0;
        for (final ItemStack stack : player.getInventory().items) {
            if (isUsable(stack, item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Named, filled or enchanted items are not building material. */
    public static boolean isUsable(final ItemStack stack, final Item item) {
        return stack.is(item) && stack.getComponentsPatch().isEmpty();
    }

    @Override
    public void startCounting() {
        this.counting = new IdentityHashMap<>();
        this.column = 0;
    }

    private static boolean isPlaced(final BlockState expected, final BlockState actual) {
        if (expected.getBlock() instanceof LiquidBlock) {
            return actual.getFluidState().isSource() && actual.getFluidState().is(expected.getFluidState().getType());
        }
        return expected == actual || PrintRules.distance(PrintRules.target(expected), actual) == 0;
    }

    @Override
    public boolean isCounting() {
        return this.counting != null;
    }

    @Override
    public boolean continueCounting(final long nanos) {
        if (this.counting == null) {
            return false;
        }
        if (this.placement == null || !this.placement.isHere()) {
            this.counting = null; // the last results are still the best guess
            return false;
        }
        final long deadline = System.nanoTime() + nanos;
        final Level level = Minecraft.getInstance().level;
        final Schematic schematic = this.placement.getSchematic();
        final BlockPos origin = this.placement.getOrigin();
        final int width = schematic.getWidth();
        final BlockPos.MutableBlockPos local = new BlockPos.MutableBlockPos();
        final BlockPos.MutableBlockPos world = new BlockPos.MutableBlockPos();
        for (; this.column < width * schematic.getLength(); this.column++) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            local.set(this.column % width, 0, this.column / width);
            world.setWithOffset(local, origin);
            if (!Chunks.isLoaded(level, world.getX() >> 4, world.getZ() >> 4)) {
                continue; // too far away to know
            }
            final LevelChunk chunk = level.getChunk(world.getX() >> 4, world.getZ() >> 4);
            for (int y = 0; y < schematic.getHeight(); y++) {
                final BlockState expected = schematic.getBlockState(local.setY(y));
                if (expected.isAir()) {
                    continue;
                }
                final BlockState actual = chunk.getBlockState(world.setY(origin.getY() + y));
                if (actual.isAir()) {
                    continue;
                }
                // The same few pairs come again and again.
                if (this.same.computeIfAbsent(expected, key -> new IdentityHashMap<>()).computeIfAbsent(actual, key -> isPlaced(expected, key))) {
                    this.counting.computeIfAbsent(expected, key -> new int[1])[0]++;
                }
            }
        }
        final Map<Item, Integer> items = new HashMap<>();
        this.counting.forEach((state, amount) -> PrintRules.materials(state).forEach((item, count) -> items.merge(item, count * amount[0], Integer::sum)));
        this.placed = items;
        this.counting = null;
        return true;
    }

    @Override
    public boolean has(final Mark mark, final Item item) {
        return this.marks.get(mark).contains(BuiltInRegistries.ITEM.getKey(item).toString());
    }

    @Override
    public void toggle(final Mark mark, final Item item) {
        final String id = BuiltInRegistries.ITEM.getKey(item).toString();
        if (!this.marks.get(mark).remove(id)) {
            this.marks.get(mark).add(id);
        }
        STORE.change(all -> {
            final TreeMap<String, TreeSet<String>> saved = all.get(this.name) == null ? new TreeMap<>() : all.get(this.name);
            this.marks.forEach((key, items) -> saved.put(key.name(), items));
            all.put(this.name, saved);
        });
    }
}
