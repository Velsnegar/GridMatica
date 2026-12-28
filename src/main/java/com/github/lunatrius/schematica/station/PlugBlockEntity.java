package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.config.ServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import javax.annotation.Nullable;

/**
 * Takes liquid for the station out of the tank in front of it. What comes through a pipe waits in a small buffer. Everything
 * goes through that buffer, so that no more is ever used than a tank has really given. It holds some buckets, because a pump
 * brings a block of liquid much more slowly than the station can place it.
 */
public class PlugBlockEntity extends BlockEntity {
    private static final int BUCKET = FluidType.BUCKET_VOLUME;
    /** Burnt at once, so that a tank does not have to tell its players about each block. The heat is kept. */
    private static final int BURNT_AT_ONCE = 100;
    private static final int VIEW_TICKS = 10;
    /** How long to show what was turned away. */
    private static final int REFUSED_TICKS = 100;
    /** Of a storage with very many kinds only the first ones count. */
    private static final int MAX_TANKS = 64;

    private FluidStack buffer = FluidStack.EMPTY;
    private final IFluidHandler input = new Input();
    @Nullable
    private BlockCapabilityCache<IFluidHandler, Direction> front;
    /** What a pipe wanted to give, but nobody needs. */
    private FluidStack refused = FluidStack.EMPTY;
    private long refusedAt;
    private PlugView view = PlugView.EMPTY;

    public PlugBlockEntity(final BlockPos pos, final BlockState state) {
        super(StationContent.PLUG_ENTITY.get(), pos, state);
    }

    private Direction facing() {
        return getBlockState().getValue(PlugBlock.FACING);
    }

    /** For pipes, on its front. */
    IFluidHandler getInput() {
        return this.input;
    }

    @Nullable
    static IFluidHandler input(final PlugBlockEntity plug, @Nullable final Direction side) {
        return side == null || side == plug.facing() ? plug.input : null;
    }

