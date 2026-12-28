package com.github.lunatrius.schematica.wand;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.BlockSwaps;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.station.StationRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Which blocks the wand exchanges, and what becomes of them. */
public final class WandRules {
    /** Lets data packs protect more blocks. */
    private static final TagKey<Block> PROTECTED = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "wand_cannot_replace"));
    /** Never given back, not even with silk touch. */
    private static final TagKey<Block> LOST = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "wand_destroys"));
    /** For ores of mods that forgot the tag. */
    private static final Pattern ORE = Pattern.compile("(.*[_/])?ore");
    /** Set by redstone. The block finds out by itself after it is placed. */
    private static final Set<String> SIGNALS = Set.of("powered", "power", "triggered", "extended", "lit", "enabled");
    /** Something in the block that its item does not give back. */
    private static final Set<String> FILLINGS = Set.of("bites", "charges", "honey_level");
    private static final List<Direction> SIDES = List.of(Direction.values());

    private WandRules() {}

    /** Whether the block has an item of its own that places nothing but this one block. */
    public static boolean canChoose(final Block block) {
        final Item item = block.asItem();
        return item != Items.AIR && Block.byItem(item) == block && isPlain(block.defaultBlockState())
                && PrintRules.cost(block.defaultBlockState()).containsKey(item); // not farmland, which costs dirt
    }

    private static boolean isPlain(final BlockState state) {
        final Map<Item, Integer> cost = PrintRules.cost(state);
        return !(state.getBlock() instanceof LiquidBlock) && !isDouble(state) && !cost.isEmpty() && state.getBlock().asItem() != Items.AIR
                // Nobody would get the bucket back that powder snow comes in.
                && cost.keySet().stream().allMatch(item -> StationRules.remainder(item).isEmpty());
    }

    private static boolean isDouble(final BlockState state) {
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART);
    }

    /** Never doors and beds, bedrock, or anything that holds items or liquids. */
    public static boolean canReplace(final Level level, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        return isPlain(state) && !state.is(PROTECTED) && state.getDestroySpeed(level, pos) >= 0
                && !state.getOptionalValue(BlockStateProperties.EXTENDED).orElse(false) && !isFilled(state) && !isStorage(level, pos, state);
    }

    /** Whether the block is gone for good when it is exchanged: all ores. */
    public static boolean isLost(final BlockState state) {
        return state.is(LOST) || isOreName(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
    }

    static boolean isOreName(final String path) {
        return ORE.matcher(path).matches();
    }

    /** What the block drops with the enchantments of the wand, whatever tool it may need otherwise. */
    static List<ItemStack> drops(final ServerPlayer player, final BlockPos pos, final BlockState state, final ItemStack wand) {
        return isLost(state) ? List.of() : dropsWith(player, pos, state, wand);
    }

    private static List<ItemStack> dropsWith(final ServerPlayer player, final BlockPos pos, final BlockState state, final ItemStack tool) {
        final List<ItemStack> drops = new ArrayList<>();
        for (final ItemStack stack : Block.getDrops(state, player.serverLevel(), pos, player.serverLevel().getBlockEntity(pos), player, tool)) {
            final ItemStack same = drops.stream().filter(other -> ItemStack.isSameItemSameComponents(other, stack)).findFirst().orElse(null);
            if (same != null) {
                same.grow(stack.getCount());
            } else if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
        return drops;
    }

    /** Whether there is any way to get something out of the block, unlike budding amethyst. Only the server knows. */
    static boolean isCollectable(final ServerPlayer player, final BlockPos pos, final BlockState state) {
        final ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE);
        pickaxe.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        // Some drops come only now and then.
        for (int i = 0; i < 8; i++) {
            if (!dropsWith(player, pos, state, i % 2 == 0 ? pickaxe : new ItemStack(Items.SHEARS)).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    static boolean isFilled(final BlockState state) {
        for (final Property<?> property : state.getProperties()) {
            if (property instanceof IntegerProperty number && state.getValue(number) > 0
                    && (FILLINGS.contains(property.getName()) || property == ComposterBlock.LEVEL && state.getBlock() instanceof ComposterBlock)) {
                return true;
            }
        }
        return state.getOptionalValue(BlockStateProperties.HAS_BOOK).orElse(false) || state.getOptionalValue(BlockStateProperties.HAS_RECORD).orElse(false);
    }

    /** Whether the block can hold items or liquids, even if it is empty now. */
    private static boolean isStorage(final Level level, final BlockPos pos, final BlockState state) {
        final BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof Container || blockEntity instanceof Clearable || blockEntity instanceof MenuProvider) {
            return true;
        }
        for (int i = -1; i < SIDES.size(); i++) {
            final Direction side = i < 0 ? null : SIDES.get(i);
            if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, blockEntity, side) != null
                    || level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, blockEntity, side) != null) {
                return true;
            }
        }
        return blockEntity != null && isHolding(level, blockEntity);
    }

    /** Whether there is something in the block right now. Only for blocks the wand itself has placed. */
    static boolean isInUse(final Level level, final BlockPos pos, final BlockState state) {
        if (isFilled(state)) {
            return true;
        }
        final BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof Container container && !container.isEmpty()) {
            return true;
        }
        for (int i = -1; i < SIDES.size(); i++) {
            final Direction side = i < 0 ? null : SIDES.get(i);
            final IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, blockEntity, side);
            for (int slot = 0; items != null && slot < items.getSlots(); slot++) {
                if (!items.getStackInSlot(slot).isEmpty()) {
                    return true;
                }
            }
            final IFluidHandler fluids = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, blockEntity, side);
            for (int tank = 0; fluids != null && tank < fluids.getTanks(); tank++) {
                if (!fluids.getFluidInTank(tank).isEmpty()) {
                    return true;
                }
            }
        }
        return blockEntity != null && isHolding(level, blockEntity);
    }

    /** Looks at what the block would save, for those that tell nobody: bees, the block a copycat shows, loot not yet found. */
    private static boolean isHolding(final Level level, final BlockEntity blockEntity) {
        try {
            return holdsSomething(blockEntity.saveWithoutMetadata(level.registryAccess()));
        } catch (final RuntimeException e) {
            return true; // better not to touch it
        }
    }

    static boolean holdsSomething(final Tag tag) {
        if (tag instanceof ListTag list) {
            return list.stream().anyMatch(WandRules::holdsSomething);
        }
        if (!(tag instanceof CompoundTag compound)) {
            return false;
        }
        // An item, a liquid or an entity has the name of what it is.
        final String id = compound.getString("id");
        return !id.isEmpty() && !id.equals("minecraft:air") && !id.equals("minecraft:empty") || compound.contains("LootTable", Tag.TAG_STRING)
                || compound.getAllKeys().stream().anyMatch(key -> holdsSomething(compound.get(key)));
    }

    /** What the block becomes at this place, or null if the new one cannot be there. */
    @Nullable
    public static BlockState result(final Level level, final BlockPos pos, final BlockState current, final Block target) {
        if (current.is(target) || current.getBlock().asItem() == target.asItem()) {
            return null;
        }
        for (final Block block : variants(current, target)) {
            final BlockState state = Block.updateFromNeighbourShapes(convert(current, block), level, pos);
            if (state.is(block) && state.canSurvive(level, pos)) {
                return state;
            }
        }
        return null;
    }

    /** A torch may have to become the one for walls. */
    private static List<Block> variants(final BlockState current, final Block target) {
        final Item item = target.asItem();
        if (!(item instanceof StandingAndWallBlockItem)) {
            return List.of(target);
        }
        final List<Block> blocks = new ArrayList<>(BuiltInRegistries.BLOCK.stream().filter(block -> block.asItem() == item).toList());
        final Set<String> names = names(current);
        blocks.sort(Comparator.comparingInt(block -> {
            final Set<String> own = names(block.defaultBlockState());
            final int same = (int) own.stream().filter(names::contains).count();
            return own.size() + names.size() - 2 * same;
        }));
        return blocks;
    }

    private static Set<String> names(final BlockState state) {
        final Set<String> names = new HashSet<>();
        state.getProperties().forEach(property -> names.add(property.getName()));
        return names;
    }

    static BlockState convert(final BlockState current, final Block target) {
        BlockState state = StationRules.withoutExtras(BlockSwaps.convert(current, target));
        final BlockState fresh = target.defaultBlockState();
        final boolean candles = current.getBlock() instanceof CandleBlock && target instanceof CandleBlock;
        for (final Property<?> property : fresh.getProperties()) {
            if (SIGNALS.contains(property.getName()) && !candles && (property instanceof BooleanProperty || property instanceof IntegerProperty)) {
                state = copy(fresh, state, property);
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState copy(final BlockState from, final BlockState to, final Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    /** The blocks of the same kind that touch each other, in the plane of the face, the nearest first. */
    public static List<BlockPos> area(final Level level, final BlockPos middle, final Direction face, final int size) {
        final BlockPos center = middle.immutable();
        final Block block = level.getBlockState(center).getBlock();
        final int reach = size / 2;
        final List<BlockPos> found = new ArrayList<>();
        final Set<BlockPos> seen = new HashSet<>(Set.of(center));
        final ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(center));
        while (!next.isEmpty()) {
            final BlockPos pos = next.poll();
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(block)) {
                continue;
            }
            found.add(pos);
            for (final Direction side : SIDES) {
                final BlockPos beside = pos.relative(side);
                final BlockPos way = beside.subtract(center);
                if (side.getAxis() != face.getAxis() && Math.max(Math.abs(way.getX()), Math.max(Math.abs(way.getY()), Math.abs(way.getZ()))) <= reach
                        && seen.add(beside)) {
                    next.add(beside);
                }
            }
        }
        return found;
    }
}
