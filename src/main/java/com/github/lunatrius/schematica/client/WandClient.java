package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.client.gui.Ui;
import com.github.lunatrius.schematica.client.gui.WandScreen;
import com.github.lunatrius.schematica.client.render.SchematicRenderer;
import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.wand.WandItem;
import com.github.lunatrius.schematica.wand.WandNetwork;
import com.github.lunatrius.schematica.wand.WandRules;
import com.github.lunatrius.schematica.wand.WandSwap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The emerald wand in the hand: its keys, its texts, and the outline of what a click would exchange. */
public final class WandClient {
    /** How often the outline is made again while the player looks at the same block. */
    private static final int REFRESH_TICKS = 4;

    private record Target(BlockPos pos, Direction face, Block block, int size) {}

    /** The outline of some blocks, seen from the first one. */
    private record Outline(BlockPos origin, List<VoxelShape> shapes) {}

    @Nullable
    private static Target target;
    private static int age;
    /** Those that will be exchanged, and those for which there are no items. */
    @Nullable
    private static Outline ready;
    @Nullable
    private static Outline lacking;
    private static int blocks;
    /** Since a block was picked, until the button is up again: the block must not break when only the other key is let go. */
    private static boolean picking;
    /** Since the player was held in the air or let go, until the button is up again. */
    private static boolean locking;
    /** Whether the player hangs in the air, no matter which keys are down. */
    private static boolean locked;

    private WandClient() {}

    private static ItemStack wand() {
        final LocalPlayer player = Minecraft.getInstance().player;
        return player != null && !player.isSpectator() && WandItem.isWand(player.getMainHandItem()) ? player.getMainHandItem() : ItemStack.EMPTY;
    }