    /** Of another mod, or null. */
    @Nullable
    private IFluidHandler tank() {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return null;
        }
        final Direction facing = facing();
        final BlockPos pos = this.worldPosition.relative(facing);
        if (this.front == null || !this.front.pos().equals(pos)) {
            this.front = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, serverLevel, pos, facing.getOpposite());
        }
        final IFluidHandler tank = this.front.getCapability();
        return tank instanceof Input ? null : tank;
    }

    private static int capacity() {
        return ServerConfig.LIQUID_BUFFER.get();
    }

    private static boolean isUseful(final FluidStack liquid) {
        return LiquidFuel.isMaterial(liquid) || LiquidFuel.ticks(liquid) > 0;
    }

    private static boolean gives(final IFluidHandler tank, final FluidStack liquid) {
        // A cauldron gives all or nothing.
        return !tank.drain(liquid.copyWithAmount(BURNT_AT_ONCE), FluidAction.SIMULATE).isEmpty()
                || !tank.drain(liquid.copyWithAmount(BUCKET), FluidAction.SIMULATE).isEmpty();
    }

    /** The one liquid of this plug. The amount means nothing. Empty if the station can take nothing. */
    private FluidStack liquid() {
        if (!this.buffer.isEmpty()) {
            return this.buffer;
        }
        final IFluidHandler tank = tank();
        for (int i = 0; tank != null && i < Math.min(MAX_TANKS, tank.getTanks()); i++) {
            final FluidStack liquid = tank.getFluidInTank(i);
            if (!liquid.isEmpty() && isUseful(liquid) && gives(tank, liquid)) {
                return liquid;
            }
        }
        return FluidStack.EMPTY;
    }

    /** How much of its liquid there is, but no more than asked for. */
    private int available(final FluidStack liquid, final int wanted) {
        final int own = Math.min(wanted, this.buffer.getAmount());
        final IFluidHandler tank = own < wanted ? tank() : null;
        return tank == null ? own : own + Math.min(wanted - own, tank.drain(liquid.copyWithAmount(wanted - own), FluidAction.SIMULATE).getAmount());
    }

    /** Fills the buffer from the tank up to that amount, if there is so much. */
    private void load(final FluidStack liquid, final int wanted) {
        final int missing = wanted - this.buffer.getAmount();
        final IFluidHandler tank = missing > 0 ? tank() : null;
        if (tank == null) {
            return;
        }
        FluidStack got = tank.drain(liquid.copyWithAmount(missing), FluidAction.EXECUTE);
        if (got.isEmpty() && this.buffer.isEmpty() && missing < BUCKET) {
            got = tank.drain(liquid.copyWithAmount(BUCKET), FluidAction.EXECUTE);
        }
        if (got.isEmpty()) {
            return;
        }
        if (this.buffer.isEmpty()) {
            this.buffer = got.copy();
        } else if (FluidStack.isSameFluidSameComponents(this.buffer, got)) {
            this.buffer.grow(got.getAmount());
        } else {
            tank.fill(got, FluidAction.EXECUTE); // that is not what it was asked for
        }
        setChanged();
    }

    private void use(final int amount) {
        this.buffer.shrink(amount);
        if (this.buffer.isEmpty()) {
            this.buffer = FluidStack.EMPTY;
        }
        setChanged();
    }

    // For the station

    boolean isOn(final BlockPos station) {
        return this.worldPosition.relative(facing(), -1).equals(station);
    }

    boolean hasFuel() {
        return LiquidFuel.ticks(liquid()) > 0;
    }

    /** Uses up as much liquid as is needed for that many ticks, or a bit more. Returns thousandths of the ticks it gave. */
    long burn(final int ticksWanted) {
        final long begin = Perf.begin();
        final FluidStack liquid = liquid().copy();
        final int ticks = LiquidFuel.ticks(liquid);
        long burnt = 0;
        if (ticks > 0) {
            final int wanted = (int) Mth.clamp(ticksWanted * 1000L / ticks + 1, BURNT_AT_ONCE, BUCKET);
            load(liquid, wanted);
            final int used = Math.min(wanted, this.buffer.getAmount());
            burnt = (long) used * ticks;
            use(used);
        }
        Perf.LIQUID.end(begin);
        return burnt;
    }

    /** Whether it has enough of that liquid for a block. */
    boolean hasBlockOf(final Fluid fluid) {
        final FluidStack liquid = liquid();
        return isLiquid(liquid, fluid) && available(liquid, BUCKET) >= BUCKET;
    }

    /** Whether it is there for that liquid, even if there is too little of it now. */
    boolean isFor(final Fluid fluid) {
        return isLiquid(liquid(), fluid);
    }

    private static boolean isLiquid(final FluidStack liquid, final Fluid fluid) {
        return LiquidFuel.isMaterial(liquid) && LiquidFuel.source(liquid.getFluid()) == LiquidFuel.source(fluid);
    }

    /** Takes the liquid for one block into the buffer. Nothing is lost if the block cannot be placed after all. */
    boolean prepareBlock() {
        load(liquid().copy(), BUCKET);
        return this.buffer.getAmount() >= BUCKET;
    }

    void useBlock() {
        use(BUCKET);
    }

    /** For the list of materials: the bucket with that liquid, and how many there are. */
    FluidStack material() {
        final FluidStack liquid = liquid();
        if (!LiquidFuel.isMaterial(liquid)) {
            return FluidStack.EMPTY;
        }
        final int amount = amount(liquid);
        return amount == 0 ? FluidStack.EMPTY : liquid.copyWithAmount(amount);
    }

    /** In the plug and in the tank, as far as the tank tells. */
    private int amount(final FluidStack liquid) {
        long amount = this.buffer.getAmount();
        final IFluidHandler tank = tank();
        for (int i = 0; tank != null && i < Math.min(MAX_TANKS, tank.getTanks()); i++) {
            final FluidStack there = tank.getFluidInTank(i);
            amount += FluidStack.isSameFluidSameComponents(there, liquid) ? there.getAmount() : 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, amount);
    }

    // For players

    public PlugView getView() {
        return this.view;
    }

    void serverTick() {
        if (this.level.getGameTime() % VIEW_TICKS == Math.floorMod(this.worldPosition.hashCode(), VIEW_TICKS)) {
            final long begin = Perf.begin();
            updateView();
            Perf.LIQUID.end(begin);
        }
    }

    void updateView() {
        final PlugView now = look();
        if (!now.matches(this.view)) {
            this.view = now;
            this.level.sendBlockUpdated(this.worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private PlugView look() {
        final boolean fixed = this.level.getBlockState(this.worldPosition.relative(facing(), -1)).getBlock() instanceof StationBlock;
        final IFluidHandler tank = tank();
        FluidStack liquid = liquid();
        boolean locked = false;
        boolean turnedAway = false;
        for (int i = 0; liquid.isEmpty() && tank != null && i < Math.min(MAX_TANKS, tank.getTanks()); i++) {
            liquid = tank.getFluidInTank(i);
            locked = !liquid.isEmpty() && !gives(tank, liquid);
        }
        if (liquid.isEmpty() && !this.refused.isEmpty() && this.level.getGameTime() - this.refusedAt < REFUSED_TICKS) {
            liquid = this.refused;
            turnedAway = true;
        }
        if (liquid.isEmpty()) {
            return fixed ? PlugView.EMPTY : new PlugView(FluidStack.EMPTY, 0, 0, false, PlugView.Problem.NO_STATION);
        }
        final int ticks = LiquidFuel.ticks(liquid);
        final PlugView.Problem problem = !fixed ? PlugView.Problem.NO_STATION : locked ? PlugView.Problem.LOCKED : ticks > 0 ? PlugView.Problem.NONE
                : !ServerConfig.LIQUID_FUEL.get() ? PlugView.Problem.DISABLED : LiquidFuel.isBlocked(liquid) ? PlugView.Problem.BLOCKED : PlugView.Problem.COLD;
        long capacity = tank == null || turnedAway || !this.buffer.isEmpty() && !holds(tank, liquid) ? capacity() : 0;
        for (int i = 0; tank != null && capacity == 0 && i < Math.min(MAX_TANKS, tank.getTanks()); i++) {
            capacity = FluidStack.isSameFluidSameComponents(tank.getFluidInTank(i), liquid) ? tank.getTankCapacity(i) : 0;
        }
        return new PlugView(liquid.copyWithAmount(turnedAway ? liquid.getAmount() : Math.max(1, amount(liquid))), (int) Math.min(Integer.MAX_VALUE, capacity), ticks,
                LiquidFuel.isMaterial(liquid), problem);
    }

    private static boolean holds(final IFluidHandler tank, final FluidStack liquid) {
        for (int i = 0; i < Math.min(MAX_TANKS, tank.getTanks()); i++) {
            if (FluidStack.isSameFluidSameComponents(tank.getFluidInTank(i), liquid)) {
                return true;
            }
        }
        return false;
    }

    /** The buffer, as pipes and buckets see it. */
    private final class Input implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(final int tank) {
            return PlugBlockEntity.this.buffer.copy();
        }

        @Override
        public int getTankCapacity(final int tank) {
            return capacity();
        }

        @Override
        public boolean isFluidValid(final int tank, final FluidStack stack) {
            return isUseful(stack);
        }

        @Override
        public int fill(final FluidStack resource, final FluidAction action) {
            final FluidStack buffer = PlugBlockEntity.this.buffer;
            if (resource.isEmpty() || !isServer() || !buffer.isEmpty() && !FluidStack.isSameFluidSameComponents(buffer, resource)) {
                return 0;
            }
            if (!isUseful(resource)) {
                PlugBlockEntity.this.refused = resource.copyWithAmount(Math.min(BUCKET, resource.getAmount()));
                PlugBlockEntity.this.refusedAt = PlugBlockEntity.this.level.getGameTime();
                return 0;
            }
            final int filled = Math.max(0, Math.min(resource.getAmount(), capacity() - buffer.getAmount()));
            if (filled > 0 && action.execute()) {
                PlugBlockEntity.this.buffer = resource.copyWithAmount(buffer.getAmount() + filled);
                setChanged();
            }
            return filled;
        }

        @Override
        public FluidStack drain(final FluidStack resource, final FluidAction action) {
            return FluidStack.isSameFluidSameComponents(resource, PlugBlockEntity.this.buffer) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(final int maxDrain, final FluidAction action) {
            final int drained = Math.min(maxDrain, PlugBlockEntity.this.buffer.getAmount());
            if (drained <= 0 || !isServer()) {
                return FluidStack.EMPTY;
            }
            final FluidStack result = PlugBlockEntity.this.buffer.copyWithAmount(drained);
            if (action.execute()) {
                use(drained);
            }
            return result;
        }

        private boolean isServer() {
            return PlugBlockEntity.this.level instanceof ServerLevel;
        }
    }

    // Saving

    @Override
    protected void saveAdditional(final CompoundTag tag, final HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.buffer.isEmpty()) {
            tag.put("buffer", this.buffer.save(registries));
        }
    }

    @Override
    protected void loadAdditional(final CompoundTag tag, final HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.buffer = FluidStack.parseOptional(registries, tag.getCompound("buffer"));
        if (tag.contains("view")) {
            this.view = PlugView.load(registries, tag.getCompound("view"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
        final CompoundTag tag = super.getUpdateTag(registries);
        tag.put("view", this.view.save(registries));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    static FluidStack liquidIn(final ItemStack stack) {
        return stack.getOrDefault(StationContent.LIQUID.get(), SimpleFluidContent.EMPTY).copy();
    }

    @Override
    protected void collectImplicitComponents(final DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!this.buffer.isEmpty()) {
            components.set(StationContent.LIQUID.get(), SimpleFluidContent.copyOf(this.buffer));
        }
    }

    @Override
    protected void applyImplicitComponents(final DataComponentInput input) {
        super.applyImplicitComponents(input);
        this.buffer = input.getOrDefault(StationContent.LIQUID.get(), SimpleFluidContent.EMPTY).copy();
    }

    @Override
    public void removeComponentsFromTag(final CompoundTag tag) {
        tag.remove("buffer");
    }
}
