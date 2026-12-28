package com.github.lunatrius.schematica.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;

import org.junit.jupiter.api.Test;

class MultiblockTagsTest {
    private static CompoundTag part(final BlockPos before, final BlockPos controller) {
        final CompoundTag tag = new CompoundTag();
        tag.put("LastKnownPos", NbtUtils.writeBlockPos(before));
        if (controller != null) {
            tag.put("Controller", NbtUtils.writeBlockPos(controller));
        }
        return tag;
    }

    @Test
    void partsFollowTheSchematic() {
        final BlockPos saved = new BlockPos(500, 70, -300);
        final CompoundTag leader = part(saved, null);
        leader.putInt("Height", 2);
        final BlockPos low = new BlockPos(1, 0, 1);
        final BlockPos high = low.above();
        final Map<BlockPos, CompoundTag> joined = MultiblockTags.join(Map.of(low, leader, high, part(saved.above(), saved)));

        final BlockPos origin = new BlockPos(10, 20, 30);
        final CompoundTag first = MultiblockTags.at(joined.get(low), low.offset(origin), origin);
        final CompoundTag second = MultiblockTags.at(joined.get(high), high.offset(origin), origin);
        assertFalse(first.contains("Controller"));
        assertEquals(2, first.getInt("Height"));
        assertEquals(low.offset(origin), NbtUtils.readBlockPos(second, "Controller").orElseThrow());
        assertFalse(second.contains("LastKnownPos"));
        assertEquals(21, second.getInt("y"));
    }

    @Test
    void theLowestCornerLeadsAfterTurning() {
        final BlockPos saved = new BlockPos(0, 0, 0);
        final CompoundTag leader = part(saved, null);
        leader.putInt("Length", 2);
        // The one that was in charge is now on the far side.
        final Map<BlockPos, CompoundTag> joined = MultiblockTags.join(Map.of(new BlockPos(5, 0, 0), leader, new BlockPos(4, 0, 0), part(saved.east(), saved)));
        assertEquals(2, joined.get(new BlockPos(4, 0, 0)).getInt("Length"));
        assertEquals(new BlockPos(4, 0, 0), NbtUtils.readBlockPos(joined.get(new BlockPos(5, 0, 0)), "Controller").orElseThrow());
    }

    @Test
    void othersAreLeftAlone() {
        final CompoundTag chest = new CompoundTag();
        chest.putString("id", "minecraft:chest");
        assertTrue(MultiblockTags.join(Map.of(BlockPos.ZERO, chest, BlockPos.ZERO.above(), part(new BlockPos(9, 9, 9), new BlockPos(1, 1, 1)))).isEmpty());
    }
}
