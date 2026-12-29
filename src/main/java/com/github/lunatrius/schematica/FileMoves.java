package com.github.lunatrius.schematica;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class FileMoves {
    private FileMoves() {}

    /** Puts a finished file in the place of an old one. If the game is killed, one of the two is there: without "atomic", Windows deletes the old one first. */
    public static void replace(final Path finished, final Path old) throws IOException {
        try {
            Files.move(finished, old, StandardCopyOption.ATOMIC_MOVE);
        } catch (final AtomicMoveNotSupportedException e) {
            Files.move(finished, old, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
