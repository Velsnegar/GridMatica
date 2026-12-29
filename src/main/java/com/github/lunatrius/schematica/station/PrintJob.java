package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.ModdedBlocks;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** One print of a station: what, where, for whom, and how far it is. The blocks are in a file of their own. */
final class PrintJob {
    /** Large schematics take much memory while they are prepared, so all of them wait in one line. */
    static final Executor PREPARER = Executors.newSingleThreadExecutor(task -> {
        final Thread thread = new Thread(task, "GridMatica prints");
        thread.setDaemon(true);
        return thread;
    });
    /** Different each time the game starts. */
    private static final UUID SESSION = UUID.randomUUID();
    /** The game saves everything every 6000 ticks, so what is older than this is surely in the world. */
    private static final int SAVED_AFTER_TICKS = 6600;
    private static final int MARK_TICKS = 200;
    /** The files of prints that are over, and since when. After a crash the world may be older than the end of the print. */
    private static final Map<UUID, Integer> ENDED = new HashMap<>();

    final UUID id;
    final String name;
    final BlockPos origin;
    final UUID player;
    final String playerName;
    final GameProfile profile;
    /** The block to place for each one of the schematic. */
    private final Map<BlockState, BlockState> targets = new IdentityHashMap<>();
    /** What is copied into the machines, by index, as soon as somebody asked for it. */
    private final Int2ObjectMap<ModdedBlocks.Settings> settings = new Int2ObjectOpenHashMap<>();
    /** Whether that player could place command blocks. */
    final boolean operator;
    /** How many places of the order are done. */
    int cursor;
    /** Leaves out every block that cannot be placed, instead of waiting for it. */
    boolean skipping;
    /** Where it is with clearing the area. Not saved, because looking at a cleared place again takes hardly any time. */
    @Nullable
    ClearOrder clearing;
    /** After a crash, the places before this one are looked at again, because the world may be older than the print. */
    int checkUntil;
    /** Everything before this place was in the world long enough to be saved. */
    private int safe;
    /** Where the print was at which tick. */
    private final ArrayDeque<int[]> marks = new ArrayDeque<>();
    int skipped;
    int placed;
    boolean paused;
    /** Both are missing until the file is read. */
    @Nullable
    PrintData data;
    @Nullable
    int[] order;

    PrintJob(final UUID id, final String name, final BlockPos origin, final UUID player, final String playerName, final boolean operator) {
        this.id = id;
        this.name = name;
        this.origin = origin;
        this.player = player;
        this.playerName = playerName;
        this.profile = new GameProfile(player, playerName);
        this.operator = operator;
    }

    BlockState target(final BlockState original) {
        return this.targets.computeIfAbsent(original, key -> PrintRules.lasting(StationRules.withoutExtras(PrintRules.target(key))));
    }

    /** Null for signs and for everything else that has no settings. */
    @Nullable
    ModdedBlocks.Settings settings(final ServerLevel level, final int index) {
        final CompoundTag tag = this.data.getTag(index);
        final BlockState state = target(this.data.getBlockState(index));
        if (tag == null || state.getBlock() instanceof SignBlock || Belts.isBelt(state)) {
            return null;
        }
        return this.settings.computeIfAbsent(index, key -> BlockSettings.of(level, this.data.position(index).offset(this.origin), state, tag));
    }

    boolean isChecking() {
        return this.cursor < this.checkUntil;
    }

    /** Remembers how far the print was some minutes ago. */
    void mark(final int tick) {
        if (this.marks.isEmpty()) {
            this.marks.add(new int[] { tick, this.safe });
        } else if (tick - this.marks.getLast()[0] >= MARK_TICKS) {
            this.marks.add(new int[] { tick, this.cursor });
        }
        while (tick - this.marks.getFirst()[0] >= SAVED_AFTER_TICKS && this.marks.size() > 1) {
            this.safe = this.marks.removeFirst()[1];
        }
    }

    boolean isReady() {
        return this.order != null;
    }

    boolean isComplete() {
        return this.cursor >= this.order.length;
    }