    @Nullable
    private static BlockHitResult aim() {
        return Minecraft.getInstance().hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    static void onInteract(final InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && picking) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        if (event.isUseItem() && locking) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ItemStack wand = wand();
        // Not what the player does: that ignores the key while hanging in the air.
        if (wand.isEmpty() || !minecraft.options.keyShift.isDown() && !minecraft.player.isShiftKeyDown()) {
            return;
        }
        if (event.isUseItem() && event.getHand() == InteractionHand.MAIN_HAND) {
            if (locked || mayLock(minecraft.player) && !minecraft.player.onGround()) {
                locking = true;
                lock(minecraft.player, !locked);
            } else {
                openList(minecraft.player, wand);
            }
        } else if (event.isAttack() && aim() != null) {
            picking = true;
            final Block block = Block.byItem(minecraft.level.getBlockState(aim().getBlockPos()).getBlock().asItem());
            if (WandRules.canChoose(block)) {
                choose(block);
                tell(Component.translatable("schematica.wand.chosen", block.getName()).withStyle(ChatFormatting.GREEN));
            } else {
                tell(Component.translatable("schematica.wand.nochoice").withStyle(ChatFormatting.RED));
            }
        } else {
            return;
        }
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private static void openList(final LocalPlayer player, final ItemStack wand) {
        Minecraft.getInstance().setScreen(new WandScreen(player, WandItem.getBlock(wand)));
    }

    private static boolean mayLock(final LocalPlayer player) {
        return player.isCreative() && player.getAbilities().mayfly && !player.isPassenger();
    }

    private static void lock(final LocalPlayer player, final boolean lock) {
        locked = lock;
        if (lock && !player.getAbilities().flying) {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
        tell(Component.translatable(lock ? "schematica.wand.locked" : "schematica.wand.unlocked").withStyle(ChatFormatting.AQUA));
    }

    /** While the player is locked, none of the keys moves them, so shift can be used for the wand without going down. */
    static void onMovementInput(final MovementInputUpdateEvent event) {
        if (!locked) {
            return;
        }
        final Input input = event.getInput();
        input.leftImpulse = 0;
        input.forwardImpulse = 0;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
        event.getEntity().setDeltaMovement(Vec3.ZERO);
    }

    private static void tell(final Component message) {
        Minecraft.getInstance().player.displayClientMessage(message, true);
    }

    public static void choose(final Block block) {
        if (!wand().isEmpty()) {
            PacketDistributor.sendToServer(new WandNetwork.Choose(block));
        }
    }

    static void onTick() {
        final Minecraft minecraft = Minecraft.getInstance();
        picking &= minecraft.options.keyAttack.isDown();
        locking &= minecraft.options.keyUse.isDown();
        final ItemStack wand = wand();
        int change = 0;
        while (KeyBindings.WAND_GROW.consumeClick()) {
            change += 2;
        }
        while (KeyBindings.WAND_SHRINK.consumeClick()) {
            change -= 2;
        }
        boolean undo = false;
        while (KeyBindings.WAND_UNDO.consumeClick()) {
            undo = true;
        }
        boolean list = false;
        while (KeyBindings.WAND_LIST.consumeClick()) {
            list = true;
        }
        if (wand.isEmpty()) {
            clear();
            return;
        }
        locked &= mayLock(minecraft.player) && minecraft.player.getAbilities().flying;
        if (list && minecraft.screen == null) {
            openList(minecraft.player, wand);
        }
        final int size = WandItem.getSize(wand, minecraft.player);
        final int newSize = Math.min(WandItem.validSize(size + change), WandItem.maxSize(minecraft.player));
        if (newSize != size) {
            PacketDistributor.sendToServer(new WandNetwork.Resize(newSize));
        }
        if (undo) {
            PacketDistributor.sendToServer(new WandNetwork.TakeBack());
        }

        final BlockHitResult hit = aim();
        final Target now = hit == null ? null : new Target(hit.getBlockPos(), hit.getDirection(), WandItem.getBlock(wand), size);
        if (now == null) {
            forgetTarget();
        } else if (!now.equals(target) || ++age >= REFRESH_TICKS) {
            target = now;
            age = 0;
            measure(minecraft.player, minecraft.level);
        }
    }

    static void clear() {
        locked = false;
        forgetTarget();
    }

    private static void forgetTarget() {
        target = null;
        ready = null;
        lacking = null;
        blocks = 0;
    }

    /** Finds out what the server would do. */
    private static void measure(final LocalPlayer player, final Level level) {
        final List<BlockPos> enough = new ArrayList<>();
        final List<BlockPos> tooMany = new ArrayList<>();
        final Map<Item, Integer> left = new HashMap<>();
        if (target.block != Blocks.AIR && player.mayBuild() && WandRules.canReplace(level, target.pos)) {
            for (final BlockPos pos : WandRules.area(level, target.pos, target.face, target.size)) {
                final BlockState state = WandRules.canReplace(level, pos) ? WandRules.result(level, pos, level.getBlockState(pos), target.block) : null;
                if (state == null || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
                    continue;
                }
                (player.hasInfiniteMaterials() || pay(player, left, PrintRules.cost(state)) ? enough : tooMany).add(pos);
            }
        }
        ready = outline(level, enough);
        lacking = outline(level, tooMany);
        blocks = enough.size();
    }

    private static boolean pay(final LocalPlayer player, final Map<Item, Integer> left, final Map<Item, Integer> cost) {
        cost.keySet().forEach(item -> left.computeIfAbsent(item, key -> WandSwap.count(player, key)));
        if (cost.entrySet().stream().anyMatch(entry -> left.get(entry.getKey()) < entry.getValue())) {
            return false;
        }
        cost.forEach((item, count) -> left.merge(item, -count, Integer::sum));
        return true;
    }

    @Nullable
    private static Outline outline(final Level level, final List<BlockPos> positions) {
        if (positions.isEmpty()) {
            return null;
        }
        final BlockPos origin = positions.getFirst();
        final List<VoxelShape> shapes = new ArrayList<>();
        VoxelShape cubes = Shapes.empty();
        for (final BlockPos pos : positions) {
            final BlockPos way = pos.subtract(origin);
            final VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
            final VoxelShape moved = (shape.isEmpty() ? Shapes.block() : shape).move(way.getX(), way.getY(), way.getZ());
            if (Block.isShapeFullBlock(shape) || shape.isEmpty()) {
                cubes = Shapes.joinUnoptimized(cubes, moved, BooleanOp.OR); // only the line around all of them
            } else {
                shapes.add(moved);
            }
        }
        shapes.add(cubes.optimize());
        return new Outline(origin, shapes);
    }

    static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && (ready != null || lacking != null)) {
            SchematicRenderer.withCamera(event, () -> {
                final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
                final VertexConsumer lines = buffers.getBuffer(RenderType.lines());
                draw(lines, lacking, event.getCamera().getPosition(), 0xFFFF5555);
                draw(lines, ready, event.getCamera().getPosition(), 0xFF50F090);
                buffers.endBatch(RenderType.lines());
            });
        }
    }

