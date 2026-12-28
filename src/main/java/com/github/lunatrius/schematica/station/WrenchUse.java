package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Taking off a station or a cable at once, and opening the window of a plug, with the wrench of this mod or of any other. */
public final class WrenchUse {
    private WrenchUse() {}

    public static boolean isWrench(final ItemStack stack) {
        return stack.is(Tags.Items.TOOLS_WRENCH);
    }

    public static boolean canTakeOff(final BlockState state) {
        return state.getBlock() instanceof StationBlock || state.getBlock() instanceof CableBlock || state.getBlock() instanceof Drive
                || state.getBlock() instanceof PlugBlock;
    }

    /** Before the block or another mod gets to see the click. */
    public static void onUse(final PlayerInteractEvent.RightClickBlock event) {
        final Player player = event.getEntity();
        final BlockPos pos = event.getPos();
        final BlockState state = event.getLevel().getBlockState(pos);
        final boolean takingOff = player.isSecondaryUseActive();
        if (player.isSpectator() || !isWrench(event.getItemStack()) || !(takingOff ? canTakeOff(state) : state.getBlock() instanceof PlugBlock)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getLevel() instanceof ServerLevel level) {
            if (takingOff) {
                takeOff(level, pos, state, player);
            } else if (mayChange(level, pos, player)) {
                PlugBlock.switchWindow(level, pos, state);
            }
        }
    }

    private static boolean mayChange(final ServerLevel level, final BlockPos pos, final Player player) {
        return player.mayBuild() && level.mayInteract(player, pos) && !level.getServer().isUnderSpawnProtection(level, pos, player);
    }

    /** Drops the block on the ground, unless the player may not break it. */
    public static void takeOff(final ServerLevel level, final BlockPos pos, final BlockState state, final Player player) {
        if (mayChange(level, pos, player) && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled()) {
            level.destroyBlock(pos, true, player);
        }
    }
}
