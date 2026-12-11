package com.mineberry.essentials.modules;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** ZIP creation with one filtered screenshot list shared by the guide and the archive entries. */
final class EvidenceReportWriter {
    private static final String NL = "\r\n";

    record Details(String stamp, String startedAt, String suspect, String killer, String lastWhere) {
        String reportedPlayer() {
            return killer != null ? killer : suspect;
        }
    }

    private EvidenceReportWriter() {}

    /** Returns null when no candidate is an existing regular file. */
    static Path write(Path directory, Details incident, List<Path> candidates, List<String> lines) throws IOException {
        List<Path> shots = new ArrayList<>();
        for (Path file : candidates) {
            if (Files.isRegularFile(file)) shots.add(file);
        }
        if (shots.isEmpty()) return null;

        Files.createDirectories(directory);
        Path zip = directory.resolve(incident.stamp() + "_" + incident.reportedPlayer() + ".zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            addText(out, "HOW_TO_REPORT.txt", guide(incident, shots));
            addText(out, "evidence-log.txt", String.join(NL, lines) + NL);
            for (Path file : shots) {
                out.putNextEntry(new ZipEntry(file.getFileName().toString()));
                Files.copy(file, out);
                out.closeEntry();
            }
        }
        return zip;
    }

    private static void addText(ZipOutputStream out, String name, String text) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(text.getBytes(StandardCharsets.UTF_8));
        out.closeEntry();
    }

    private static String guide(Details incident, List<Path> shots) {
        StringBuilder b = new StringBuilder();
        b.append("MINEBERRY - HOW TO REPORT THIS INCIDENT").append(NL);
        b.append("======================================").append(NL).append(NL);
        b.append("Incident:        ").append(incident.stamp()).append(NL);
        b.append("Started:         ").append(incident.startedAt()).append(NL);
        b.append("Last position:   ").append(incident.lastWhere() != null ? incident.lastWhere() : "(unknown)").append(NL);
        b.append("tpahere from:    ").append(incident.suspect()).append(NL);
        b.append("Killed by:       ").append(incident.killer() != null ? incident.killer() : "(no kill recorded)").append(NL);
        b.append("Screenshots:     ").append(shots.size()).append(NL).append(NL);
        b.append("WHAT TO DO").append(NL);
        b.append("----------").append(NL);
        b.append("1. Go to  www.mineberry.org/discord  and join the Discord.").append(NL);
        b.append("2. Open the #support channel and make a ticket.").append(NL);
        b.append("3. Extract this zip (if you are reading this file, you already did).").append(NL);
        b.append("4. In your ticket, upload the evidence files all at once:").append(NL);
        b.append("   select every .png screenshot plus evidence-log.txt, then drag them").append(NL);
        b.append("   into the ticket in a single message.").append(NL);
        b.append("   (Discord allows 10 files per message. If you have more, send the rest").append(NL);
        b.append("   in a second message right after.)").append(NL);
        b.append("5. Write the name of the player and roughly when it happened.").append(NL).append(NL);
        b.append("IMPORTANT: do NOT upload the .zip itself. Staff do not open zip files").append(NL);
        b.append("from players because they can be unsafe. Only upload the loose").append(NL);
        b.append("screenshots and evidence-log.txt. You do not need to upload this file.").append(NL);
        return b.toString();
    }
}
