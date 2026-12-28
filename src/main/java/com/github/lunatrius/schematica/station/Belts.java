package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.schematic.ModdedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Belts are placed whole, as with the item: one connector and a shaft for each pulley. */
final class Belts {
    private Belts() {}

    static boolean isBelt(final BlockState state) {
        return ModdedBlocks.instance.isBelt(state);
    }

    /** All places of the belt that starts there, or null if it does not start there or a part of it is missing. */
    @Nullable
    static List<BlockPos> from(final PrintData data, final BlockPos start) {
        final ModdedBlocks blocks = ModdedBlocks.instance;
        final BlockState first = data.getBlockState(start);
        if (!blocks.isBelt(first) || !blocks.isBeltStart(first)) {
            return null;
        }
        final List<BlockPos> places = new ArrayList<>();
        // The length is limited, as it is for players.
        for (BlockPos pos = start; pos != null && places.size() < blocks.maxBeltLength(); ) {
            final BlockState state = data.getBlockState(pos);
            if (!state.is(first.getBlock()) || !places.isEmpty() && (blocks.isBeltStart(state) || !places.getLast().equals(blocks.nextOfBelt(state, pos, false)))) {
                return null;
            }
            places.add(pos);
            if (blocks.isBeltEnd(state)) {
                return places.size() < 2 ? null : places;
            }
            pos = blocks.nextOfBelt(state, pos, true);
        }
        return null;
    }

    /** Whether this place is one of a complete belt that starts somewhere else. */
    static boolean comesWithOther(final PrintData data, final BlockPos place) {
        final ModdedBlocks blocks = ModdedBlocks.instance;
        BlockPos pos = place;
        for (int i = 0; i < blocks.maxBeltLength() && pos != null; i++) {
            final BlockState state = data.getBlockState(pos);
            if (!blocks.isBelt(state)) {
                return false;
            }
            if (blocks.isBeltStart(state)) {
                final List<BlockPos> belt = i == 0 ? null : from(data, pos);
                return belt != null && belt.contains(place);
            }
            pos = blocks.nextOfBelt(state, pos, false);
        }
        return false;
    }

    /** Shafts that are already there are used. */
    static Map<Item, Integer> cost(final List<BlockPos> belt, final Function<BlockPos, BlockState> expected, final Function<BlockPos, BlockState> current) {
        final Map<Item, Integer> cost = new HashMap<>();
        for (final BlockPos pos : belt) {
            final BlockState state = expected.apply(pos);
            final BlockState now = current.apply(pos);
            StationRules.cost(state, now, null).forEach((item, count) -> cost.merge(item, count, Integer::sum));
            if (ModdedBlocks.instance.isShaftOf(state, now)) {
                cost.computeIfPresent(ModdedBlocks.instance.shaft(), (item, count) -> count == 1 ? null : count - 1);
            }
        }
        return cost;
    }
}
