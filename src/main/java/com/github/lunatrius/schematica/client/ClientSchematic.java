package com.github.lunatrius.schematica.client;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.render.SchematicRenderer;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.schematic.LoadedSchematic;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.github.lunatrius.schematica.schematic.SchematicReader;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

/** The schematics that are placed in the world, and the one the player is working with. Only touched from the client thread. */
public final class ClientSchematic {
    private static final int SAVE_TICKS = 40;

    private static final List<Placement> PLACEMENTS = new ArrayList<>();
    @Nullable
    private static Placement active;
    /** The one the player worked with last in each dimension. */
    private static final Map<ResourceKey<Level>, Placement> LAST_ACTIVE = new HashMap<>();
    @Nullable
    private static ResourceKey<Level> dimension;
    /** Changes when the world is left, so that what is still being read for it is dropped. */
    private static int generation;

    /** Where the current ones are saved. */
    @Nullable
    private static String world;
    /** Saved ones that are not here yet, or whose file is gone. They must not get lost. */
    private static final List<HologramStore.Saved> MISSING = new ArrayList<>();
    /** How many are still being read. */
    private static int restoring;
    private static boolean unsaved;
    private static int ticks;

    /** @param unknown blocks that do not exist in this game and have no replacement */
    private record Result(Map<String, Integer> unknown, Placement placement, int blocks) {}

    private ClientSchematic() {}

    /** The active one, which all controls belong to. */
    @Nullable
    public static Placement get() {
        return active;
    }

    /** In the order they were loaded. */
    public static List<Placement> all() {
        return Collections.unmodifiableList(PLACEMENTS);
    }

    public static boolean isLoadAllowed() {
        return !ServerConfig.SPEC.isLoaded() || ServerConfig.LOAD_ENABLED.get();
    }

    public static void select(@Nullable final Placement placement) {
        active = placement;
        if (placement != null && placement.getDimension() != null) {
            LAST_ACTIVE.put(placement.getDimension(), placement);
        }
        changed();
    }

    public static void remove(final Placement placement) {
        final int index = PLACEMENTS.indexOf(placement);
        if (index < 0) {
            return;
        }
        PLACEMENTS.remove(index);
        LAST_ACTIVE.values().removeIf(other -> other == placement);
        if (active == placement) {
            // The next one, preferably where the player is.
            final Placement next = PLACEMENTS.isEmpty() ? null : PLACEMENTS.get(Math.min(index, PLACEMENTS.size() - 1));
            select(next == null || next.isHere() ? next : PLACEMENTS.stream().filter(Placement::isHere).findFirst().orElse(next));
        }
        SchematicRenderer.removeUnloaded();
        changed();
    }

    /** Removes the active one. */
    public static void unload() {
        if (active != null) {
            remove(active);
        }
    }

    /** Something has to be saved. */
    static void changed() {
        unsaved = true;
    }

    static void onJoin() {
        if (world != null) {
            leave(); // straight from one server to another
        }
        world = isLoadAllowed() ? HologramStore.world() : null;
        if (world == null) {
            return;
        }
        final List<HologramStore.Saved> saved = HologramStore.read(world);
        MISSING.addAll(saved);
        restore(saved, 0, generation, 0);
    }

