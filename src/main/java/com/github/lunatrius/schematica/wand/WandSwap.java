package com.github.lunatrius.schematica.wand;

import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.station.Drops;
import com.github.lunatrius.schematica.station.StationContent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Exchanges blocks and takes that back, always on the server. */
public final class WandSwap {
    private static final Map<UUID, Undo> LAST = new HashMap<>();

    /**
     * @param after what the wand left there
     * @param item what to place to have the block again that was there
     * @param dropped what the player got for that block, which can be nothing
     * @param paid what the player gave for the block that is there now
     * @param sign the text, if it was a sign
     */
    private record Change(BlockPos pos, BlockState before, BlockState after, ItemStack item, List<ItemStack> dropped, List<ItemStack> paid, @Nullable CompoundTag sign) {}

    private record Undo(ResourceKey<Level> dimension, List<Change> changes) {}

    private WandSwap() {}

    public static void clear() {
        LAST.clear();
    }

    static void tell(final ServerPlayer player, final Component message) {
        player.displayClientMessage(message, true);
    }

    private static void tell(final ServerPlayer player, final ChatFormatting color, final String key, final Object... args) {
        tell(player, Component.translatable("schematica.wand." + key, args).withStyle(color));
    }

    /** @param center a block within reach of the player that can be replaced */
    static void swap(final ServerPlayer player, final ItemStack wand, final BlockPos center, final Direction face) {
        final ServerLevel level = player.serverLevel();
        final Block target = WandItem.getBlock(wand);
        if (target == Blocks.AIR) {
            tell(player, ChatFormatting.RED, "none");
            return;
        }
        if (level.getBlockState(center).getBlock().asItem() == target.asItem()) {
            final Undo last = LAST.get(player.getUUID());
            // Not while the button is still held down after an exchange.
            if (last == null || last.changes.stream().noneMatch(change -> change.pos.equals(center))) {
                tell(player, ChatFormatting.YELLOW, "same");
            }
            return;
        }
        final boolean free = player.hasInfiniteMaterials();
        final List<Change> changes = new ArrayList<>();
        final Map<BlockState, Boolean> collectable = new IdentityHashMap<>();
        boolean refused = !mayUse(player, target);
        boolean missing = false;
        boolean impossible = false;
        float hardest = 0;
        for (final BlockPos pos : refused ? List.<BlockPos>of() : WandRules.area(level, center, face, WandItem.getSize(wand, player))) {
            final BlockState before = level.getBlockState(pos);
            final BlockState after = WandRules.canReplace(level, pos) ? WandRules.result(level, pos, before, target) : null;
            if (after != null && !collectable.computeIfAbsent(before, state -> WandRules.isCollectable(player, pos, state))) {
                impossible = true;
                continue;
            }
            if (after == null || !level.isUnobstructed(after, pos, CollisionContext.empty())) {
                continue;
            }
            if (!mayChange(player, level, pos, before)) {
                refused = true;
                continue;
            }
            final BlockEntity blockEntity = level.getBlockEntity(pos);
            final ItemStack original = items(level, before).getFirst();
            if (blockEntity != null) {
                original.applyComponents(blockEntity.collectComponents());
            }
            final float hardness = before.getDestroySpeed(level, pos);
            final List<ItemStack> dropped = free ? List.of() : WandRules.drops(player, pos, before, wand);
            final CompoundTag sign = blockEntity instanceof SignBlockEntity ? blockEntity.saveWithoutMetadata(level.registryAccess()) : null;
            final List<ItemStack> placed = items(level, after);
            if (!free && !take(player, placed)) {
                missing = true;
                continue;
            }
            if (!exchange(player, level, pos, before, after, placed.getFirst(), null)) {
                refused = true;
                if (!free) {
                    placed.forEach(stack -> give(player, stack.copy()));
                }
                continue;
            }
            changes.add(new Change(pos, before, after, original, dropped, free ? List.of() : placed, sign));
            hardest = Math.max(hardest, hardness);
            if (!free) {
                dropped.forEach(stack -> Block.popResourceFromFace(level, pos, face, stack.copy()));
                if (ServerConfig.wandDurability() > 0) {
                    wand.hurtAndBreak(ServerConfig.wandWear(hardness), player, EquipmentSlot.MAINHAND);
                }
                if (wand.isEmpty()) {
                    break;
                }
            }
        }

        if (!changes.isEmpty()) {
            LAST.put(player.getUUID(), new Undo(level.dimension(), changes.stream().map(change -> withFinalState(level, change)).toList()));
            effects(level, center, changes.getFirst());
            if (!free && ServerConfig.wandDelay(hardest) > 0) {
                player.getCooldowns().addCooldown(StationContent.WAND.get(), ServerConfig.wandDelay(hardest));
            }
        }
        if (missing) {
            tell(player, ChatFormatting.YELLOW, changes.isEmpty() ? "noitems" : "someitems", changes.size(), target.getName());
        } else if (changes.isEmpty()) {
            tell(player, ChatFormatting.RED, refused ? "protected" : impossible ? "impossible" : "cannot");
        } else {
            tell(player, ChatFormatting.GREEN, "done", changes.size());
        }
    }

