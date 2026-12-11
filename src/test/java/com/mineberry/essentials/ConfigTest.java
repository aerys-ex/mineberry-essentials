package com.mineberry.essentials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigTest {
    @TempDir Path temp;

    @AfterEach
    void restoreDefaults() {
        Config.load(temp.resolve("restore.json"));
    }

    @Test void freshInstallStartsColorCodeChatOff() {
        Path file = temp.resolve("mineberry_essentials.json");
        Config.load(file);

        assertTrue(Config.freshInstall());
        assertFalse(Config.isEnabled("color_code_chat"));
        assertTrue(Files.isRegularFile(file));
    }

    @Test void upgradesGetTheNewDefaultWithoutOverwritingChoices() throws IOException {
        Path missing = temp.resolve("missing.json");
        Files.writeString(missing, "{\"modules\":{\"other\":null}}");
        Config.load(missing);
        assertFalse(Config.isEnabled("color_code_chat"));
        assertTrue(Config.isEnabled("other"));
        assertFalse(Config.isEnabled("other", false));

        Path explicit = temp.resolve("explicit.json");
        Files.writeString(explicit, "{\"modules\":{\"color_code_chat\":true,\"disabled\":false}}");
        Config.load(explicit);
        assertTrue(Config.isEnabled("color_code_chat"));
        assertFalse(Config.isEnabled("disabled"));
    }

    @Test void nullModuleMapUsesFreshDefaults() throws IOException {
        Path file = temp.resolve("null-modules.json");
        Files.writeString(file, "{\"modules\":null}");
        Config.load(file);
        assertFalse(Config.isEnabled("color_code_chat"));
        assertTrue(Config.isEnabled("clan_chat"));
    }

    @Test void saveRetriesAreDelayedExponentiallyAndBounded() {
        ConfigSaveState state = new ConfigSaveState();
        state.mark(0);
        assertFalse(state.shouldWrite(499, 500, false));
        assertTrue(state.shouldWrite(500, 500, false));

        state.failed(500);
        assertEquals(0, state.dirtySince(), "the oldest unsaved change retains its age");
        assertEquals(1_500, state.retryAt());
        assertFalse(state.shouldWrite(1_499, 500, false));
        assertTrue(state.shouldWrite(1_500, 500, false));
        assertTrue(state.shouldWrite(600, 500, true), "flushNow bypasses backoff once");

        state.failed(1_500);
        assertEquals(3_500, state.retryAt());
        state.mark(1_600);
        assertEquals(0, state.dirtySince(), "new edits do not postpone an already dirty save");
        for (int i = 0; i < 40; i++) state.failed(2_000 + i);
        assertEquals(30_000, ConfigSaveState.retryDelayMs(state.failures()));

        state.succeeded();
        assertFalse(state.shouldWrite(100_000, 500, true));
        assertEquals(0, state.failures());
    }

    @Test void secondTempRetryReplacesTheFile() throws IOException {
        Path file = Files.writeString(temp.resolve("config.json"), "old");
        Path tmp = Files.writeString(temp.resolve("config.json.tmp"), "first");
        Path retry = Files.writeString(temp.resolve("config.json.tmp2"), "second");
        int[] calls = {0};
        ConfigFileWriter.Move move = (source, target, options) -> {
            if (calls[0]++ == 0) throw new AccessDeniedException(target.toString());
            Files.move(source, target, options);
        };

        ConfigFileWriter.replace(tmp, file, retry, move);

        assertEquals("second", Files.readString(file));
        assertEquals(2, calls[0]);
    }

    @Test void failedRetryPreservesLastGoodConfigAndBothTempPayloads() throws IOException {
        Path file = Files.writeString(temp.resolve("config.json"), "last-good");
        Path tmp = Files.writeString(temp.resolve("config.json.tmp"), "first-new");
        Path retry = Files.writeString(temp.resolve("config.json.tmp2"), "second-new");
        ConfigFileWriter.Move locked = (source, target, options) -> {
            throw new AccessDeniedException(target.toString());
        };

        assertThrows(AccessDeniedException.class, () -> ConfigFileWriter.replace(tmp, file, retry, locked));

        assertEquals("last-good", Files.readString(file));
        assertEquals("first-new", Files.readString(tmp));
        assertEquals("second-new", Files.readString(retry));
    }

    @Test void nonAtomicFilesystemFallsBackToReplacement() throws IOException {
        Path file = Files.writeString(temp.resolve("config.json"), "old");
        Path tmp = Files.writeString(temp.resolve("config.json.tmp"), "new");
        Path retry = temp.resolve("config.json.tmp2");
        ConfigFileWriter.Move move = (source, target, options) -> {
            for (var option : options) {
                if (option == StandardCopyOption.ATOMIC_MOVE) throw new java.nio.file.AtomicMoveNotSupportedException(
                        source.toString(), target.toString(), "test");
            }
            Files.move(source, target, options);
        };

        ConfigFileWriter.replace(tmp, file, retry, move);
        assertEquals("new", Files.readString(file));
    }
}
