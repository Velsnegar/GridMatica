package com.github.lunatrius.schematica.client.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

/**
 * Tanks and vaults of several blocks remember which of them is in charge by its place in the world they were saved in.
 * This finds the parts of each one again, wherever the schematic is and however it was turned.
 */
final class MultiblockTags {
    private static final String CONTROLLER = "Controller";
    private static final String LAST_POS = "LastKnownPos";

    private MultiblockTags() {}

    /** The corrected data of the blocks that belong to one, with places inside the schematic. */
    static Map<BlockPos, CompoundTag> join(final Map<BlockPos, CompoundTag> blockEntities) {
        final Map<BlockPos, List<BlockPos>> parts = new HashMap<>();
        final Map<BlockPos, CompoundTag> leaders = new HashMap<>();
        blockEntities.forEach((pos, tag) -> {
            final BlockPos before = NbtUtils.readBlockPos(tag, LAST_POS).orElse(null);
            if (before != null) {
                final BlockPos leader = NbtUtils.readBlockPos(tag, CONTROLLER).orElse(before);
                parts.computeIfAbsent(leader, key -> new ArrayList<>()).add(pos);
                if (leader.equals(before)) {
                    leaders.put(leader, tag);
                }
            }
        });
        final Map<BlockPos, CompoundTag> joined = new HashMap<>();
        parts.forEach((leader, positions) -> {
            final CompoundTag data = leaders.get(leader);
            if (data == null || positions.size() == 1) {
                return; // the one in charge was left out, or it is alone anyway
            }
            // Always the lowest corner, which may be another block after turning.
            final BlockPos corner = positions.stream().min(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ)).orElseThrow();
            for (final BlockPos pos : positions) {
                final CompoundTag tag = pos.equals(corner) ? data.copy() : blockEntities.get(pos).copy();
                tag.remove(LAST_POS);
                tag.remove(CONTROLLER);
                if (!pos.equals(corner)) {
                    tag.put(CONTROLLER, NbtUtils.writeBlockPos(corner));
                    tag.putBoolean(LAST_POS, true); // marks what still has to be moved
                }
                joined.put(pos, tag);
            }
        });
        return joined;
    }

    /** For a block entity of the schematic when the schematic is placed there. */
    static CompoundTag at(final CompoundTag tag, final BlockPos pos, final BlockPos origin) {
        final CompoundTag moved = tag.copy();
        moved.putInt("x", pos.getX());
        moved.putInt("y", pos.getY());
        moved.putInt("z", pos.getZ());
        if (tag.contains(LAST_POS, Tag.TAG_BYTE)) {
            moved.remove(LAST_POS);
            NbtUtils.readBlockPos(tag, CONTROLLER).ifPresent(corner -> moved.put(CONTROLLER, NbtUtils.writeBlockPos(corner.offset(origin))));
        }
        return moved;
    }
}
