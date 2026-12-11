package com.mineberry.essentials.modules;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/** Reserves asynchronous screenshot destinations so same-second captures cannot select the same absent file. */
final class ScreenshotFileAllocator {
    private final Set<Path> reserved = new HashSet<>();

    synchronized Path allocate(Path directory, String baseName) {
        for (int suffix = 1; ; suffix++) {
            String name = suffix == 1 ? baseName + ".png" : baseName + "_" + suffix + ".png";
            Path file = directory.resolve(name);
            Path key = file.toAbsolutePath().normalize();
            if (reserved.contains(key) || Files.exists(file)) continue;
            reserved.add(key);
            return file;
        }
    }

    /** Releases a reservation only after its asynchronous write has finished (or been abandoned). */
    synchronized void release(Path file) {
        if (file != null) reserved.remove(file.toAbsolutePath().normalize());
    }
}
