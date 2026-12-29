package com.github.lunatrius.schematica.client;

import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class JsonStoreTest {
    @TempDir
    Path folder;

    @Test
    void damagedFileIsKeptAsACopy() throws IOException {
        final Path file = this.folder.resolve("marks.json");
        final String damaged = "{\"a.nbt\": [\"stone\"],, }x";
        Files.writeString(file, damaged);
        final JsonStore<TreeSet<String>> store = new JsonStore<>(file, new TypeToken<>() {});

        store.change(all -> all.put("b.nbt", new TreeSet<>(List.of("dirt"))));

        assertEquals(damaged, Files.readString(this.folder.resolve("marks.json.bak")));
        assertEquals(List.of("b.nbt"), List.copyOf(store.read().keySet()));
    }

    /** Whenever the game is killed, there is either the old file or the new one. */
    @Test
    void theFileIsThereAtAnyTime() throws Exception {
        final Path file = this.folder.resolve("marks.json");
        final JsonStore<TreeSet<String>> store = new JsonStore<>(file, new TypeToken<>() {});
        store.change(all -> all.put("a.nbt", new TreeSet<>(List.of("stone"))));
        final AtomicBoolean done = new AtomicBoolean();
        final CompletableFuture<Integer> missing = CompletableFuture.supplyAsync(() -> {
            int count = 0;
            while (!done.get()) {
                count += Files.notExists(file) ? 1 : 0;
            }
            return count;
        });
        for (int i = 0; i < 2000; i++) {
            store.change(all -> all.put("b.nbt", new TreeSet<>(List.of("dirt"))));
        }
        done.set(true);
        assertEquals(0, missing.get());
        assertEquals(List.of("a.nbt", "b.nbt"), List.copyOf(store.read().keySet()));
    }

    @Test
    void changesKeepWhatElseIsThere() throws IOException {
        final JsonStore<TreeSet<String>> store = new JsonStore<>(this.folder.resolve("marks.json"), new TypeToken<>() {});
        store.change(all -> all.put("a.nbt", new TreeSet<>(List.of("stone"))));
        store.change(all -> all.put("b.nbt", new TreeSet<>(List.of("dirt"))));
        assertEquals(List.of("a.nbt", "b.nbt"), List.copyOf(store.read().keySet()));
        try (var files = Files.list(this.folder)) {
            assertEquals(1, files.count());
        }
    }
}