    /** @param stopping whether the game is being closed, so that the whole world is saved together with this */
    CompoundTag save(final boolean stopping) {
        final CompoundTag tag = new CompoundTag();
        tag.putBoolean("clean", stopping);
        tag.putUUID("session", SESSION);
        tag.putInt("safe", this.safe);
        tag.putInt("checkUntil", this.checkUntil);
        tag.putBoolean("operator", this.operator);
        tag.putUUID("id", this.id);
        tag.putString("name", this.name);
        tag.put("origin", NbtUtils.writeBlockPos(this.origin));
        tag.putUUID("player", this.player);
        tag.putString("playerName", this.playerName);
        tag.putBoolean("skipping", this.skipping);
        tag.putInt("cursor", this.cursor);
        tag.putInt("skipped", this.skipped);
        tag.putInt("placed", this.placed);
        tag.putBoolean("paused", this.paused);
        return tag;
    }

    @Nullable
    static PrintJob load(final CompoundTag tag) {
        final BlockPos origin = NbtUtils.readBlockPos(tag, "origin").orElse(null);
        if (origin == null || !tag.hasUUID("id") || !tag.hasUUID("player")) {
            return null;
        }
        final PrintJob job = new PrintJob(tag.getUUID("id"), tag.getString("name"), origin, tag.getUUID("player"), tag.getString("playerName"), tag.getBoolean("operator"));
        job.skipping = tag.getBoolean("skipping");
        job.cursor = Math.max(0, tag.getInt("cursor"));
        job.checkUntil = tag.getInt("checkUntil");
        job.safe = tag.contains("safe") ? Math.clamp(tag.getInt("safe"), 0, job.cursor) : job.cursor;
        final boolean together = tag.getBoolean("clean") || tag.hasUUID("session") && tag.getUUID("session").equals(SESSION);
        if (tag.getBoolean("clean")) {
            job.safe = job.cursor;
        } else if (!together) {
            job.checkUntil = Math.max(job.checkUntil, job.cursor);
            job.cursor = job.safe;
        }
        job.skipped = tag.getInt("skipped");
        job.placed = tag.getInt("placed");
        job.paused = tag.getBoolean("paused");
        return job;
    }

    private static Path file(final MinecraftServer server, final UUID id) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("neomatica_prints").resolve(id + ".bin");
    }

    static void write(final MinecraftServer server, final UUID id, final byte[] bytes) throws IOException {
        final Path path = file(server, id);
        Files.createDirectories(path.getParent());
        Files.write(path, bytes);
    }

    /** Deletes the file as soon as the world without this print is surely saved. */
    void end(final MinecraftServer server) {
        ENDED.put(this.id, server.getTickCount());
    }

    /** @param stopped whether the world was saved as a whole just now */
    static void deleteEnded(final MinecraftServer server, final boolean stopped) {
        ENDED.entrySet().removeIf(ended -> {
            if (!stopped && server.getTickCount() - ended.getValue() < SAVED_AFTER_TICKS) {
                return false;
            }
            deleteFile(server, ended.getKey());
            return true;
        });
    }

    /** What it built stays. */
    void deleteFile(final MinecraftServer server) {
        deleteFile(server, this.id);
    }

    private static void deleteFile(final MinecraftServer server, final UUID id) {
        final Path path = file(server, id);
        final Runnable deletion = () -> {
            try {
                Files.deleteIfExists(path);
            } catch (final IOException e) {
                Schematica.LOGGER.warn("Cannot delete {}", path, e);
            }
        };
        if (server.isStopped()) {
            deletion.run(); // a dedicated server has closed its thread pools by now
        } else {
            Util.ioPool().execute(deletion);
        }
    }

    /** Reads the file on another thread. */
    CompletableFuture<Loaded> read(final MinecraftServer server) {
        ENDED.remove(this.id); // a station that was carried away goes on with it
        final Path path = file(server, this.id);
        return CompletableFuture.supplyAsync(() -> {
            try {
                // Already checked when it came in, and the limit may have been lowered since.
                final PrintData read = PrintData.decode(Files.readAllBytes(path), Integer.MAX_VALUE);
                return new Loaded(read, PrintOrder.compute(read, this.origin));
            } catch (final IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, PREPARER);
    }

    record Loaded(PrintData data, int[] order) {}
}