    /** One after the other, because large ones need a lot of memory while they are read. */
    private static void restore(final List<HologramStore.Saved> all, final int index, final int ticket, final int failed) {
        restoring = all.size() - index;
        if (restoring == 0) {
            if (!all.isEmpty()) {
                tell(Component.translatable("schematica.message.restored", all.size() - failed));
            }
            return;
        }
        final HologramStore.Saved saved = all.get(index);
        final Minecraft minecraft = Minecraft.getInstance();
        CompletableFuture.supplyAsync(() -> {
            try {
                final Path path = ClientConfig.getSchematicDirectory().resolve(saved.file);
                return Files.exists(path) ? new Placement(saved, SchematicReader.read(path, minecraft.getFixerUpper()).schematic()) : null;
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.ioPool()).whenCompleteAsync((placement, error) -> {
            if (ticket != generation) {
                return;
            }
            if (placement == null) {
                Schematica.LOGGER.warn("Cannot restore the hologram {}", saved.file, error);
                tell(Component.translatable("schematica.message.restoreFailed", saved.title == null ? saved.file : saved.title).withStyle(ChatFormatting.YELLOW));
            } else {
                MISSING.remove(saved);
                PLACEMENTS.add(placement);
                // Unless the player has chosen another one in the meantime.
                final boolean wasActive = saved.active && LAST_ACTIVE.putIfAbsent(placement.getDimension(), placement) == null;
                if (active == null || wasActive && placement.isHere()) {
                    active = placement;
                }
            }
            restore(all, index + 1, ticket, placement == null ? failed + 1 : failed);
        }, minecraft);
    }

    static void onTick() {
        final Level level = Minecraft.getInstance().level;
        final ResourceKey<Level> now = level == null ? null : level.dimension();
        if (!Objects.equals(now, dimension)) {
            dimension = now;
            if (active != null && !active.isHere() && LAST_ACTIVE.containsKey(now)) {
                select(LAST_ACTIVE.get(now));
            }
        }
        if (active != null && active.isHere() && restoring == 0) {
            LAST_ACTIVE.put(now, active);
        }
        LAST_ACTIVE.entrySet().removeIf(entry -> !entry.getKey().equals(entry.getValue().getDimension())); // moved elsewhere
        if (unsaved && ++ticks >= SAVE_TICKS) {
            save();
        }
    }

    private static void save() {
        unsaved = false;
        ticks = 0;
        if (world != null) {
            final List<HologramStore.Saved> all = new ArrayList<>();
            for (final Placement placement : PLACEMENTS) {
                final HologramStore.Saved saved = placement.save();
                if (saved.isUsable()) {
                    saved.active = LAST_ACTIVE.get(placement.getDimension()) == placement;
                    all.add(saved);
                }
            }
            all.addAll(MISSING);
            HologramStore.write(world, all);
        }
    }

    /** When the world is left. */
    static void leave() {
        if (unsaved) {
            save();
        }
        HologramStore.finish();
        generation++;
        world = null;
        restoring = 0;
        active = null;
        dimension = null;
        LAST_ACTIVE.clear();
        MISSING.clear();
        PLACEMENTS.clear();
        SchematicRenderer.removeUnloaded();
    }

    /** Whether some of the saved ones are still to come. */
    public static boolean isRestoring() {
        return restoring > 0;
    }

    /** Another hologram of the same file, right where the player is. */
    public static void duplicate(final Placement placement) {
        final HologramStore.Saved saved = placement.save();
        saved.title = freeTitle(placement.getName());
        saved.locked = false;
        final int ticket = generation;
        CompletableFuture.supplyAsync(() -> new Placement(saved, placement.getOriginal()), Util.ioPool()).whenCompleteAsync((copy, error) -> {
            if (error != null) {
                Schematica.LOGGER.error("Cannot copy the hologram", error);
            } else if (ticket == generation) {
                add(copy);
            }
        }, Minecraft.getInstance());
    }

    private static void add(final Placement placement) {
        PLACEMENTS.add(placement);
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            placement.moveTo(minecraft.player);
        }
        select(placement);
    }

    /** "house", then "house (2)" and so on. */
    private static String freeTitle(final String wanted) {
        final String base = wanted.replaceFirst(" \\(\\d+\\)$", "");
        String title = base;
        for (int i = 2; isTaken(title); i++) {
            final String number = " (" + i + ")";
            title = base.substring(0, Math.min(base.length(), Placement.MAX_NAME - number.length())) + number;
        }
        return title;
    }

    private static boolean isTaken(final String title) {
        return PLACEMENTS.stream().anyMatch(placement -> placement.getName().equals(title));
    }

    /** Adds a schematic to those that are there, next to the player. */
    public static void load(final Path path) {
        final Minecraft minecraft = Minecraft.getInstance();
        final String name = path.getFileName().toString();
        if (!isLoadAllowed()) {
            tell(Component.translatable("schematica.message.loadDisabled").withStyle(ChatFormatting.RED));
            return;
        }

        final int ticket = generation;
        CompletableFuture.supplyAsync(() -> {
            try {
                final LoadedSchematic loaded = SchematicReader.read(path, minecraft.getFixerUpper());
                // Also prepared here, because it counts every block.
                final Placement placement = new Placement(path, loaded.schematic());
                final Map<String, Integer> unknown = new TreeMap<>(loaded.unknownBlocks());
                unknown.keySet().removeAll(placement.getSwaps().keySet());
                return new Result(unknown, placement, placement.getSchematic().countBlocks());
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.ioPool()).whenCompleteAsync((loaded, error) -> {
            if (ticket != generation) {
                return;
            }
            if (error != null) {
                Schematica.LOGGER.error("Failed to read schematic {}", path, error);
                tell(Component.translatable("schematica.message.loadFailed", name).withStyle(ChatFormatting.RED));
            } else {
                finishLoading(name, loaded);
            }
        }, minecraft);
    }

    private static void finishLoading(final String name, final Result result) {
        final Schematic schematic = result.placement.getSchematic();
        result.placement.rename(freeTitle(name));
        add(result.placement);
        Schematica.LOGGER.info("Loaded {} ({}x{}x{}, {} blocks)", name, schematic.getWidth(), schematic.getHeight(), schematic.getLength(), result.blocks);
        tell(Component.translatable("schematica.message.loaded", name,
                schematic.getWidth(), schematic.getHeight(), schematic.getLength(), result.blocks));
        if (!result.placement.getSwaps().isEmpty()) {
            tell(Component.translatable("schematica.message.swapsApplied", result.placement.getSwaps().size()));
        }
        if (!result.unknown.isEmpty()) {
            Schematica.LOGGER.warn("Unknown blocks in {}: {}", name, result.unknown);
            tell(Component.translatable("schematica.message.unknownBlocks", result.unknown.values().stream().mapToInt(Integer::intValue).sum(),
                    String.join(", ", result.unknown.keySet().stream().limit(5).toList()), (KeyBindings.SWAP.isUnbound() ? KeyBindings.CONTROL : KeyBindings.SWAP).getTranslatedKeyMessage()).withStyle(ChatFormatting.YELLOW));
        }
    }

    static void tell(final MutableComponent message) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(message, false);
        }
    }
}
