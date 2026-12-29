package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.PrintRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Some blocks of other mods hold several items at once: a railing for each side, a staircase with railings. Only what they
 * give when they are broken tells, and nobody may get more out of a block than was paid for it. Only for the server's thread.
 */
public final class Drops {
    private static final int TRIES = 3;
    private static final Map<BlockState, Map<Item, Integer>> KNOWN = new IdentityHashMap<>();

    private Drops() {}

    /** The cost, but at least as much as the block gives back. What was in the cost stays first. */
    public static Map<Item, Integer> atLeast(final ServerLevel level, final BlockState state, final Map<Item, Integer> cost) {
        final Map<Item, Integer> drops = cost.isEmpty() ? Map.of() : KNOWN.computeIfAbsent(state, key -> of(level, key));
        if (drops.entrySet().stream().allMatch(drop -> cost.getOrDefault(drop.getKey(), 0) >= drop.getValue())) {
            return cost;
        }
        final Map<Item, Integer> result = new LinkedHashMap<>(cost);
        drops.forEach((item, count) -> result.merge(item, count, Math::max));
        return result;
    }

    static void forget() {
        KNOWN.clear();
    }

    /** Nothing for blocks that turn into something else, such as ores. */
    private static Map<Item, Integer> of(final ServerLevel level, final BlockState state) {
        if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) {
            return Map.of();
        }
        try {
            final ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
            tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
            final BlockEntity blockEntity = state.getBlock() instanceof EntityBlock block ? block.newBlockEntity(BlockPos.ZERO, state) : null;
            if (blockEntity != null) {
                blockEntity.setLevel(level);
            }
            Map<Item, Integer> least = null;
            // What comes only now and then does not count.
            for (int i = 0; i < TRIES; i++) {
                final Map<Item, Integer> drops = new HashMap<>();
                for (final ItemStack stack : Block.getDrops(state, level, BlockPos.ZERO, blockEntity, null, tool)) {
                    if (!stack.isEmpty()) {
                        drops.merge(stack.getItem(), stack.getCount(), Integer::sum);
                    }
                }
                if (least != null) {
                    final Map<Item, Integer> before = least;
                    drops.replaceAll((item, count) -> Math.min(count, before.getOrDefault(item, 0)));
                    drops.values().removeIf(count -> count == 0);
                }
                least = drops;
            }
            return least.keySet().containsAll(PrintRules.cost(state).keySet()) ? Map.copyOf(least) : Map.of();
        } catch (final RuntimeException | LinkageError e) {
            Schematica.LOGGER.debug("Cannot tell what {} drops", state, e); // it needs its real place to tell
            return Map.of();
        }
    }
}
