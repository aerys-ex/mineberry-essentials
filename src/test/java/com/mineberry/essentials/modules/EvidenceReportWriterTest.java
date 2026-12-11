package com.mineberry.essentials.modules;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceReportWriterTest {
    @TempDir
    Path temp;

    @Test
    void guideCountAndZipEntriesUseTheSameExistingRegularFiles() throws Exception {
        Path image = Files.write(temp.resolve("captured.png"), new byte[]{1, 2, 3});
        Path missing = temp.resolve("deleted.png");
        Path directory = Files.createDirectory(temp.resolve("not-a-file.png"));
        EvidenceReportWriter.Details details = new EvidenceReportWriter.Details(
                "2026-12-11_12.00.00", "2026-12-11 12:00:00 UTC", "Suspect", "Killer", "X 1 Y 2 Z 3");

        Path zip = EvidenceReportWriter.write(temp.resolve("reports"), details,
                List.of(missing, image, directory), List.of("first", "second"));

        try (ZipFile archive = new ZipFile(zip.toFile())) {
            List<? extends ZipEntry> pngEntries = Collections.list(archive.entries()).stream()
                    .filter(entry -> !entry.isDirectory() && entry.getName().endsWith(".png")).toList();
            assertEquals(1, pngEntries.size());
            assertEquals("captured.png", pngEntries.getFirst().getName());
            String guide = read(archive, "HOW_TO_REPORT.txt");
            assertTrue(guide.contains("Screenshots:     1\r\n"), guide);
            assertEquals("first\r\nsecond\r\n", read(archive, "evidence-log.txt"));
        }
    }

    @Test
    void manualExportReturnsNullWhenNoCandidateExistsAsARegularFile() throws Exception {
        Path missing = temp.resolve("missing.png");
        Path directory = Files.createDirectory(temp.resolve("directory.png"));
        EvidenceReportWriter.Details details = new EvidenceReportWriter.Details(
                "stamp", "started", "Suspect", null, null);
        assertNull(EvidenceReportWriter.write(temp.resolve("empty-reports"), details,
                List.of(missing, directory), List.of("log")));
    }

    private static String read(ZipFile archive, String name) throws Exception {
        ZipEntry entry = archive.getEntry(name);
        try (InputStream in = archive.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
