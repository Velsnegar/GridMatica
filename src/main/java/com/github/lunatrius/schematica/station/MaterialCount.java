package com.github.lunatrius.schematica.station;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Counts, a little each tick, what a print still needs: everything that is not in the world yet, also what was skipped. */
final class MaterialCount {
    private static final long NANOS_PER_TICK = 1_000_000;

    private final PrintJob job;

    /** Rails are in the order twice. */
    private final IntSet rails = new IntOpenHashSet();
    private Map<Item, Integer> result = Map.of();
    private Map<Item, Integer> counting = new HashMap<>();
    private int next;

    MaterialCount(final PrintJob job) {
        this.job = job;
    }

    boolean isFor(final PrintJob other) {
        return this.job == other;
    }

    /** As of the last complete count. */
    Map<Item, Integer> get() {
        return this.result;
    }

    void proceed(final ServerLevel level) {
        final long deadline = System.nanoTime() + NANOS_PER_TICK;
        while (this.next < this.job.order.length && System.nanoTime() < deadline) {
            count(level, this.job.order[this.next++]);
        }
        if (this.next >= this.job.order.length) {
            this.result = this.counting;
            this.counting = new HashMap<>();
            this.rails.clear();
            this.next = 0;
        }
    }

    private void count(final ServerLevel level, final int index) {
        final BlockState state = this.job.target(this.job.data.getBlockState(index));
        final BlockPos local = this.job.data.position(index);
        final Map<Item, Integer> cost;
        if (Belts.isBelt(state)) {
            final List<BlockPos> belt = Belts.from(this.job.data, local);
            if (belt == null || belt.stream().allMatch(part -> StationRules.isDone(expected(part), current(level, part)))) {
                return;
            }
            cost = Belts.cost(belt, this::expected, part -> current(level, part));
        } else {
            final BlockState current = current(level, local);
            if (StationRules.isDone(state, current) || state.getBlock() instanceof BaseRailBlock && !this.rails.add(index)) {
                return;
            }
            cost = Drops.atLeast(level, state, StationRules.cost(state, current, this.job.settings(level, index)));
        }
        cost.forEach((item, count) -> this.counting.merge(item, count, Integer::sum));
    }

    private BlockState expected(final BlockPos local) {
        return this.job.target(this.job.data.getBlockState(local));
    }

    private BlockState current(final ServerLevel level, final BlockPos local) {
        final BlockPos pos = local.offset(this.job.origin);
        return level.isLoaded(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
    }
}
