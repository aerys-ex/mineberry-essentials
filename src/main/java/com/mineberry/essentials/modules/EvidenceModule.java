package com.mineberry.essentials.modules;

import com.mineberry.essentials.Clock;
import com.mineberry.essentials.Config;
import com.mineberry.essentials.MineBerryEssentials;
import com.mineberry.essentials.MineBerryModule;
import com.mineberry.essentials.Terms;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Evidence recorder for /tpahere + region PvP abuse.
 *  1. "X has requested that you teleport to them." -> remembered
 *  2. "Teleport request accepted."                 -> screenshots/tpaheres/
 *  3. "Sorry, but you can't PvP here"              -> screenshots/testimony/
 *  4. "You were killed by X"                       -> screenshots/testimony/ (+ log.txt)
 * Steps 3 and 4 only count within 2 minutes after an accepted tpahere.
 *
 * Abuse alert: after an accepted tpahere, when the server announces that PvP mode was entered
 * (someone started hitting), a HUD box appears top-left: "possible tp kill / rg abuse detected".
 * "-" confirms (screenshot + report zip right away), "=" skips. Both keys are rebindable.
 *
 * Every sequence is also tracked as one "incident". Once the final capture and every earlier write have succeeded,
 * the incident is bundled into screenshots/reports/<date>_<player>.zip. The panel can always export the latest
 * retained incident manually, including after a disconnect or after the module has been disabled.
 */
public class EvidenceModule extends MineBerryModule {

