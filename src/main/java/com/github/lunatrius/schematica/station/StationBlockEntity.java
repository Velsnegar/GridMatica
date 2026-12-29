package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.schematic.ModdedBlocks;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.schematic.ReplaceMode;
import com.google.common.collect.Iterables;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Builds a schematic block by block, with the items and the fuel it reaches through its cables. */
public class StationBlockEntity extends BlockEntity implements Clearable, MenuProvider {
    static final int FUEL_SLOT = 0;
    static final int UPGRADE_SLOT = 1;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int RESCAN_TICKS = 20;
    /** How long to wait before looking again whether a problem is solved. */
    private static final int RETRY_TICKS = 10;
    /** A pump fills up a bucket in less than that. */
    private static final int LIQUID_RETRY_TICKS = 2;
    /** Large networks are looked at less often. Changes beside a cable are noticed at once anyway. */
    private static final int CABLES_PER_RESCAN_TICK = 64;
    /** So many cables are checked for their look and their ends each time. */
    private static final int REFRESHED_CABLES = 64;
    /** When the server had no time for the station, it may make up for so many seconds. */
    private static final int CATCH_UP_SECONDS = 1;
    /** The chunks used last stay loaded, because the next layer needs them again. */
    private static final int MAX_CHUNKS = 64;
    /** When nothing could be placed for this long, the chunks are let go. */
    private static final int CHUNK_TICKS = 1200;
    /** Loading a chunk takes a moment, which is no reason for a yellow lamp. */
    private static final int LOADING_TICKS = 100;
    private static final int MAX_MATERIALS = 4096;
    private static final int FRAME_RANGE = 160;
    private static final int FRAME_REFRESH_TICKS = 20;

    private final ItemStackHandler items = newItems(this::setChanged);
    @Nullable
    private UUID owner;
    private int heat;
    /** Thousandths of a tick, which are left over because liquids burn drop by drop. */
    private int heatRest;
    private ReplaceMode mode = ReplaceMode.KEEP_SOLID;
    /** Never take away chests and machines. */
    private boolean protect = true;
    @Nullable
    private PrintJob job;
    /** Only while somebody looks at the menu. */
    @Nullable
    private MaterialCount materials;
    private int materialsCountedAt = -1;

    private CableNetwork network = CableNetwork.EMPTY;
    /** While the cables are being followed. Until that is done, the last result is used. */
    @Nullable
    private CableNetwork.Search search;
    private boolean networkKnown;
    private boolean networkChanged = true;
    /** Where something beside the cables changed. */
    private final Set<BlockPos> changes = new LinkedHashSet<>();
    /** The next cable to refresh, and how many are left. */
    private int refreshAt;
    private int refreshLeft;
    private int ticks;
    private StationStatus status = StationStatus.IDLE;
    /** What the status is about. */
    private BlockPos concerned = BlockPos.ZERO;
    private Item missing = Items.AIR;
    private int retryAt;
    /** Blocks that may be placed now. Grows with each tick by the speed. */
    private double budget;
    /** Whether the last tick was too short for the speed. */
    private boolean late;
    private int lastProgress;
    private int waitingForChunk;
    private final LinkedHashSet<Long> chunks = new LinkedHashSet<>();
    /** The last one in that line. */
    @Nullable
    private Long heldLast;
    private boolean ownChunkChecked;
    @Nullable
    private StationNetwork.Frame lastFrame;
    private boolean loadingFile;
    private boolean unloaded;

    public StationBlockEntity(final BlockPos pos, final BlockState state) {
        super(StationContent.STATION_ENTITY.get(), pos, state);
    }

    static ItemStackHandler newItems(final Runnable onChange) {
        return new ItemStackHandler(2) {
            @Override
            public boolean isItemValid(final int slot, final ItemStack stack) {
                return slot == FUEL_SLOT ? stack.getBurnTime(RecipeType.SMELTING) > 0 : UpgradeItem.levelOf(stack) > 0;
            }

            @Override
            public int getSlotLimit(final int slot) {
                return slot == UPGRADE_SLOT ? 1 : super.getSlotLimit(slot);
            }

            @Override
            protected void onContentsChanged(final int slot) {
                onChange.run();
            }
        };
    }

    ItemStackHandler getItems() {
        return this.items;
    }

    void setOwner(final UUID player) {
        this.owner = player;
        setChanged();
    }

    @Nullable
    UUID getOwner() {
        return this.owner;
    }

    public List<BlockPos> getChests() {
        return this.network.chests();
    }

    /** What is in the chests, and a bucket for every 1000 mB that its plugs can give. */
    public Map<Item, Integer> countItems() {
        final Map<Item, Integer> items = new HashMap<>(this.network.countItems(level()));
        plugs().map(PlugBlockEntity::material).filter(liquid -> liquid.getFluid().getBucket() != Items.AIR && liquid.getAmount() >= FluidType.BUCKET_VOLUME)
                .forEach(liquid -> items.merge(liquid.getFluid().getBucket(), liquid.getAmount() / FluidType.BUCKET_VOLUME, Integer::sum));
        return items;
    }

    boolean hasJob() {
        return this.job != null;
    }

