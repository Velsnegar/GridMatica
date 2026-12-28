package com.github.lunatrius.schematica.create;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.ModdedBlocks;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.simibubi.create.AllTags;
import com.simibubi.create.api.contraption.transformable.TransformableBlockEntity;
import com.simibubi.create.api.schematic.nbt.PartialSafeNBT;
import com.simibubi.create.api.schematic.nbt.SafeNbtWriterRegistry;
import com.simibubi.create.api.schematic.requirement.SchematicRequirementRegistries;
import com.simibubi.create.api.schematic.requirement.SpecialBlockEntityItemRequirement;
import com.simibubi.create.api.schematic.requirement.SpecialBlockItemRequirement;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltPart;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.content.logistics.filter.FilterItem;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.simibubi.create.foundation.utility.BlockHelper;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Asks Create what its schematicannon would do. Its addons answer the same way. */
final class CreateBlocks extends ModdedBlocks {
    @Override
    @Nullable
    public Map<Item, Integer> cost(final BlockState state) {
        try {
            final Map<Item, Integer> cost = new HashMap<>();
            final ItemRequirement needed = ofBlock(state, null);
            if (needed == null || !add(cost, needed)) {
                return null;
            }
            // Some only know what they need when they see what is in them. That is their own item at least.
            return cost.isEmpty() && !isBelt(state) ? null : Map.copyOf(cost);
        } catch (final RuntimeException e) {
            Schematica.LOGGER.debug("Cannot tell what {} needs", state, e);
            return null;
        }
    }

    @Nullable
    private static ItemRequirement ofBlock(final BlockState state, @Nullable final BlockEntity blockEntity) {
        final SchematicRequirementRegistries.BlockRequirement registered = SchematicRequirementRegistries.BLOCKS.get(state.getBlock());
        if (registered != null) {
            return registered.getRequiredItems(state, blockEntity);
        }
        return state.getBlock() instanceof SpecialBlockItemRequirement block ? block.getRequiredItems(state, blockEntity) : null;
    }

    private static ItemRequirement ofBlockEntity(final BlockState state, final BlockEntity blockEntity) {
        final SchematicRequirementRegistries.BlockEntityRequirement registered = SchematicRequirementRegistries.BLOCK_ENTITIES.get(blockEntity.getType());
        if (registered != null) {
            return registered.getRequiredItems(blockEntity, state);
        }
        return blockEntity instanceof SpecialBlockEntityItemRequirement special ? special.getRequiredItems(state) : ItemRequirement.NONE;
    }

    /** Returns false if no plain items can pay for it. */
    private static boolean add(final Map<Item, Integer> cost, final ItemRequirement needed) {
        if (needed.isInvalid()) {
            return false;
        }
        for (final ItemRequirement.StackRequirement entry : needed.getRequiredItems()) {
            if (entry instanceof ItemRequirement.StrictNbtStackRequirement && !entry.stack.getComponentsPatch().isEmpty()) {
                return false;
            }
            if (!entry.stack.isEmpty()) {
                cost.merge(entry.stack.getItem(), entry.stack.getCount(), Integer::sum);
            }
        }
        return true;
    }

    @Override
    @Nullable
    public Settings settings(final ServerLevel level, final BlockPos pos, final BlockState state, final CompoundTag original) {
        if (!(state.getBlock() instanceof EntityBlock block)) {
            return Settings.NONE;
        }
        final BlockEntity blockEntity = block.newBlockEntity(pos, state);
        if (blockEntity == null || !(blockEntity instanceof PartialSafeNBT) && SafeNbtWriterRegistry.REGISTRY.get(blockEntity.getType()) == null
                && !AllTags.AllBlockTags.SAFE_NBT.matches(state)) {
            return null;
        }
        blockEntity.loadWithComponents(original.copy(), level.registryAccess());
        blockEntity.setLevel(level);
        final CompoundTag safe = BlockHelper.prepareBlockEntityData(level, state, blockEntity);
        if (safe == null) {
            return Settings.NONE;
        }
        cleanFilters(safe);
        if (blockEntity instanceof KineticBlockEntity) {
            // Which wheels turned it belongs to the place it came from. Here it finds out by itself.
            List.of("Speed", "NeedsSpeedUpdate", "Source", "Network").forEach(safe::remove);
        }

        if (state.getBlock() instanceof FluidTankBlock) {
            // Only one part of a tank tells about its windows, and it may not be the one that decides here.
            safe.putBoolean("Window", state.getValue(FluidTankBlock.SHAPE) != FluidTankBlock.Shape.PLAIN);
        }

        // What it costs is asked of a block that has only that in it.
        final BlockEntity result = block.newBlockEntity(pos, state);
        result.loadWithComponents(safe.copy(), level.registryAccess());
        result.setLevel(level);
        final Map<Item, Integer> cost = new HashMap<>();
        final ItemRequirement ofBlock = ofBlock(state, result);
        if (ofBlock == null) {
            cost.putAll(PrintRules.cost(state));
        } else if (!add(cost, ofBlock)) {
            return Settings.NONE;
        }
        if (!add(cost, ofBlockEntity(state, result))) {
            return Settings.NONE;
        }
        if (cost.isEmpty()) {
            // A factory gauge without a gauge in it still drops one.
            cost.putAll(PrintRules.cost(state));
        }
        // Create forgets some of the filters, those in a brass tunnel for example.
        final Map<Item, Integer> filters = new HashMap<>();
        countFilters(safe, filters);
        filters.forEach((item, count) -> cost.merge(item, count, Math::max));
        return new Settings(safe, Map.copyOf(cost));
    }

