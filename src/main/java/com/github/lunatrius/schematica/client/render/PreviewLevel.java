package com.github.lunatrius.schematica.client.render;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.github.lunatrius.schematica.client.LayerMode;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.schematic.Schematic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;

import org.jetbrains.annotations.Nullable;

/**
 * A world that has nothing in it but the placed schematic, at the place where it will be. Block entities and entities of
 * the preview live here. They find their neighbours, and renderers that leave the work to Flywheel in the world of the
 * game do it themselves in any other one. Nothing can be changed in here.
 */
public final class PreviewLevel extends Level {
    /** Set when a block entity was asked for on another thread before it was there. */
    private static final ThreadLocal<boolean[]> MISSED = ThreadLocal.withInitial(() -> new boolean[1]);

    private final ClientLevel real;
    private final Schematic schematic;
    private final BlockPos origin;
    private final Map<BlockPos, CompoundTag> multiblocks;
    private volatile LayerMode layerMode;
    private volatile int layer;
    private final Map<BlockPos, BlockEntity> blockEntities = new ConcurrentHashMap<>();
    /** Those that cannot be made. */
    private final Set<BlockPos> failed = ConcurrentHashMap.newKeySet();
    /** Those that another thread asked for. */
    private final Set<BlockPos> wanted = ConcurrentHashMap.newKeySet();
    private final ChunkSource chunks = new Chunks();
    /** How many block entities were made, or tried to. */
    private int created;

    /** @param before for the same schematic at another place, if there is one */
    PreviewLevel(final ClientLevel real, final Placement placement, @Nullable final PreviewLevel before) {
        super((WritableLevelData) real.getLevelData(), real.dimension(), real.registryAccess(), real.dimensionTypeRegistration(), real.getProfilerSupplier(),
                true, false, 0, 0);
        this.real = real;
        this.schematic = placement.getSchematic();
        this.origin = placement.getOrigin();
        this.multiblocks = before != null && before.schematic == this.schematic ? before.multiblocks : MultiblockTags.join(this.schematic.getBlockEntities());
        showLayers(placement);
    }

    void showLayers(final Placement placement) {
        this.layerMode = placement.getLayerMode();
        this.layer = placement.getLayer();
    }

    BlockPos getOrigin() {
        return this.origin;
    }

    Schematic getSchematic() {
        return this.schematic;
    }

    // Blocks

    @Override
    public BlockState getBlockState(final BlockPos pos) {
        final int y = pos.getY() - this.origin.getY();
        return this.layerMode.shows(y, this.layer) ? this.schematic.getBlockState(pos.getX() - this.origin.getX(), y, pos.getZ() - this.origin.getZ())
                : Blocks.AIR.defaultBlockState();
    }

    @Override
    public FluidState getFluidState(final BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(final BlockPos pos) {
        final BlockEntity found = this.blockEntities.get(pos);
        if (found != null) {
            return getBlockState(pos).isAir() ? null : found; // in a layer that is not shown
        }
        if (!getBlockState(pos).hasBlockEntity() || this.failed.contains(pos)) {
            return null;
        }
        if (Minecraft.getInstance().isSameThread()) {
            return create(pos.immutable());
        }
        this.wanted.add(pos.immutable());
        MISSED.get()[0] = true;
        return null;
    }

    @Nullable
    private BlockEntity create(final BlockPos pos) {
        this.created++;
        this.wanted.remove(pos);
        final BlockPos local = pos.subtract(this.origin);
        final BlockState state = getBlockState(pos);
        if (!state.hasBlockEntity()) {
            return null; // its layer was hidden in the meantime
        }
        // So that one that looks around while it is made does not begin again.
        this.failed.add(pos);
        try {
            final CompoundTag tag = this.multiblocks.getOrDefault(local, this.schematic.getBlockEntities().get(local));
            BlockEntity blockEntity = tag == null ? null : BlockEntity.loadStatic(pos, state, MultiblockTags.at(tag, pos, this.origin), registryAccess());
            if (blockEntity == null && state.getBlock() instanceof EntityBlock block) {
                blockEntity = block.newBlockEntity(pos, state);
            }
            if (blockEntity != null) {
                blockEntity.setLevel(this);
                this.blockEntities.put(pos, blockEntity);
                this.failed.remove(pos);
            }
            return blockEntity;
        } catch (final RuntimeException | LinkageError e) {
            StandIns.fallBack(state, "its block entity failed", e);
            this.blockEntities.remove(pos);
            return null;
        }
    }

    int countCreated() {
        return this.created;
    }

    /** Makes the block entities that another thread asked for. Returns false when there was no time for all. */
    boolean createWanted(final long deadline) {
        for (final BlockPos pos : List.copyOf(this.wanted)) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            create(pos);
        }
        return true;
    }

    /** Forgets, on this thread, what was missing before. */
    static void forgetMissed() {
        MISSED.get()[0] = false;
    }

    static boolean hasMissed() {
        return MISSED.get()[0];
    }

    @Override
    public boolean setBlock(final BlockPos pos, final BlockState state, final int flags, final int recursionLeft) {
        return false;
    }

    @Override
    public boolean removeBlock(final BlockPos pos, final boolean isMoving) {
        return false;
    }

    @Override
    public boolean destroyBlock(final BlockPos pos, final boolean dropBlock, @Nullable final Entity entity, final int recursionLeft) {
        return false;
    }

    @Override
    public void setBlockEntity(final BlockEntity blockEntity) {}