    private ServerLevel level() {
        return (ServerLevel) this.level;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level instanceof ServerLevel serverLevel) {
            Stations.add(serverLevel, this);
        }
    }

    @Override
    public void onChunkUnloaded() {
        this.unloaded = true;
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (this.level instanceof ServerLevel serverLevel) {
            Stations.remove(serverLevel, this);
            if (!this.unloaded) {
                releaseChunks(); // something may have carried it away as a whole, without breaking it
            }
        }
        super.setRemoved();
    }

    // Commands

    void start(final PrintJob newJob) {
        this.job = newJob;
        this.retryAt = 0;
        this.budget = 0;
        this.late = false;
        this.lastProgress = this.ticks;
        this.lastFrame = null;
        setChanged();
    }

    void act(final StationMenu.Action action) {
        this.retryAt = 0;
        if (action == StationMenu.Action.SKIN) {
            this.level.setBlock(this.worldPosition, getBlockState().setValue(StationBlock.SKIN, getBlockState().getValue(StationBlock.SKIN).next()), Block.UPDATE_ALL);
            this.lastFrame = null;
            this.refreshLeft = Math.max(1, this.network.cables().size());
        }
        if (action == StationMenu.Action.PROTECT) {
            this.protect = !this.protect;
        }
        if (action.mode() != null) {
            this.mode = action.mode();
            if (this.job != null) {
                this.job.clearing = null; // from the beginning, should the area be cleared now
            }
        }
        setChanged();
        if (this.job == null) {
            return;
        }
        switch (action) {
            case PAUSE -> this.job.paused = true;
            case RESUME -> {
                this.job.paused = false;
                this.lastProgress = this.ticks;
            }
            case CANCEL -> endJob();
            case SKIP -> this.job.skipping = !this.job.skipping;
            default -> {}
        }
    }

    /** What was built stays. */
    private void endJob() {
        if (this.job != null) {
            this.job.end(level().getServer());
            sendFrame(this.worldPosition, -1);
            this.job = null;
            this.lastFrame = null;
            setChanged();
        }
        releaseChunks();
    }

    /** Something carries the station away, with a copy of all that is in it. What is left behind must be empty. The copy goes on with the print. */
    @Override
    public void clearContent() {
        endJob();
        for (int slot = 0; slot < this.items.getSlots(); slot++) {
            this.items.setStackInSlot(slot, ItemStack.EMPTY);
        }
        this.heat = 0;
        this.heatRest = 0;
        setChanged();
    }

    void onBroken() {
        endJob();
        for (int slot = 0; slot < this.items.getSlots(); slot++) {
            final ItemStack stack = this.items.getStackInSlot(slot);
            this.items.setStackInSlot(slot, ItemStack.EMPTY);
            StationFuel.drop(level(), this.worldPosition, stack);
        }
    }

    // Work

    void serverTick() {
        final long begin = Perf.begin();
        tick();
        Perf.STATION.end(begin);
    }

    private void tick() {
        this.ticks++;
        if (this.job != null && !this.job.isReady()) {
            readFile();
        }
        final boolean searching = this.networkChanged || this.search != null
                || this.ticks % (RESCAN_TICKS + this.network.cables().size() / CABLES_PER_RESCAN_TICK) == 0;
        final boolean printing = this.job != null && this.job.isReady() && !this.job.paused && this.ticks >= this.retryAt;
        final boolean busy = searching || printing || this.refreshLeft > 0;
        final long begin = System.nanoTime();
        final long deadline = busy ? Stations.beginTurn(level().getServer()) : begin;
        if (searching) {
            followCables(deadline);
        }
        if (this.ticks % RESCAN_TICKS == 0 && this.network.conflict() == null) {
            this.network.drives().forEach(pos -> eachDrive(pos, drive -> drive.setLoad(this.level, pos, level(this.items))));
        }
        final int before = this.job == null ? 0 : this.job.cursor;
        this.status = work(deadline);
        refreshCables(deadline);
        if (busy) {
            Stations.endTurn(System.nanoTime() - begin);
        }
        if (this.job != null) {
            this.job.mark(this.ticks);
        }
        if (this.job != null && this.job.cursor != before) {
            setChanged();
        }
        updateChunks();
        showLight();
        updateFrame();
    }

    void onNetworkChanged(final BlockPos pos) {
        if (!this.networkKnown || this.network.isTouchedBy(this.worldPosition, pos) || this.search != null && this.search.isTouchedBy(pos)) {
            this.networkChanged = true;
            this.changes.add(pos.immutable());
        }
    }

    /** The first time at once, because nothing works before that; later a part in each tick, if there are many cables. */
    private void followCables(final long deadline) {
        if (this.search == null) {
            this.search = new CableNetwork.Search(level(), this.worldPosition, getBlockState().getValue(StationBlock.SKIN));
            this.networkChanged = false;
        }
        final CableNetwork result = this.search.proceed(this.networkKnown ? deadline : Long.MAX_VALUE);
        if (result == null) {
            return;
        }
        result.learnFrom(this.network);
        this.network = result;
        this.refreshLeft = this.search.hasOtherSkin() || !this.networkKnown ? result.cables().size() : Math.max(this.refreshLeft, REFRESHED_CABLES);
        this.search = null;
        this.networkKnown = true;
        if (result.conflict() == null) {
            for (final BlockPos pos : this.changes) {
                refresh(pos);
                for (final Direction direction : Direction.values()) {
                    refresh(pos.relative(direction));
                }
            }
            result.drives().forEach(pos -> eachDrive(pos, drive -> drive.setLoad(this.level, pos, level(this.items))));
        }
        this.changes.clear();
    }

    private void readFile() {
        if (this.loadingFile) {
            return;
        }
        this.loadingFile = true;
        final PrintJob reading = this.job;
        reading.read(level().getServer()).whenCompleteAsync((loaded, error) -> {
            this.loadingFile = false;
            if (this.job != reading) {
                return;
            }
            if (error != null) {
                Schematica.LOGGER.error("Cannot go on with the print {}", reading.name, error);
                tell(Component.translatable("schematica.station.lost", reading.name).withStyle(ChatFormatting.RED));
                endJob();
            } else {
                reading.data = loaded.data();
                reading.order = loaded.order();
                this.lastProgress = this.ticks;
            }
        }, level().getServer());
    }

    /** What is wrong with the cables, or null. */
    @Nullable
    private StationStatus assemblyProblem() {
        if (this.network.conflict() != null) {
            this.concerned = this.network.conflict();
            return StationStatus.CONFLICT;
        }

        return this.network.tooLarge() ? StationStatus.TOO_LARGE : this.network.cables().isEmpty() ? StationStatus.NO_CABLE
                : this.network.chests().isEmpty() ? StationStatus.NO_CHEST : null;
    }

    private StationStatus work(final long deadline) {
        final StationStatus problem = assemblyProblem();
        if (problem != null || this.job == null) {
            return problem == null ? StationStatus.IDLE : problem;
        }
        if (!this.job.isReady()) {
            return StationStatus.LOADING;
        }
        if (!ServerConfig.PRINTER_ENABLED.get()) {
            return StationStatus.DISABLED;
        }
        if (this.job.paused) {
            return StationStatus.PAUSED;
        }
        if (this.ticks < this.retryAt) {
            return this.status;
        }
        final double speed = ServerConfig.blocksPerSecond(level(this.items)) / 20.0;
        this.budget = Math.min(this.budget + speed, (this.late ? speed * 20 * CATCH_UP_SECONDS : speed) + 1);
        this.late = false;
        int done = 0;
        if (this.mode == ReplaceMode.SOLID_WITH_EMPTY) {
            final StationStatus clearing = clear(deadline);
            if (clearing != null) {
                return clearing;
            }
        }
        while (this.budget >= 1) {
            if (this.job.isComplete()) {
                finish();
                return StationStatus.IDLE;
            }
            final int index = this.job.order[this.job.cursor];
            final boolean checking = this.job.isChecking();
            final int skipped = this.job.skipped;
            final long placing = Perf.begin();
            StationStatus result = place(index);
            Perf.PLACE.end(placing);
            if (result != null && result.concernsBlock() && this.job.skipping) {
                this.job.skipped++;
                result = null;
            }
            if (checking) {
                this.job.skipped = skipped; // already counted
            }
            // While checking, another block there was skipped before, or somebody put it there since.
            if (result == null || checking && result == StationStatus.OBSTRUCTED) {
                this.job.cursor++; // already there, which takes no time
            } else if (result == StationStatus.PRINTING) {
                this.job.cursor++;
                if (!checking) {
                    this.job.placed++;
                }
                this.budget--;
                done++;
            } else {
                return waitFor(result, StationStatus.PRINTING);
            }
            this.waitingForChunk = 0;
            this.lastProgress = this.ticks;
            if (System.nanoTime() > deadline) {
                this.late = done > 0 && this.budget >= 1;
                break;
            }
        }
        return StationStatus.PRINTING;
    }

    private static int level(final ItemStackHandler items) {
        return UpgradeItem.levelOf(items.getStackInSlot(UPGRADE_SLOT));
    }

    private StationStatus waitFor(final StationStatus problem, final StationStatus working) {
        this.budget = Math.min(this.budget, 1);
        if (problem == StationStatus.NOT_LOADED) {
            return ++this.waitingForChunk < LOADING_TICKS ? working : problem;
        }
        this.retryAt = this.ticks + (problem == StationStatus.NO_MATERIAL && isLiquidComing() ? LIQUID_RETRY_TICKS : RETRY_TICKS);
        return problem;
    }

    /** Takes away what is where the schematic has air. Returns null when that is done, otherwise what it is doing or waiting for. */
    @Nullable
    private StationStatus clear(final long deadline) {
        if (this.job.clearing == null) {
            this.job.clearing = new ClearOrder(this.job.data, this.job.origin);
        }
        final ClearOrder order = this.job.clearing;
        final ServerLevel world = level();
        boolean removed = false;
        while (!order.isDone()) {
            if (this.budget < 1 || System.nanoTime() > deadline) {
                this.late = removed && this.budget >= 1;
                return StationStatus.CLEARING;
            }
            final BlockPos local = order.get();
            final BlockPos pos = local.offset(this.job.origin);
            if (this.job.data.getBlockState(local).isAir() && !world.isOutsideBuildHeight(pos)) {
                this.concerned = pos;
                if (!isReady(pos, Map.of())) {
                    return waitFor(StationStatus.NOT_LOADED, StationStatus.CLEARING);
                }
                final BlockState current = world.getBlockState(pos);
                if (!current.isAir() && mayRemove(pos, Blocks.AIR.defaultBlockState(), current)) {
                    final FakePlayer player = player();
                    final int heatNeeded = heatNeeded();
                    if (!provideHeat(heatNeeded)) {
                        return waitFor(StationStatus.NO_FUEL, StationStatus.CLEARING);
                    }
                    if (!isProtected(player, List.of(pos)) && remove(player, pos)) {
                        this.heat -= heatNeeded;
                        this.budget--;
                        removed = true;
                    } else if (!this.job.skipping) {
                        return waitFor(StationStatus.PROTECTED, StationStatus.CLEARING);
                    }
                }
                this.waitingForChunk = 0;
                this.lastProgress = this.ticks;
            }
            order.next();
        }
        return null;
    }

    /** Whether the player wants that block gone, and it can go at all. */
    private boolean mayRemove(final BlockPos pos, final BlockState expected, final BlockState current) {
        return current.getDestroySpeed(level(), pos) >= 0 && !(current.getBlock() instanceof StationBlock) && !(current.getBlock() instanceof CableBlock)
                && !this.network.contains(level(), pos)
                && this.mode.decide(level(), pos, expected, current, this.protect) != ReplaceMode.Decision.BLOCKED;
    }

    /** Whether a block is being erased right now, on the server's thread. */
    private static boolean erasing;

    /** Some blocks drop what is in them as soon as they are gone. */
    static void onEntityJoin(final EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && erasing && (event.getEntity() instanceof ItemEntity || event.getEntity() instanceof ExperienceOrb)) {
            event.setCanceled(true);
        }
    }

    /** Erases a block and what is in it. Nothing drops: a station is no quarry. Returns false if another mod refuses that. */
    private boolean remove(final FakePlayer player, final BlockPos pos) {
        final ServerLevel world = level();
        final BlockState state = world.getBlockState(pos);
        final BlockPos half = PrintRules.otherHalf(pos, state);
        final boolean both = half != null && world.isLoaded(half) && world.getBlockState(half).is(state.getBlock());
        if (both && isProtected(player, List.of(half)) || NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(world, pos, state, player)).isCanceled()) {
            return false;
        }
        erasing = true;
        try {
            if (both) {
                world.setBlock(half, Blocks.AIR.defaultBlockState(), FLAGS);
            }
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
        } finally {
            erasing = false;
        }
        return true;
    }

    /** Puts something into the chests, or beside the station if they are full. */
    private void give(final ItemStack stack) {
        final ItemStack left = stack.isEmpty() ? stack : this.network.insert(level(), stack);
        if (!left.isEmpty()) {
            StationFuel.drop(level(), this.worldPosition, left);
        }
    }

    private void finish() {
        final int skipped = this.job.skipped;
        tell(skipped == 0 ? Component.translatable("schematica.station.done", this.job.name, this.job.placed).withStyle(ChatFormatting.GREEN)
                : Component.translatable("schematica.station.doneexcept", this.job.name, this.job.placed, skipped).withStyle(ChatFormatting.YELLOW));
        endJob();
    }

    private void tell(final Component message) {
        final ServerPlayer player = this.job == null ? null : level().getServer().getPlayerList().getPlayer(this.job.player);
        if (player != null) {
            player.displayClientMessage(message, false);
        }
    }

    /** Returns PRINTING when it placed the block, null when there is nothing to do, and otherwise what it waits for. */
    @Nullable
    private StationStatus place(final int index) {
        final ServerLevel world = level();
        final PrintData data = this.job.data;
        final BlockPos local = data.position(index);
        final BlockPos pos = local.offset(this.job.origin);
        final BlockState original = data.getBlockState(index);
        final BlockState expected = this.job.target(original);
        this.concerned = pos;
        final boolean belt = Belts.isBelt(original);
        final List<Part> parts = belt ? partsOfBelt(local) : partsOf(local, original, expected);
        if (parts.isEmpty() || parts.stream().anyMatch(part -> world.isOutsideBuildHeight(part.pos) || !world.getWorldBorder().isWithinBounds(part.pos))) {
            this.job.skipped++; // or only a piece of a belt
            return null;
        }
        for (final Part part : parts) {
            if (!isReady(part.pos, StationRules.cost(expected))) {
                return StationStatus.NOT_LOADED;
            }
        }

        final BlockState current = world.getBlockState(pos);
        if (StationRules.isBentRail(expected, current)) {
            final FakePlayer player = player();
            if (!isProtected(player, List.of(pos))) {
                build(player, parts);
            }
            return null;
        }
        if (belt ? parts.stream().allMatch(part -> StationRules.isDone(part.state, world.getBlockState(part.pos))) : StationRules.isDone(expected, current)) {
            return null;
        }
        if (expected.getBlock() instanceof GameMasterBlock && !this.job.operator) {
            this.job.skipped++; // command blocks and the like, which this player could not place by hand either
            return null;
        }
        final ModdedBlocks.Settings settings = this.job.settings(world, index);
        final Map<Item, Integer> cost = belt ? Belts.cost(parts.stream().map(Part::pos).toList(), at -> stateAt(parts, at), world::getBlockState)
                : Drops.atLeast(world, expected, StationRules.cost(expected, current, settings));

        final Fluid liquidNeeded = belt ? null : StationRules.liquid(expected, current, cost);
        final PlugBlockEntity plug = plugWith(liquidNeeded);
        final Map<Item, Integer> items = plug == null ? cost : StationRules.withoutBucket(cost, liquidNeeded);
        final boolean free = cost.isEmpty() && plug == null;
        if (free && liquidNeeded != null && plugs().anyMatch(other -> other.isFor(liquidNeeded))) {
            this.missing = StationContent.PLUG_ITEM.get(); // no bucket could replace it
            return StationStatus.NO_MATERIAL;
        }
        if (free && !(expected.getBlock() instanceof PistonHeadBlock
                && StationRules.isHeadOf(expected, world.getBlockState(pos.relative(expected.getValue(BlockStateProperties.FACING).getOpposite()))))) {
            this.job.skipped++; // there is no item for it
            return null;
        }
        final boolean liquid = expected.getBlock() instanceof LiquidBlock;
        final List<BlockPos> inTheWay = new ArrayList<>();
        for (final Part part : parts) {
            final BlockState there = world.getBlockState(part.pos);
            final boolean shaft = belt && ModdedBlocks.instance.isShaftOf(part.state, there);
            if (!shaft && !there.canBeReplaced() || part.pos.equals(pos) && !liquid && there.is(expected.getBlock())) {
                inTheWay.add(part.pos);
            }
        }
        for (final BlockPos target : inTheWay) {
            if (this.mode == ReplaceMode.KEEP_SOLID) {
                this.concerned = target;
                return StationStatus.OBSTRUCTED;
            }
            if (!mayRemove(target, stateAt(parts, target), world.getBlockState(target))) {
                this.job.skipped++; // the player chose to keep such blocks
                return null;
            }
        }
        if (parts.stream().anyMatch(part -> !world.isUnobstructed(part.state, part.pos, CollisionContext.empty()))) {
            return StationStatus.ENTITY;
        }
        for (final Map.Entry<Item, Integer> entry : items.entrySet()) {
            if (this.network.extract(world, entry.getKey(), entry.getValue(), true) < entry.getValue()) {
                this.missing = entry.getKey();
                return StationStatus.NO_MATERIAL;
            }
        }
        final FakePlayer player = player();
        if (isProtected(player, parts.stream().map(Part::pos).toList())) {
            return StationStatus.PROTECTED;
        }
        final int heatNeeded = free ? 0 : heatNeeded();
        if (!provideHeat(heatNeeded)) {
            return StationStatus.NO_FUEL;
        }
        if (plug != null && !plug.prepareBlock()) {
            this.missing = bucketOf(liquidNeeded); // some of it was just burnt
            return StationStatus.NO_MATERIAL;
        }
        final Map<Item, Integer> taken = takeFromSeveral(items);
        if (taken == null) {
            return StationStatus.NO_MATERIAL;
        }

        final List<BlockSnapshot> erased = new ArrayList<>();
        for (final BlockPos target : inTheWay) {
            final BlockPos half = PrintRules.otherHalf(target, world.getBlockState(target));
            for (final BlockPos part : half == null || !world.isLoaded(half) ? List.of(target) : List.of(target, half)) {
                erased.add(BlockSnapshot.create(world.dimension(), world, part, FLAGS));
            }
        }
        boolean placed = true;
        for (final BlockPos target : inTheWay) {
            placed = placed && (world.getBlockState(target).isAir() || remove(player, target));
        }
        if (!placed || !build(player, parts)) {
            erased.forEach(snapshot -> snapshot.restore(FLAGS)); // nothing is erased for a block that may not be placed
            taken.forEach(this::giveBack);
            return StationStatus.PROTECTED;
        }
        this.heat -= heatNeeded;
        pay(items, taken.keySet());
        if (plug != null) {
            plug.useBlock();
        }
        final CompoundTag sign = expected.getBlock() instanceof SignBlock ? data.getTag(index) : null;
        final CompoundTag tag = settings == null ? sign : settings.tag();
        if (belt) {
            for (final Part part : parts) {
                final BlockPos at = part.pos.subtract(this.job.origin);
                ModdedBlocks.instance.finishBelt(world, part.pos, part.state, data.getTag(data.index(at.getX(), at.getY(), at.getZ())));
            }
        } else if (tag != null && world.getBlockEntity(pos) instanceof BlockEntity blockEntity) {
            try {
                ModdedBlocks.instance.load(blockEntity, tag.copy());
            } catch (final RuntimeException e) {
                Schematica.LOGGER.warn("Cannot fill in {} at {}", expected, pos, e); // the block itself is still fine
            }
            blockEntity.setChanged();
            final BlockState now = world.getBlockState(pos);
            world.sendBlockUpdated(pos, now, now, Block.UPDATE_CLIENTS);
        }
        return StationStatus.PRINTING;
    }

    /** One of the blocks that are placed at once. */
    private record Part(BlockPos pos, BlockState state) {}

    private static BlockState stateAt(final List<Part> parts, final BlockPos pos) {
        return parts.stream().filter(part -> part.pos.equals(pos)).findFirst().orElseThrow().state;
    }

    /** The block, and its other half if it has one. */
    private List<Part> partsOf(final BlockPos local, final BlockState original, final BlockState expected) {
        final BlockPos otherLocal = PrintRules.isSecondHalf(original) ? null : PrintRules.otherHalf(local, original);
        final BlockState other = StationRules.companion(this.job.data, otherLocal);
        final Part first = new Part(local.offset(this.job.origin), expected);
        return other == null ? List.of(first) : List.of(first, new Part(otherLocal.offset(this.job.origin), other));
    }

    /** Nothing if it is not complete. */
    private List<Part> partsOfBelt(final BlockPos local) {
        final List<BlockPos> places = Belts.from(this.job.data, local);
        return places == null ? List.of()
                : places.stream().map(place -> new Part(place.offset(this.job.origin), this.job.target(this.job.data.getBlockState(place)))).toList();
    }

    /** For other mods, which want to know who builds there. */
    private FakePlayer player() {
        return FakePlayerFactory.get(level(), this.job.profile);
    }

    private boolean isProtected(final FakePlayer player, final List<BlockPos> targets) {
        final ServerLevel world = level();
        return targets.stream().anyMatch(target -> !world.mayInteract(player, target) || world.getServer().isUnderSpawnProtection(world, target, player));
    }

    /** Places the blocks as the player who started the print. Other mods can refuse that; then everything is as before. */
    private boolean build(final FakePlayer player, final List<Part> parts) {
        final ServerLevel world = level();
        final BlockPos pos = parts.getFirst().pos;
        final BlockState expected = parts.getFirst().state;
        final List<BlockSnapshot> before = new ArrayList<>();
        for (final Part part : parts) {
            before.add(BlockSnapshot.create(world.dimension(), world, part.pos, FLAGS));
        }
        // Tall grass that makes way must not leave its other half standing.
        final List<BlockSnapshot> halves = new ArrayList<>();
        for (final Part part : parts) {
            final BlockState current = world.getBlockState(part.pos);
            final BlockPos grass = PrintRules.otherHalf(part.pos, current);
            if (grass != null && parts.stream().noneMatch(other -> other.pos.equals(grass)) && world.isLoaded(grass) && world.getBlockState(grass).is(current.getBlock())) {
                halves.add(BlockSnapshot.create(world.dimension(), world, grass, FLAGS));
                world.setBlock(grass, world.getFluidState(grass).createLegacyBlock(), FLAGS);
            }
        }
        for (final Part part : parts) {
            world.setBlock(part.pos, Belts.isBelt(part.state) ? ModdedBlocks.instance.bareBelt(part.state) : part.state, FLAGS);
        }
        final boolean refused = before.size() > 1 ? EventHooks.onMultiBlockPlace(player, before, Direction.UP) : EventHooks.onBlockPlace(player, before.getFirst(), Direction.UP);
        if (refused) {
            for (int i = before.size() - 1; i >= 0; i--) {
                before.get(i).restore(FLAGS);
            }
            halves.forEach(half -> half.restore(FLAGS));
            return false;
        }
        if (expected.getBlock() instanceof FallingBlock) {
            // It hangs in the air in the schematic as well. It stays until something touches it.
            world.getBlockTicks().clearArea(new BoundingBox(pos));
        }
        return true;
    }

    /** Takes what is spread over several chests before the block is placed. Returns null, and gives all of it back, if that was less than it looked. */
    @Nullable
    private Map<Item, Integer> takeFromSeveral(final Map<Item, Integer> cost) {
        final Map<Item, Integer> taken = new HashMap<>();
        for (final Map.Entry<Item, Integer> entry : cost.entrySet()) {
            if (entry.getValue() > 1 && !this.network.isInOneChest(level(), entry.getKey(), entry.getValue())) {
                final int count = this.network.extract(level(), entry.getKey(), entry.getValue(), false);
                taken.put(entry.getKey(), count);
                if (count < entry.getValue()) {
                    taken.forEach(this::giveBack);
                    this.missing = entry.getKey();
                    return null;
                }
            }
        }
        return taken;
    }

    private void giveBack(final Item item, final int count) {
        for (int left = count; left > 0; left -= item.getDefaultMaxStackSize()) {
            give(new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize())));
        }
    }

    private void pay(final Map<Item, Integer> cost, final Set<Item> taken) {
        cost.forEach((item, count) -> {
            if (!taken.contains(item)) {
                this.network.extract(level(), item, count, false);
            }
            final ItemStack empty = StationRules.remainder(item);
            if (!empty.isEmpty()) {
                give(empty.copyWithCount(count));
            }
        });
    }

    // Liquids

    private Stream<PlugBlockEntity> plugs() {
        return this.network.plugs().stream().filter(this.level::isLoaded).map(this.level::getBlockEntity)
                .filter(entity -> entity instanceof PlugBlockEntity plug && plug.isOn(this.worldPosition)).map(PlugBlockEntity.class::cast);
    }

    /** Whether it only waits until a plug has enough of the liquid again. */
    private boolean isLiquidComing() {
        final Fluid liquid = StationRules.liquidIn(this.missing);
        return this.missing == StationContent.PLUG_ITEM.get() || liquid != null && plugs().anyMatch(plug -> plug.isFor(liquid));
    }

    /** One that has enough of the liquid for a block. */
    @Nullable
    private PlugBlockEntity plugWith(@Nullable final Fluid liquid) {
        return liquid == null || this.network.plugs().isEmpty() ? null : plugs().filter(plug -> plug.hasBlockOf(liquid)).findFirst().orElse(null);
    }

    private static Item bucketOf(final Fluid liquid) {
        return liquid.getBucket() == Items.AIR ? StationContent.PLUG_ITEM.get() : liquid.getBucket();
    }

    private boolean hasLiquidFuel() {
        return !this.network.plugs().isEmpty() && plugs().anyMatch(PlugBlockEntity::hasFuel);
    }

    private boolean burnLiquid(final int needed) {
        if (this.network.plugs().isEmpty()) {
            return false;
        }
        final long burnt = plugs().mapToLong(plug -> plug.burn(needed)).filter(ticks -> ticks > 0).findFirst().orElse(0);
        final long heat = this.heatRest + burnt;
        this.heat += (int) (heat / 1000);
        this.heatRest = (int) (heat % 1000);
        return burnt > 0;
    }

    // Heat

    private int heatPerBlock() {
        return ServerConfig.heatPerBlock(level(this.items));
    }

    private int heatNeeded() {
        return isFuelFree() || driveState() == Drive.State.TURNING || isHeated() ? 0 : heatPerBlock();
    }

    private void eachDrive(final BlockPos pos, final Consumer<Drive> action) {
        if (this.level.isLoaded(pos) && this.level.getBlockState(pos).getBlock() instanceof Drive drive) {
            action.accept(drive);
        }
    }

    private Drive.State driveState() {
        for (final BlockPos pos : this.network.drives()) {
            if (this.level.isLoaded(pos) && this.level.getBlockState(pos).getBlock() instanceof Drive drive && drive.isTurning(this.level, pos)) {
                return Drive.State.TURNING;
            }
        }
        return this.network.drives().isEmpty() ? Drive.State.NONE : Drive.State.STOPPED;
    }

    /** Only as long as the player who started the print is in creative mode. Material is needed all the same. */
    private boolean isFuelFree() {
        final ServerPlayer player = this.job == null ? null : level().getServer().getPlayerList().getPlayer(this.job.player);
        return player != null && player.isCreative();
    }

    private boolean isHeated() {
        return this.heat < heatPerBlock() && isBesideFire() && !hasLiquidFuel();
    }

    private boolean hasOwnFuel() {
        return this.items.getStackInSlot(FUEL_SLOT).getBurnTime(RecipeType.SMELTING) > 0;
    }

    private boolean isBesideFire() {
        final ServerLevel world = level();
        for (final BlockPos pos : this.network.heatSources()) {
            if (world.isLoaded(pos)) {
                final BlockState state = world.getBlockState(pos);
                if (HeatSource.find(world, pos, state).filter(source -> source.isHot(world, pos, state)).isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Burns fuel only when the heat left does not suffice: first liquids, then what is in the sources on the cable, and its own at last. */
    private boolean provideHeat(final int needed) {
        while (this.heat < needed) {
            if (!burnLiquid(needed - this.heat) && !takeExternalFuel()) {
                final ItemStack own = this.items.getStackInSlot(FUEL_SLOT);
                final int burnTime = own.getBurnTime(RecipeType.SMELTING);
                if (burnTime <= 0) {
                    return false;
                }
                this.items.setStackInSlot(FUEL_SLOT, StationFuel.useOne(own, rest -> StationFuel.drop(level(), this.worldPosition, rest)));
                this.heat += burnTime;
            }
            setChanged();
        }
        return true;
    }

    private boolean takeExternalFuel() {
        final ServerLevel world = level();
        for (final BlockPos pos : this.network.heatSources()) {
            final HeatSource source = world.isLoaded(pos) ? HeatSource.find(world, pos, world.getBlockState(pos)).orElse(null) : null;
            final int burnTime = source == null ? 0 : source.peekFuel(world, pos).getBurnTime(RecipeType.SMELTING);
            if (burnTime > 0) {
                source.takeFuel(world, pos);
                this.heat += burnTime;
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyHeat() {
        final ServerLevel world = level();
        return isFuelFree() || driveState() == Drive.State.TURNING || this.heat >= heatPerBlock() || hasOwnFuel() || hasLiquidFuel() || isBesideFire() || this.network.heatSources().stream()
                .anyMatch(pos -> world.isLoaded(pos) && HeatSource.find(world, pos, world.getBlockState(pos)).filter(source -> !source.peekFuel(world, pos).isEmpty()).isPresent());
    }

    // Chunks

    /** Whether the block can be placed as far as its chunk is concerned. Otherwise it asks for the chunk and does not wait. */
    private boolean isReady(final BlockPos pos, final Map<Item, Integer> cost) {
        final boolean loaded = level().isLoaded(pos);
        if (ServerConfig.KEEP_LOADED.get() && (this.ticks - this.lastProgress < CHUNK_TICKS || !loaded && canGoOn(cost))) {
            hold(ChunkPos.asLong(pos));
        }
        return loaded;
    }

    private boolean canGoOn(final Map<Item, Integer> cost) {
        final boolean possible = hasAnyHeat()
                && cost.entrySet().stream().allMatch(entry -> this.network.extract(level(), entry.getKey(), entry.getValue(), true) >= entry.getValue()
                        || entry.getValue() == 1 && plugWith(StationRules.liquidIn(entry.getKey())) != null);
        if (possible) {
            this.lastProgress = this.ticks;
        }
        return possible;
    }

    private void hold(final long chunk) {
        if (this.heldLast != null && this.heldLast == chunk) {
            return;
        }
        this.heldLast = chunk;
        // Used again, so it goes to the end of the line.
        final boolean known = this.chunks.remove(chunk);
        this.chunks.add(chunk);
        if (!known) {
            force(chunk, true);
        }
        while (this.chunks.size() > MAX_CHUNKS + this.network.chunks().size()) {
            final long oldest = this.chunks.iterator().next();
            this.chunks.remove(oldest);
            if (isOwn(oldest)) {
                this.chunks.add(oldest); // without its own chunk it would stop, and nobody would be there to wake it up
                this.heldLast = oldest;
            } else {
                force(oldest, false);
            }
        }
    }

    /** Whether the station itself or a part of its network is there. */
    private boolean isOwn(final long chunk) {
        return chunk == ChunkPos.asLong(this.worldPosition) || this.network.chunks().contains(chunk);
    }

    private void force(final long chunk, final boolean add) {
        StationContent.CHUNKS.forceChunk(level(), this.worldPosition, ChunkPos.getX(chunk), ChunkPos.getZ(chunk), add, false);
    }

    private void releaseChunks() {
        this.chunks.forEach(chunk -> force(chunk, false));
        this.chunks.clear();
        this.heldLast = null;
    }

    /** A station that works keeps itself and its network loaded too. */
    private void updateChunks() {
        final boolean working = this.job != null && !this.job.paused && ServerConfig.KEEP_LOADED.get() && this.ticks - this.lastProgress < CHUNK_TICKS;
        if (working) {
            if (this.ticks % RESCAN_TICKS == 1 || this.chunks.isEmpty()) {
                hold(ChunkPos.asLong(this.worldPosition));
                this.network.chunks().forEach(this::hold);
            }
        } else if (!this.chunks.isEmpty()) {
            releaseChunks();
        } else if (!this.ownChunkChecked) {
            force(ChunkPos.asLong(this.worldPosition), false); // may be left from before a restart
        }
        this.ownChunkChecked = true;
    }

    // What players see

    /** The cables follow the look of the station. Between two stations they stay as they are. */
    private void refreshCables(final long deadline) {
        if (this.refreshLeft <= 0) {
            return;
        }
        final int size = this.network.cables().size();
        this.refreshLeft = this.network.conflict() == null ? Math.min(this.refreshLeft, size) : 0;
        while (this.refreshLeft > 0) {
            this.refreshAt = this.refreshAt < size ? this.refreshAt : 0;
            refresh(this.network.cables().get(this.refreshAt++));
            this.refreshLeft--;
            if (System.nanoTime() > deadline) {
                return;
            }
        }
        if (this.network.conflict() != null) {
            return;
        }
        final Skin skin = getBlockState().getValue(StationBlock.SKIN);
        for (final BlockPos pos : Iterables.concat(this.network.drives(), this.network.plugs())) {
            if (!this.level.isLoaded(pos)) {
                continue;
            }
            final BlockState state = this.level.getBlockState(pos);
            if ((state.getBlock() instanceof Drive || state.getBlock() instanceof PlugBlock) && state.hasProperty(StationBlock.SKIN) && state.getValue(StationBlock.SKIN) != skin) {
                this.level.setBlock(pos, state.setValue(StationBlock.SKIN, skin), FLAGS);
            }
        }
    }

    private void refresh(final BlockPos pos) {
        final BlockState state = this.network.isCable(pos) && this.level.isLoaded(pos) ? this.level.getBlockState(pos) : null;
        if (state != null && state.getBlock() instanceof CableBlock) {
            final BlockState wanted = CableBlock.connected(this.level, pos, state).setValue(StationBlock.SKIN, getBlockState().getValue(StationBlock.SKIN));
            if (wanted != state) {
                this.level.setBlock(pos, wanted, FLAGS);
            }
        }
    }

    private void showLight() {
        if (getBlockState().getValue(StationBlock.LIGHT) != this.status.light) {
            this.level.setBlock(this.worldPosition, getBlockState().setValue(StationBlock.LIGHT, this.status.light), Block.UPDATE_ALL);
        }
    }

    /** Tells where the next block goes, so that the head gets there just when the block appears. */
    private void updateFrame() {
        if (this.job == null || !this.job.isReady() || this.job.isComplete()) {
            return;
        }
        final BlockPos next = this.status == StationStatus.CLEARING ? this.concerned
                : this.job.data.position(this.job.order[this.job.cursor]).offset(this.job.origin);
        final int speed = ServerConfig.blocksPerSecond(level(this.items));
        if (this.lastFrame == null || !this.lastFrame.head().equals(next) || this.ticks % FRAME_REFRESH_TICKS == 0) {
            sendFrame(next, Math.max(1, 20 / speed));
        }
    }

    private void sendFrame(final BlockPos head, final int travelTicks) {
        if (this.job == null || !this.job.isReady()) {
            return;
        }
        final Vec3i size = new Vec3i(this.job.data.getWidth(), this.job.data.getHeight(), this.job.data.getLength());
        final BlockPos origin = this.job.origin;
        this.lastFrame = new StationNetwork.Frame(this.worldPosition, origin, size, getBlockState().getValue(StationBlock.SKIN), head, travelTicks);
        for (final ServerPlayer player : level().players()) {
            final double x = Math.max(0, Math.max(origin.getX() - player.getX(), player.getX() - origin.getX() - size.getX()));
            final double z = Math.max(0, Math.max(origin.getZ() - player.getZ(), player.getZ() - origin.getZ() - size.getZ()));
            if (x * x + z * z < FRAME_RANGE * FRAME_RANGE && player.connection.hasChannel(StationNetwork.Frame.TYPE)) {
                PacketDistributor.sendToPlayer(player, this.lastFrame);
            }
        }
    }

    StationNetwork.Status describe(final int containerId) {
        final boolean ready = this.job != null && this.job.isReady();
        final int perBlock = heatPerBlock();
        return new StationNetwork.Status(containerId, this.status, this.job == null ? "" : this.job.name, this.concerned,
                this.status == StationStatus.NO_MATERIAL ? this.missing : Items.AIR, ready ? this.job.cursor : 0, ready ? this.job.order.length : 0,
                this.job == null ? 0 : this.job.skipped, perBlock == 0 ? 0 : this.heat / perBlock,
                ServerConfig.blocksPerSecond(level(this.items)), this.network.cables().size(), this.network.chests().size(), this.network.heatSources().size(),
                this.mode, this.protect, this.job != null && this.job.skipping, isFuelFree(), driveState(), hasAnyHeat(), this.network.plugs().size(), hasLiquidFuel());
    }

    void countMaterials() {
        if (this.materialsCountedAt == this.ticks) {
            return; // several players are looking at the same menu
        }
        this.materialsCountedAt = this.ticks;
        if (this.job == null || !this.job.isReady()) {
            this.materials = null;
            return;
        }
        if (this.materials == null || !this.materials.isFor(this.job)) {
            this.materials = new MaterialCount(this.job);
        }
        this.materials.proceed(level());
    }

    StationNetwork.Materials describeMaterials(final int containerId) {
        final Map<Item, Integer> available = countItems();
        final Map<Item, Integer> needed = this.materials == null ? available : this.materials.get();
        return new StationNetwork.Materials(containerId, needed.keySet().stream().limit(MAX_MATERIALS)
                .map(item -> new StationNetwork.Material(item, this.materials == null ? 0 : needed.get(item), available.getOrDefault(item, 0))).toList());
    }

    @Override
    public Component getDisplayName() {
        return StationContent.STATION.get().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(final int id, final Inventory inventory, final Player player) {
        this.lastProgress = this.ticks; // a print far away that waits gets its chunks once more
        this.retryAt = 0;
        return new StationMenu(id, inventory, this);
    }

    // Saving

    @Override
    protected void saveAdditional(final CompoundTag tag, final HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("items", this.items.serializeNBT(registries));
        tag.putInt("heat", this.heat);
        tag.putInt("heatRest", this.heatRest);
        tag.putString("mode", this.mode.name());
        tag.putBoolean("protect", this.protect);
        if (this.owner != null) {
            tag.putUUID("owner", this.owner);
        }
        if (this.job != null) {
            tag.put("job", this.job.save(this.level instanceof ServerLevel serverLevel && !serverLevel.getServer().isRunning()));
        }
    }

    @Override
    protected void loadAdditional(final CompoundTag tag, final HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items.deserializeNBT(registries, tag.getCompound("items"));
        this.heat = Math.max(0, tag.getInt("heat"));
        this.heatRest = Math.max(0, tag.getInt("heatRest"));
        this.mode = Arrays.stream(ReplaceMode.values()).filter(value -> value.name().equals(tag.getString("mode"))).findFirst().orElse(ReplaceMode.KEEP_SOLID);
        this.protect = !tag.contains("protect") || tag.getBoolean("protect");
        this.owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        this.job = tag.contains("job") ? PrintJob.load(tag.getCompound("job")) : null;
    }

    @Override
    protected void collectImplicitComponents(final DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (this.heat > 0) {
            components.set(StationContent.HEAT.get(), this.heat);
        }
    }

    @Override
    protected void applyImplicitComponents(final DataComponentInput input) {
        super.applyImplicitComponents(input);
        this.heat = input.getOrDefault(StationContent.HEAT.get(), 0);
    }

    @Override
    public void removeComponentsFromTag(final CompoundTag tag) {
        tag.remove("heat");
        tag.remove("heatRest");
    }
}