    private static void draw(final VertexConsumer lines, @Nullable final Outline outline, final Vec3 camera, final int color) {
        if (outline == null) {
            return;
        }
        final PoseStack.Pose pose = new PoseStack().last();
        final Vec3 at = Vec3.atLowerCornerOf(outline.origin).subtract(camera);
        for (final VoxelShape shape : outline.shapes) {
            shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
                final Vec3 way = new Vec3(x1 - x0, y1 - y0, z1 - z0).normalize();
                lines.addVertex(pose, (float) (at.x + x0), (float) (at.y + y0), (float) (at.z + z0)).setColor(color)
                        .setNormal(pose, (float) way.x, (float) way.y, (float) way.z);
                lines.addVertex(pose, (float) (at.x + x1), (float) (at.y + y1), (float) (at.z + z1)).setColor(color)
                        .setNormal(pose, (float) way.x, (float) way.y, (float) way.z);
            });
        }
    }

    static void onRenderGui(final RenderGuiEvent.Post event) {
        final Minecraft minecraft = Minecraft.getInstance();
        final ItemStack wand = wand();
        if (wand.isEmpty() || minecraft.options.hideGui || minecraft.screen != null || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        final Block block = WandItem.getBlock(wand);
        final int size = WandItem.getSize(wand, minecraft.player);
        final boolean free = minecraft.player.hasInfiniteMaterials();
        final List<Component> lines = new ArrayList<>();
        lines.add(block == Blocks.AIR ? Component.translatable("schematica.wand.none").withStyle(ChatFormatting.YELLOW) : block.getName().withStyle(ChatFormatting.GREEN));
        lines.add(Component.translatable("schematica.wand.area", size, size, blocks));
        if (block != Blocks.AIR) {
            final int count = WandSwap.count(minecraft.player, block.asItem());
            lines.add(free ? Component.translatable("schematica.wand.unlimited")
                    : Component.translatable("schematica.wand.items", count).withStyle(count == 0 ? ChatFormatting.RED : ChatFormatting.WHITE));
        }
        if (!free && target != null && ready != null) {
            final BlockState state = minecraft.level.getBlockState(target.pos);
            final float hardness = state.getDestroySpeed(minecraft.level, target.pos);
            if (WandItem.getBlock(wand) != Blocks.AIR && hardness >= 0) {
                lines.add(Component.translatable("schematica.wand.wear", ServerConfig.wandWear(hardness)));
            }
            if (WandRules.isLost(state)) {
                lines.add(Component.translatable("schematica.wand.lost").withStyle(ChatFormatting.RED));
            }
        }
        if (locked) {
            lines.add(Component.translatable("schematica.wand.hanging").withStyle(ChatFormatting.AQUA));
        }
        lines.add(Component.translatable("schematica.wand.hint.pick").withStyle(ChatFormatting.GRAY));
        if (mayLock(minecraft.player)) {
            lines.add(Component.translatable("schematica.wand.hint.lock", KeyBindings.WAND_LIST.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("schematica.wand.hint.keys", KeyBindings.WAND_GROW.getTranslatedKeyMessage(), KeyBindings.WAND_SHRINK.getTranslatedKeyMessage(),
                KeyBindings.WAND_UNDO.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY));

        final GuiGraphics graphics = event.getGuiGraphics();
        final int left = block == Blocks.AIR ? 11 : 31;
        final int width = lines.stream().mapToInt(minecraft.font::width).max().orElse(0);
        Ui.box(graphics, 4, 4, left + width + 2, lines.size() * 11 + 7, 0xB01B212C, 0xB00A0D13);
        graphics.fill(5, 5, 7, lines.size() * 11 + 10, 0xFF2FBF6B);
        if (block != Blocks.AIR) {
            graphics.renderItem(new ItemStack(block), 11, 8);
        }
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(minecraft.font, lines.get(i), left, 8 + i * 11, 0xFFFFFF);
        }
    }
}
