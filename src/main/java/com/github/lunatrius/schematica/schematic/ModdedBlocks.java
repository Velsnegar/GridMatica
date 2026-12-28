package com.github.lunatrius.schematica.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.Map;

/** What only another mod can tell about its blocks. This one knows nothing; with Create there is one that does. */
public class ModdedBlocks {
    public static ModdedBlocks instance = new ModdedBlocks();

    /**
     * What may be copied into a block.
     *
     * @param tag nothing that somebody could take out again without having paid for it, or null for nothing at all
     * @param cost all items of the block together with what is in the tag, or null if that is only the block
     */
    public record Settings(@Nullable CompoundTag tag, @Nullable Map<Item, Integer> cost) {
        public static final Settings NONE = new Settings(null, null);
    }

    /** The items for that state, or null if there is nothing special about it. */
    @Nullable
    public Map<Item, Integer> cost(final BlockState state) {
        return null;
    }

    /** @return null if the mod of that block does not say what is safe to copy */
    @Nullable
    public Settings settings(final ServerLevel level, final BlockPos pos, final BlockState state, final CompoundTag original) {
        return null;
    }

    public void load(final BlockEntity blockEntity, final CompoundTag settings) {
        blockEntity.loadWithComponents(settings, blockEntity.getLevel().registryAccess());
    }

    /** The data of a block that was turned or mirrored together with everything around it. */
    public CompoundTag turned(final BlockState state, final CompoundTag tag, final Rotation rotation, final Mirror mirror, final HolderLookup.Provider registries) {
        return tag;
    }

    // Belts: several blocks that one item places at once, from one shaft to another

    public boolean isBelt(final BlockState state) {
        return false;
    }

    public boolean isBeltStart(final BlockState state) {
        return false;
    }

    public boolean isBeltEnd(final BlockState state) {
        return false;
    }

    /** Where the belt goes on, or null at its end. */
    @Nullable
    public BlockPos nextOfBelt(final BlockState state, final BlockPos pos, final boolean forward) {
        return null;
    }

    public int maxBeltLength() {
        return 0;
    }

    /** Whether the belt can be put around the shaft that is there. */
    public boolean isShaftOf(final BlockState belt, final BlockState current) {
        return false;
    }

    /** What a shaft costs, which the belt does not need where there is one. */
    public Item shaft() {
        throw new UnsupportedOperationException();
    }

    /** The belt as the item makes it. */
    public BlockState bareBelt(final BlockState belt) {
        return belt;
    }

    /** Adds what players put onto a belt without using it up: the casing. */
    public void finishBelt(final ServerLevel level, final BlockPos pos, final BlockState belt, @Nullable final CompoundTag original) {}
}