    /** Neighbours that were exchanged later can have changed it, as with fences. */
    private static Change withFinalState(final Level level, final Change change) {
        final BlockState now = level.getBlockState(change.pos);
        return now.is(change.after.getBlock()) ? new Change(change.pos, change.before, now, change.item, change.dropped, change.paid, change.sign) : change;
    }

    /** Takes back what the player exchanged last. What cannot be taken back yet can be tried again. */
    static void undo(final ServerPlayer player) {
        final ServerLevel level = player.serverLevel();
        final Undo last = LAST.get(player.getUUID());
        if (last == null) {
            tell(player, ChatFormatting.YELLOW, "undo.nothing");
            return;
        }
        if (last.dimension != level.dimension()) {
            tell(player, ChatFormatting.RED, "undo.dimension");
            return;
        }
        final boolean free = player.hasInfiniteMaterials();
        final List<Change> left = new ArrayList<>();
        int done = 0;
        int changed = 0;
        boolean missing = false;
        for (final Change change : last.changes) {
            final BlockPos pos = change.pos;
            if (!level.isLoaded(pos)) {
                left.add(change);
                continue;
            }
            final BlockState now = level.getBlockState(pos);
            if (!isUntouched(change, now) || WandRules.isInUse(level, pos, now)) {
                changed++;
                continue;
            }
            final BlockState before = Block.updateFromNeighbourShapes(change.before, level, pos);
            if (!before.is(change.before.getBlock()) || !before.canSurvive(level, pos) || !level.isUnobstructed(before, pos, CollisionContext.empty())
                    || !mayUse(player, before.getBlock()) || !mayChange(player, level, pos, now)) {
                left.add(change);
                continue;
            }
            if (!free && !take(player, change.dropped)) {
                missing = true;
                left.add(change);
                continue;
            }
            if (!exchange(player, level, pos, now, before, change.item, change.sign)) {
                if (!free) {
                    change.dropped.forEach(stack -> give(player, stack.copy()));
                }
                left.add(change);
                continue;
            }
            if (!free) {
                change.paid.forEach(stack -> give(player, stack.copy()));
            }
            if (done++ == 0) {
                effects(level, pos, new Change(pos, now, before, ItemStack.EMPTY, List.of(), List.of(), null));
            }
        }
        if (left.isEmpty()) {
            LAST.remove(player.getUUID());
        } else {
            LAST.put(player.getUUID(), new Undo(last.dimension, List.copyOf(left)));
        }
        if (missing) {
            tell(player, ChatFormatting.YELLOW, "undo.items", done, left.size());
        } else if (!left.isEmpty()) {
            tell(player, ChatFormatting.YELLOW, "undo.left", done, left.size());
        } else if (changed > 0) {
            tell(player, ChatFormatting.YELLOW, "undo.changed", done, changed);
        } else {
            tell(player, ChatFormatting.GREEN, "undo.done", done);
        }
    }

    /** What the game itself changes, such as growth or a signal, does not count. */
    private static boolean isUntouched(final Change change, final BlockState now) {
        return PrintRules.distance(change.after, now) == 0 && PrintRules.cost(change.after).equals(PrintRules.cost(now));
    }

    /** Command blocks and the like are only for operators, as by hand. */
    private static boolean mayUse(final ServerPlayer player, final Block block) {
        return player.mayBuild() && (!(block instanceof GameMasterBlock) || player.canUseGameMasterBlocks());
    }

    private static boolean mayChange(final ServerPlayer player, final ServerLevel level, final BlockPos pos, final BlockState state) {
        return mayUse(player, state.getBlock()) && level.mayInteract(player, pos) && !level.getServer().isUnderSpawnProtection(level, pos, player);
    }