    private static final String TESTIMONY_DIR = "testimony";
    private static final long REQUEST_VALID_MS = 60_000;
    private static final long WINDOW_MS = 120_000;
    private static final long PVP_COOLDOWN_MS = 3_000;
    private static final int SCREENSHOT_DELAY_TICKS = 10;
    private static final int POST_LOAD_SETTLE_TICKS = 20;
    private static final int MAX_WAIT_TICKS = 600;
    private static final long TPAHERE_COOLDOWN_MS = 15_000;
    private static final long DUPLICATE_MSG_MS = 300;
    private static final long ALERT_MS = 30_000;
    private static final Pattern PVP_MODE_END = Pattern.compile("\\b(left|ended|expired|disabled|no longer)\\b", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z");

    private final Object captureLock = new Object();
    private final EvidenceSession<Incident> session = new EvidenceSession<>();
    private final ScreenshotFileAllocator fileAllocator = new ScreenshotFileAllocator();
    private final List<Pending> queue = new ArrayList<>();

    private String requester;
    private long requestTime;
    private long acceptedTime;
    private String acceptedFrom;
    private long lastPvpShot;
    private long lastTpahereShot;
    private String lastText;
    private long lastTextTime;

    private KeyMapping confirmKey, skipKey;
    private String alertSuspect;
    private Incident alertIncident;
    private long alertTime;
    private boolean alertHandled;
    private Pattern pvpModePattern;
    private String pvpModeSource;

    /** A capture and its two expected writes: the PNG and the matching global evidence-log append. */
    private static final class Pending {
        final String folder, label, logLine;
        final Incident incident;
        final boolean finalShot;
        final long generation;
        final EvidenceReportTracker.Write imageWrite;
        final EvidenceReportTracker.Write logWrite;
        int waited;
        int settle;
        boolean sawLoading;

        Pending(String folder, String label, String logLine, Incident incident, boolean finalShot, long generation) {
            this.folder = folder;
            this.label = label;
            this.logLine = logLine;
            this.incident = incident;
            this.finalShot = finalShot;
            this.generation = generation;
            if (incident != null) {
                imageWrite = incident.report.expect(finalShot);
                logWrite = incident.report.expect(false);
            } else {
                imageWrite = null;
                logWrite = null;
            }
        }

        boolean imageSucceeded(Path file, String where) {
            return incident != null && incident.report.succeeded(imageWrite, file, null, where);
        }

        void imageFailed() {
            if (incident != null) incident.report.failed(imageWrite);
        }

        boolean logSucceeded(String line) {
            return incident != null && incident.report.succeeded(logWrite, null, line, null);
        }

        void logFailed() {
            if (incident != null) incident.report.failed(logWrite);
        }

        void failWrites() {
            if (incident == null) return;
            incident.report.failed(imageWrite);
            incident.report.failed(logWrite);
        }

        void cancelWrites() {
            if (incident == null) return;
            incident.report.cancel(imageWrite);
            incident.report.cancel(logWrite);
        }
    }

    /** One tpahere -> (can't PvP) -> kill sequence and everything successfully written for it. */
    private static final class Incident {
        final String suspect;
        final String stamp = LocalDateTime.now().format(STAMP);
        final String startedAt = ZonedDateTime.now().format(TIME_FMT);
        final EvidenceReportTracker report = new EvidenceReportTracker();
        volatile String killer;

        Incident(String suspect) {
            this.suspect = suspect;
        }
    }

    public EvidenceModule() {
        super("evidence", "Evidence Recorder", "Screenshots tpahere > kill, then zips a report");
    }

    @Override
    public void init() {
        confirmKey = Terms.registerKey(new KeyMapping(
                "key.mineberry_essentials.confirm_abuse",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_MINUS,
                MineBerryEssentials.CATEGORY));
        skipKey = Terms.registerKey(new KeyMapping(
                "key.mineberry_essentials.skip_abuse",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_EQUALS,
                MineBerryEssentials.CATEGORY));

        HudElementRegistry.addLast(MineBerryEssentials.id("abuse_alert"), (g, delta) -> drawAlert(g));

        // Signed/player chat is not an evidence source. Only trusted, non-overlay server GAME text reaches the parser.
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> handle(msg, overlay));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetOperationalState());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetOperationalState());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (alertSuspect != null && Clock.ms() - alertTime > ALERT_MS) {
                alertSuspect = null;
                alertIncident = null;
            }
            while (confirmKey.consumeClick()) {
                if (enabled() && alertSuspect != null) confirmAlert(client);
            }
            while (skipKey.consumeClick()) {
                if (enabled() && alertSuspect != null) skipAlert(client);
            }

            Iterator<Pending> it = queue.iterator();
            while (it.hasNext()) {
                Pending p = it.next();
                p.waited++;
                boolean loading = isLoading(client);
                if (loading) {
                    p.sawLoading = true;
                    p.settle = 0;
                } else {
                    p.settle++;
                }
                boolean ready = !loading && p.waited >= SCREENSHOT_DELAY_TICKS
                        && (!p.sawLoading || p.settle >= POST_LOAD_SETTLE_TICKS);
                if (ready || p.waited >= MAX_WAIT_TICKS) {
                    it.remove();
                    capture(p);
                }
            }
        });
    }

    /** True while the world is not actually visible: no level/player yet, or a loading/connecting screen is open. */
    private static boolean isLoading(Minecraft mc) {
        if (mc.level == null || mc.player == null) return true;
        Object screen = mc.gui.screen();
        return EvidenceLoadingScreen.matches(screen == null ? null : screen.getClass());
    }

    private boolean hasPending(String folder) {
        for (Pending p : queue) {
            if (p.folder.equals(folder)) return true;
        }
        return false;
    }

    private void handle(Component message, boolean overlay) {
        if (!enabled()) return;
        EvidenceMessage.Parsed parsed = EvidenceMessage.parse(EvidenceMessage.Source.GAME, overlay, message.getString());
        if (parsed == null) return;
        synchronized (captureLock) {
            if (!enabled()) return;
            handleServerLine(parsed);
        }
    }

    private void handleServerLine(EvidenceMessage.Parsed parsed) {
        String s = parsed.text();
        long now = Clock.ms();
        if (s.equals(lastText) && now - lastTextTime < DUPLICATE_MSG_MS) return;
        lastText = s;
        lastTextTime = now;

        if (parsed.kind() == EvidenceMessage.Kind.REQUEST) {
            requester = parsed.actor();
            requestTime = now;
            return;
        }

        if (parsed.kind() == EvidenceMessage.Kind.ACCEPTED) {
            if (requester != null && now - requestTime <= REQUEST_VALID_MS) {
                if (hasPending("tpaheres") || now - lastTpahereShot < TPAHERE_COOLDOWN_MS) {
                    requester = null;
                    return;
                }
                lastTpahereShot = now;
                acceptedFrom = requester;
                acceptedTime = now;
                Incident incident = new Incident(acceptedFrom);
                session.latest(incident);
                alertSuspect = null;
                alertIncident = null;
                alertHandled = false;
                shootLocked("tpaheres", "tpahere_" + acceptedFrom,
                        "TPAHERE ACCEPTED from " + acceptedFrom + " | " + parsed.original(), incident, false);
                requester = null;
            }
            return;
        }

        if (acceptedFrom == null || now - acceptedTime > WINDOW_MS) return;

        if (!alertHandled && SafeLogoutModule.matchesServerNotice(pvpMode(), s) && !PVP_MODE_END.matcher(s).find()
                && !SafeLogoutModule.isOtherPlayerNotice(s)) {
            alertHandled = true;
            alertSuspect = acceptedFrom;
            alertIncident = session.latest();
            alertTime = now;
            MineBerryEssentials.closePanelForDanger(Minecraft.getInstance());
            return;
        }

        if (parsed.kind() == EvidenceMessage.Kind.NO_PVP) {
            if (now - lastPvpShot < PVP_COOLDOWN_MS) return;
            lastPvpShot = now;
            shootLocked(TESTIMONY_DIR, "cannot_pvp_" + acceptedFrom,
                    "CANNOT PVP message after tpahere from " + acceptedFrom, session.latest(), false);
            return;
        }

        if (parsed.kind() == EvidenceMessage.Kind.KILLED) {
            Incident incident = session.latest();
            if (incident != null) incident.killer = parsed.actor();
            copyName(Minecraft.getInstance(), parsed.actor(), session.generation(), incident);
            shootLocked(TESTIMONY_DIR, "KILL_by_" + parsed.actor(),
                    "KILLED by " + parsed.actor() + " (tpahere from " + acceptedFrom + ") | " + parsed.original(),
                    incident, true);
            acceptedFrom = null;
            alertSuspect = null;
            alertIncident = null;
        }
    }

    @Override
    protected void onToggled(boolean nowEnabled) {
        if (!nowEnabled) resetOperationalState();
    }

    /** Invalidates callbacks and queued work, but deliberately retains latest for manual export. Never closes an image. */
    private void resetOperationalState() {
        synchronized (captureLock) {
            session.reset();
            for (Pending pending : queue) pending.cancelWrites();
            queue.clear();
            requester = null;
            requestTime = 0;
            acceptedTime = 0;
            acceptedFrom = null;
            lastPvpShot = 0;
            lastTpahereShot = 0;
            lastText = null;
            lastTextTime = 0;
            alertSuspect = null;
            alertIncident = null;
            alertTime = 0;
            alertHandled = false;
        }
    }

    // ---------------------------------------------------------------- abuse alert

    private Pattern pvpMode() {
        String src = Config.pvpModePattern();
        if (pvpModePattern == null || !src.equals(pvpModeSource)) {
            try {
                pvpModePattern = Pattern.compile(src, Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                pvpModePattern = Pattern.compile(Config.DEFAULT_PVP_MODE, Pattern.CASE_INSENSITIVE);
            }
            pvpModeSource = src;
        }
        return pvpModePattern;
    }

    private void confirmAlert(Minecraft mc) {
        synchronized (captureLock) {
            String who = alertSuspect;
            Incident incident = alertIncident;
            copyName(mc, who, session.generation(), incident);
            alertSuspect = null;
            alertIncident = null;
            shootLocked(TESTIMONY_DIR, "CONFIRMED_" + who,
                    "CONFIRMED by player: possible tp kill / rg abuse (tpahere from " + who + ")", incident, true);
            say(mc, "Abuse confirmed - capturing evidence...", ChatFormatting.GREEN);
        }
    }

    private void skipAlert(Minecraft mc) {
        synchronized (captureLock) {
            alertSuspect = null;
            alertIncident = null;
            say(mc, "Alert skipped.", ChatFormatting.GRAY);
        }
    }

    /** A queued clipboard action is cancelled by disable/server changes or if another incident has become latest. */
    private void copyName(Minecraft mc, String name, long generation, Incident incident) {
        if (name == null || !Config.autoCopyReportedName()) return;
        mc.execute(() -> {
            if (!enabled() || !session.isCurrent(generation, incident)) return;
            mc.keyboardHandler.setClipboard(name);
            say(mc, "Copied \"" + name + "\" to your clipboard", ChatFormatting.GRAY);
        });
    }

    private static String where(Minecraft mc) {
        if (mc.player == null) return "unknown";
        return "X " + (int) Math.floor(mc.player.getX())
                + " Y " + (int) Math.floor(mc.player.getY())
                + " Z " + (int) Math.floor(mc.player.getZ())
                + " (" + WaypointsModule.shortDimension(WaypointsModule.dimensionId(mc)) + ")";
    }

    private static void say(Minecraft mc, String text, ChatFormatting color) {
        if (mc.player == null) return;
        mc.player.sendSystemMessage(
                Component.literal("[MineBerry] ").withStyle(ChatFormatting.LIGHT_PURPLE)
                        .append(Component.literal(text).withStyle(color)));
    }

    private static String keyName(KeyMapping key) {
        return key.getTranslatedKeyMessage().getString();
    }

    private void drawAlert(GuiGraphicsExtractor g) {
        String suspect = alertSuspect;
        if (suspect == null || !enabled()) return;
        Minecraft mc = Minecraft.getInstance();
        var font = mc.font;
        long leftMs = Math.max(0, ALERT_MS - (Clock.ms() - alertTime));
        String title = "POSSIBLE TP KILL / RG ABUSE DETECTED";
        String line2 = "tpahere from " + suspect + " - PvP mode entered";
        String line3 = "[" + keyName(confirmKey) + "] Yes, confirm     [" + keyName(skipKey) + "] Skip     ("
                + ((leftMs + 999) / 1000) + "s)";
        int w = Math.max(font.width(title), Math.max(font.width(line2), font.width(line3))) + 24;
        int x = 6, y = com.mineberry.essentials.StatusStack.leftTop, h = 46;
        if (!com.mineberry.essentials.Ui.toast(g, x, y, w, h, 0xFFE5243B, 1f)) {
            g.fill(x - 1, y - 1, x + w, y + h + 1, 0x66000000);
            g.fill(x, y, x + w, y + h + 1, 0xE0200A12);
            g.fill(x, y, x + 4, y + h + 1, 0xFFE5243B);
        }
        g.text(font, title, x + 12, y + 7, 0xFFFF5566, true);
        g.text(font, line2, x + 12, y + 20, 0xFFFFFFFF, false);
        g.text(font, line3, x + 12, y + 32, 0xFFDDDDDD, false);
    }

    // ---------------------------------------------------------------- asynchronous capture

    /** Called with captureLock held, so reset cannot slip between token creation and queue insertion. */
    private void shootLocked(String folder, String label, String logLine, Incident incident, boolean finalShot) {
        queue.add(new Pending(folder, label, logLine, incident, finalShot, session.generation()));
    }

    private void capture(Pending p) {
        synchronized (captureLock) {
            if (!session.isGenerationCurrent(p.generation)) {
                p.cancelWrites();
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            Path root = Path.of(mc.gameDirectory.toString(), "screenshots");
            Path dir = root.resolve(p.folder);
            Path logFile = root.resolve(TESTIMONY_DIR).resolve("log.txt");
            Path file = null;
            try {
                Files.createDirectories(dir);
                Files.createDirectories(logFile.getParent());
                String stamp = LocalDateTime.now().format(STAMP);
                file = fileAllocator.allocate(dir, stamp + "_" + p.label);
                String position = where(mc);
                String logEntry = "[" + ZonedDateTime.now().format(TIME_FMT) + "] " + p.logLine + " | at " + position;
                Path allocatedFile = file;
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), (NativeImage img) -> {
                    Thread writer = new Thread(
                            () -> writeCapture(p, img, allocatedFile, logFile, logEntry, position),
                            "mineberry-evidence-writer");
                    writer.setDaemon(true);
                    writer.start();
                });
            } catch (Exception e) {
                fileAllocator.release(file);
                p.failWrites();
                MineBerryEssentials.LOGGER.warn("Could not record evidence", e);
            }
        }
    }

    /** The writer is the sole NativeImage owner. Reset never touches img; try-with-resources closes it exactly once. */
    private void writeCapture(Pending p, NativeImage img, Path file, Path logFile, String logEntry, String position) {
        boolean export = false;
        try (img) {
            synchronized (captureLock) {
                if (!session.isGenerationCurrent(p.generation)) {
                    p.cancelWrites();
                } else {
                    try {
                        img.writeToFile(file.toFile());
                        export |= p.imageSucceeded(file, position);
                    } catch (Exception e) {
                        p.imageFailed();
                        try {
                            Files.deleteIfExists(file);
                        } catch (Exception cleanup) {
                            MineBerryEssentials.LOGGER.debug("Could not remove incomplete evidence screenshot", cleanup);
                        }
                        MineBerryEssentials.LOGGER.warn("Could not save evidence screenshot", e);
                    }
                    try {
                        Files.writeString(logFile, logEntry + System.lineSeparator(),
                                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                        export |= p.logSucceeded(logEntry);
                    } catch (Exception e) {
                        p.logFailed();
                        MineBerryEssentials.LOGGER.warn("Could not append the evidence log", e);
                    }
                }
            }
        } catch (Exception e) {
            MineBerryEssentials.LOGGER.warn("Could not finish evidence screenshot", e);
        } finally {
            fileAllocator.release(file);
        }
        // This is intentionally outside both captureLock and every incident/report monitor.
        if (export) maybeAutoExport(p.incident, p.generation);
    }

    // ---------------------------------------------------------------- report bundle

    /** Builds a zip from successful, still-existing regular files. Returns null when there is nothing to export. */
    public Path exportLatest() {
        synchronized (captureLock) {
            Incident incident = session.latest();
            return incident == null ? null : buildReport(incident);
        }
    }

    public String latestReportText() {
        Incident incident = session.latest();
        if (incident == null) return null;
        EvidenceReportTracker.Snapshot snapshot = incident.report.snapshot();
        if (snapshot.lines().isEmpty()) return null;
        String nl = System.lineSeparator();
        StringBuilder b = new StringBuilder();
        b.append("Reported player: ").append(incident.killer != null ? incident.killer : incident.suspect).append(nl);
        b.append("tpahere from: ").append(incident.suspect).append(nl);
        b.append("Killed by: ").append(incident.killer != null ? incident.killer : "(no kill recorded)").append(nl);
        b.append("Started: ").append(incident.startedAt).append(nl);
        if (snapshot.lastWhere() != null) b.append("Last position: ").append(snapshot.lastWhere()).append(nl);
        b.append(nl).append("Evidence log:").append(nl);
        for (String line : snapshot.lines()) b.append(line).append(nl);
        return b.toString();
    }

    public boolean copyLatestReport() {
        String text = latestReportText();
        if (text == null) return false;
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
        return true;
    }

    private boolean autoExportCurrent(Incident incident, long generation) {
        return enabled() && session.isCurrent(generation, incident);
    }

    /**
     * Claims export once. ZIP publication is serialized with reset/latest changes, so an automatic ZIP is either
     * completely published before reset or not created at all. The later client announcement is validated again.
     */
    private void maybeAutoExport(Incident incident, long generation) {
        if (incident == null || !autoExportCurrent(incident, generation) || !incident.report.claimAutoExport()) return;
        synchronized (captureLock) {
            if (!autoExportCurrent(incident, generation)) return;
            Path zip = buildReport(incident);
            if (zip == null) return;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player == null || !autoExportCurrent(incident, generation)) return;
                mc.player.sendSystemMessage(Component.literal("[MineBerry] ").withStyle(ChatFormatting.LIGHT_PURPLE)
                        .append(Component.literal("Report saved: ").withStyle(ChatFormatting.GRAY))
                        .append(Component.literal("screenshots/reports/" + zip.getFileName()).withStyle(ChatFormatting.GREEN)));
            });
        }
    }

    /** Called with captureLock held; the report snapshot lock is released before ZIP IO or guide generation. */
    private Path buildReport(Incident incident) {
        EvidenceReportTracker.Snapshot snapshot = incident.report.snapshot();
        Path directory = Path.of(Minecraft.getInstance().gameDirectory.toString(), "screenshots", "reports");
        EvidenceReportWriter.Details details = new EvidenceReportWriter.Details(
                incident.stamp, incident.startedAt, incident.suspect, incident.killer, snapshot.lastWhere());
        try {
            return EvidenceReportWriter.write(directory, details, snapshot.files(), snapshot.lines());
        } catch (Exception e) {
            MineBerryEssentials.LOGGER.warn("Could not build the evidence zip", e);
            return null;
        }
    }
}




