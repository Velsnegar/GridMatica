package com.github.lunatrius.schematica.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

import com.google.gson.reflect.TypeToken;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import org.jetbrains.annotations.Nullable;

/** Remembers which schematics were placed in which world. */
final class HologramStore {
    /** The names of the fields are those in the file. */
    static final class Saved {
        String file;
        String title;
        String dimension;
        int x;
        int y;
        int z;
        boolean mirrored;
        boolean upsideDown;
        int turns;
        boolean sideways;
        String layerMode;
        int layer;
        boolean visible = true;
        boolean locked;
        /** The one the player works with in its dimension. */
        boolean active;
        TreeMap<String, String> swaps = new TreeMap<>();

        /** Someone may have edited the file. */
        boolean isUsable() {
            return this.file != null && !this.file.isBlank() && this.dimension != null;
        }
    }

    private static final JsonStore<ArrayList<Saved>> STORE = new JsonStore<>(
            FMLPaths.CONFIGDIR.get().resolve("schematica-holograms.json"), new TypeToken<>() {});
    /** One after the other, so that an older state never replaces a newer one. */
    private static CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);

    private HologramStore() {}

    /** What tells the world the player is in from all others, or null if nothing does. */
    @Nullable
    static String world() {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSingleplayerServer() != null) {
            final Path folder = minecraft.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return "world:" + folder.getFileName();
        }
        final ServerData server = minecraft.getCurrentServer();
        // The port of a world that is open to the network is another one every time.
        return server == null ? null : server.isLan() ? "lan:" + server.name : "server:" + server.ip;
    }

    static List<Saved> read(final String world) {
        final List<Saved> all = STORE.read().get(world);
        return all == null ? List.of() : all.stream().filter(saved -> saved != null && saved.isUsable()).toList();
    }

    static void write(final String world, final List<Saved> holograms) {
        writing = writing.thenRunAsync(() -> STORE.change(all -> {
            if (holograms.isEmpty()) {
                all.remove(world);
            } else {
                all.put(world, new ArrayList<>(holograms));
            }
        }), Util.ioPool());
    }

    /** Before the game may end. */
    static void finish() {
        writing.join();
    }
}