    /** Breaks one block and places the other as the player. Other mods can refuse either; then everything is as before. */
    private static boolean exchange(final ServerPlayer player, final ServerLevel level, final BlockPos pos, final BlockState before, final BlockState after,
            final ItemStack item, @Nullable final CompoundTag sign) {
        if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, before, player)).isCanceled() || level.getBlockState(pos) != before) {
            return false;
        }
        // As when an item places a block: neighbours hear of it only once nobody objects.
        final List<BlockSnapshot> snapshots;
        level.captureBlockSnapshots = true;
        try {
            level.setBlock(pos, after, Block.UPDATE_ALL);
        } finally {
            level.captureBlockSnapshots = false;
            snapshots = List.copyOf(level.capturedBlockSnapshots);
            level.capturedBlockSnapshots.clear();
        }
        if (snapshots.isEmpty()) {
            return false;
        }
        if (EventHooks.onBlockPlace(player, snapshots.getFirst(), Direction.UP)) {
            level.restoringBlockSnapshots = true;
            try {
                for (int i = snapshots.size() - 1; i >= 0; i--) {
                    snapshots.get(i).restore(snapshots.get(i).getFlags() | Block.UPDATE_CLIENTS);
                }
            } finally {
                level.restoringBlockSnapshots = false;
            }
            return false;
        }
        for (final BlockSnapshot snapshot : snapshots) {
            final BlockState now = level.getBlockState(snapshot.getPos());
            now.onPlace(level, snapshot.getPos(), snapshot.getState(), false);
            level.markAndNotifyBlock(snapshot.getPos(), level.getChunkAt(snapshot.getPos()), snapshot.getState(), now, snapshot.getFlags(), Block.UPDATE_LIMIT);
        }
        final BlockState placed = level.getBlockState(pos);
        if (placed.is(after.getBlock())) {
            final BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity != null) {
                if (sign != null) {
                    blockEntity.loadWithComponents(sign, level.registryAccess());
                } else {
                    blockEntity.applyComponentsFromItemStack(item);
                }
                blockEntity.setChanged();
                level.sendBlockUpdated(pos, placed, placed, Block.UPDATE_CLIENTS);
            }
            placed.getBlock().setPlacedBy(level, pos, placed, player, item);
            level.neighborChanged(pos, placed.getBlock(), pos); // it may be beside a signal
        }
        return true;
    }

    private static void effects(final ServerLevel level, final BlockPos pos, final Change change) {
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(change.before));
        final SoundType sound = change.after.getSoundType(level, pos, null);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
    }

    // Items

    /** Two for a double slab, so that nothing is gained or lost. */
    private static List<ItemStack> items(final ServerLevel level, final BlockState state) {
        final List<ItemStack> items = new ArrayList<>();
        Drops.atLeast(level, state, PrintRules.cost(state)).forEach((item, count) -> items.add(new ItemStack(item, count)));
        return items;
    }

    /** How many the player has of what the wand would use. Items with a name or something in them are left alone. */
    public static int count(final Player player, final Item item) {
        return count(player.getInventory(), new ItemStack(item));
    }

    /** All or nothing. */
    private static boolean take(final Player player, final List<ItemStack> wanted) {
        final Inventory inventory = player.getInventory();
        for (final ItemStack stack : wanted) {
            if (count(inventory, stack) < stack.getCount()) {
                return false;
            }
        }
        for (final ItemStack stack : wanted) {
            int left = stack.getCount();
            for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
                if (isCarried(slot) && ItemStack.isSameItemSameComponents(stack, inventory.getItem(slot))) {
                    left -= inventory.removeItem(slot, left).getCount();
                }
            }
        }
        inventory.setChanged();
        return true;
    }

    private static int count(final Inventory inventory, final ItemStack wanted) {
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final ItemStack stack = inventory.getItem(slot);
            count += isCarried(slot) && ItemStack.isSameItemSameComponents(wanted, stack) ? stack.getCount() : 0;
        }
        return count;
    }

    /** Not the pumpkin on the head. */
    private static boolean isCarried(final int slot) {
        return slot < Inventory.INVENTORY_SIZE || slot == Inventory.SLOT_OFFHAND;
    }

    private static void give(final Player player, final ItemStack stack) {
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false);
        }
    }
}