    private static void countFilters(final Tag tag, final Map<Item, Integer> filters) {
        if (tag instanceof ListTag list) {
            list.forEach(entry -> countFilters(entry, filters));
        } else if (tag instanceof CompoundTag compound) {
            final ResourceLocation id = ResourceLocation.tryParse(compound.getString("id"));
            if (id != null && BuiltInRegistries.ITEM.get(id) instanceof FilterItem item) {
                // What is written in a filter are only pictures of items.
                filters.merge(item, Math.max(1, compound.getInt("count")), Integer::sum);
                return;
            }
            compound.getAllKeys().forEach(key -> countFilters(compound.get(key), filters));
        }
    }

    /** A filter drops when its block is broken, so it must not have anything that Create does not write into one. */
    private static void cleanFilters(final Tag tag) {
        if (tag instanceof ListTag list) {
            list.forEach(CreateBlocks::cleanFilters);
        } else if (tag instanceof CompoundTag compound) {
            if (compound.get("components") instanceof CompoundTag components) {
                final ResourceLocation id = ResourceLocation.tryParse(compound.getString("id"));
                if (id != null && BuiltInRegistries.ITEM.get(id) instanceof FilterItem) {
                    List.copyOf(components.getAllKeys()).stream().filter(key -> !key.startsWith("create:")).forEach(components::remove);
                }
            }
            compound.getAllKeys().forEach(key -> cleanFilters(compound.get(key)));
        }
    }

    @Override
    public void load(final BlockEntity blockEntity, final CompoundTag settings) {
        // As Create does after placing a block.
        if (blockEntity instanceof KineticBlockEntity kinetic) {
            kinetic.warnOfMovement();
        }
        if (blockEntity instanceof IMultiBlockEntityContainer part) {
            // Tanks and vaults: how they join depends on what is beside them here, so they look for that again.
            if (!part.isController()) {
                settings.put("Controller", NbtUtils.writeBlockPos(part.getController()));
            }
            settings.putInt("Size", part.getWidth());
            settings.putInt("Height", part.getHeight());
            settings.putInt("Length", part.getHeight());
            settings.putBoolean("Uninitialized", true);
        }
        super.load(blockEntity, settings);
    }

    @Override
    public CompoundTag turned(final BlockState state, final CompoundTag tag, final Rotation rotation, final Mirror mirror, final HolderLookup.Provider registries) {
        if (!(state.getBlock() instanceof EntityBlock block)) {
            return tag;
        }
        try {
            final BlockEntity blockEntity = block.newBlockEntity(BlockEntity.getPosFromTag(tag), state);
            if (!(blockEntity instanceof TransformableBlockEntity transformable)) {
                return tag;
            }
            blockEntity.loadWithComponents(tag.copy(), registries);
            transformable.transform(blockEntity, new StructureTransform(BlockPos.ZERO, Direction.Axis.Y, rotation, mirror));
            // Only on top, because without a world a block may not know everything that it saves.
            return tag.copy().merge(blockEntity.saveWithoutMetadata(registries));
        } catch (final RuntimeException e) {
            Schematica.LOGGER.warn("Cannot turn what is in {}", state, e);
            return tag;
        }
    }

    // Belts

    @Override
    public boolean isBelt(final BlockState state) {
        return state.getBlock() instanceof BeltBlock;
    }

    @Override
    public boolean isBeltStart(final BlockState state) {
        return state.getValue(BeltBlock.PART) == BeltPart.START;
    }

    @Override
    public boolean isBeltEnd(final BlockState state) {
        return state.getValue(BeltBlock.PART) == BeltPart.END;
    }

    @Override
    @Nullable
    public BlockPos nextOfBelt(final BlockState state, final BlockPos pos, final boolean forward) {
        return BeltBlock.nextSegmentPosition(state, pos, forward);
    }

    @Override
    public int maxBeltLength() {
        return AllConfigs.server().kinetics.maxBeltLength.get();
    }

    @Override
    public boolean isShaftOf(final BlockState belt, final BlockState current) {
        return belt.getValue(BeltBlock.PART) != BeltPart.MIDDLE && ShaftBlock.isShaft(current)
                && current.getValue(ShaftBlock.AXIS) == ((BeltBlock) belt.getBlock()).getRotationAxis(belt);
    }

    @Override
    public Item shaft() {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(CreateSupport.CREATE, "shaft"));
    }

    @Override
    public BlockState bareBelt(final BlockState belt) {
        return belt.setValue(BeltBlock.CASING, false);
    }

    @Override
    public void finishBelt(final ServerLevel level, final BlockPos pos, final BlockState belt, @Nullable final CompoundTag original) {
        if (belt.getValue(BeltBlock.PART) == BeltPart.START) {
            // Create would do this in the next tick. Until then the parts do not belong together, and a wheel that
            // starts to turn in between can break them.
            BeltBlock.initBelt(level, pos);
        }
        if (!(level.getBlockEntity(pos) instanceof BeltBlockEntity blockEntity)) {
            return;
        }
        if (belt.getValue(BeltBlock.CASING)) {
            final boolean brass = original != null && original.getString("Casing").equals(BeltBlockEntity.CasingType.BRASS.name());
            blockEntity.setCasingType(brass ? BeltBlockEntity.CasingType.BRASS : BeltBlockEntity.CasingType.ANDESITE);
        }
    }
}