    @Override
    public void removeBlockEntity(final BlockPos pos) {}

    @Override
    public void blockEntityChanged(final BlockPos pos) {}

    @Override
    public void sendBlockUpdated(final BlockPos pos, final BlockState oldState, final BlockState newState, final int flags) {}

    @Override
    public void updateNeighborsAt(final BlockPos pos, final Block block) {}

    @Override
    public void updateNeighbourForOutputSignal(final BlockPos pos, final Block block) {}

    @Override
    public void destroyBlockProgress(final int breakerId, final BlockPos pos, final int progress) {}

    @Override
    public boolean isLoaded(final BlockPos pos) {
        return true;
    }

    @Override
    public int getHeight(final Heightmap.Types type, final int x, final int z) {
        return getMinBuildHeight();
    }

    // Light and colours

    @Override
    public float getShade(final Direction direction, final boolean shade) {
        return this.real.getShade(direction, shade);
    }

    @Override
    public int getBlockTint(final BlockPos pos, final ColorResolver resolver) {
        return this.real.getBlockTint(pos, resolver);
    }

    @Override
    public int getBrightness(final LightLayer type, final BlockPos pos) {
        return type == LightLayer.SKY ? 15 : 0;
    }

    @Override
    public int getRawBrightness(final BlockPos pos, final int amount) {
        return 15;
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return this.real.getLightEngine();
    }

    @Override
    public Holder<Biome> getBiome(final BlockPos pos) {
        return this.real.getBiome(pos);
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(final int x, final int y, final int z) {
        return this.real.getUncachedNoiseBiome(x, y, z);
    }

    // What belongs to the game

    @Override
    public TickRateManager tickRateManager() {
        return this.real.tickRateManager();
    }

    @Override
    public RecipeManager getRecipeManager() {
        return this.real.getRecipeManager();
    }

    @Override
    public Scoreboard getScoreboard() {
        return this.real.getScoreboard();
    }

    @Override
    public PotionBrewing potionBrewing() {
        return this.real.potionBrewing();
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return this.real.enabledFeatures();
    }

    @Nullable
    @Override
    public MapItemSavedData getMapData(final MapId id) {
        return this.real.getMapData(id);
    }

    @Override
    public void setMapData(final MapId id, final MapItemSavedData data) {}

    @Override
    public MapId getFreeMapId() {
        return new MapId(0);
    }

    @Override
    public float getDayTimeFraction() {
        return this.real.getDayTimeFraction();
    }

    @Override
    public void setDayTimeFraction(final float fraction) {}

    @Override
    public float getDayTimePerTick() {
        return this.real.getDayTimePerTick();
    }

    @Override
    public void setDayTimePerTick(final float amount) {}

    // Nothing happens in here

    @Override
    public ChunkSource getChunkSource() {
        return this.chunks;
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks() {
        return BlackholeTickAccess.emptyLevelList();
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks() {
        return BlackholeTickAccess.emptyLevelList();
    }

    @Override
    public void playSeededSound(@Nullable final Player player, final double x, final double y, final double z, final Holder<SoundEvent> sound,
            final SoundSource source, final float volume, final float pitch, final long seed) {}

    @Override
    public void playSeededSound(@Nullable final Player player, final Entity entity, final Holder<SoundEvent> sound,
            final SoundSource source, final float volume, final float pitch, final long seed) {}

    @Override
    public void levelEvent(@Nullable final Player player, final int type, final BlockPos pos, final int data) {}

    @Override
    public void gameEvent(final Holder<GameEvent> event, final Vec3 pos, final GameEvent.Context context) {}

    @Override
    public List<? extends Player> players() {
        return List.of();
    }

    @Override
    public boolean addFreshEntity(final Entity entity) {
        return false;
    }

    @Nullable
    @Override
    public Entity getEntity(final int id) {
        return null;
    }

    @Override
    protected LevelEntityGetter<Entity> getEntities() {
        return NoEntities.INSTANCE;
    }

    @Override
    public String gatherChunkSourceStats() {
        return "";
    }

    /** The blocks do not come from chunks, but some code asks for them all the same. */
    private final class Chunks extends ChunkSource {
        @Override
        public ChunkAccess getChunk(final int x, final int z, final ChunkStatus status, final boolean requireChunk) {
            return new EmptyLevelChunk(PreviewLevel.this, new ChunkPos(x, z), registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS));
        }

        @Override
        public void tick(final BooleanSupplier hasTimeLeft, final boolean tickChunks) {}

        @Override
        public String gatherStats() {
            return "";
        }

        @Override
        public int getLoadedChunksCount() {
            return 0;
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return PreviewLevel.this.real.getLightEngine();
        }

        @Override
        public Level getLevel() {
            return PreviewLevel.this;
        }
    }

    private enum NoEntities implements LevelEntityGetter<Entity> {
        INSTANCE;

        @Nullable
        @Override
        public Entity get(final int id) {
            return null;
        }

        @Nullable
        @Override
        public Entity get(final UUID uuid) {
            return null;
        }

        @Override
        public Iterable<Entity> getAll() {
            return List.of();
        }

        @Override
        public <U extends Entity> void get(final EntityTypeTest<Entity, U> test, final AbortableIterationConsumer<U> consumer) {}

        @Override
        public void get(final AABB box, final Consumer<Entity> consumer) {}

        @Override
        public <U extends Entity> void get(final EntityTypeTest<Entity, U> test, final AABB box, final AbortableIterationConsumer<U> consumer) {}
    }
}
