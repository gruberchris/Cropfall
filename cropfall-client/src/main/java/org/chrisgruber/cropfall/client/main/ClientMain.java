package org.chrisgruber.cropfall.client.main;

import java.nio.file.Path;
import org.chrisgruber.cropfall.client.engine.FarmGame;
import org.chrisgruber.cropfall.common.save.FarmSave;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entry point. macOS requires -XstartOnFirstThread for GLFW.
 * Flags: --frames=N runs N frames then exits (smoke test).
 *        --screenshot=path.png saves one frame to PNG (needs --frames to exit).
 *        --timeOfDay=T pins the visual day/night clock to phase T in [0,1) for deterministic
 *        screenshots (sim/autosave keep using real time; only rendering + HUD are shifted).
 */
public final class ClientMain {
    private static final Logger log = LoggerFactory.getLogger(ClientMain.class);

    public static void main(String[] args) {
        int maxFrames = 0;
        String screenshot = null;
        double timeOfDay = -1.0;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.startsWith("--frames=")) {
                maxFrames = Integer.parseInt(a.substring("--frames=".length()));
            } else if (a.startsWith("--screenshot=")) {
                screenshot = a.substring("--screenshot=".length());
            } else if (a.startsWith("--timeOfDay=")) {
                timeOfDay = Double.parseDouble(a.substring("--timeOfDay=".length()));
            } else if ((a.equals("--frames") || a.equals("--test-frames")) && i + 1 < args.length) {
                maxFrames = Integer.parseInt(args[++i]);
            } else if (a.equals("--screenshot") && i + 1 < args.length) {
                screenshot = args[++i];
            } else if (a.equals("--timeOfDay") && i + 1 < args.length) {
                timeOfDay = Double.parseDouble(args[++i]);
            }
        }
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("mac") && !startedOnFirstThread()) {
            log.warn("macOS detected but -XstartOnFirstThread is not set: glfwInit will fail. "
                    + "Launch via scripts/run.sh or add the flag to your JVM options.");
        }
        log.info("LWJGL {} java={}", org.lwjgl.Version.getVersion(), Runtime.version());

        Path cropfallSave = Path.of(System.getProperty("user.home"), ".cropfall", "cropfall.save.json");
        Path legacySave = Path.of(System.getProperty("user.home"), ".farmville-clone", "farm.save.json");
        Path save = cropfallSave;
        FarmState farm;
        try {
            if (java.nio.file.Files.exists(cropfallSave)) {
                farm = FarmSave.loadWithBackup(cropfallSave, System.currentTimeMillis());
                log.info("loaded save: {}x{} coins={} level={}", farm.width, farm.depth, farm.coins, farm.level);
            } else if (java.nio.file.Files.exists(legacySave)) {
                farm = FarmSave.loadWithBackup(legacySave, System.currentTimeMillis());
                log.info("migrated legacy save: {}x{} coins={} level={}", farm.width, farm.depth, farm.coins, farm.level);
            } else {
                farm = new FarmState(20, 20, 200);
                log.info("new farm 20x20");
            }
        } catch (Exception e) {
            log.warn("save load failed, starting fresh", e);
            farm = new FarmState(20, 20, 200);
        }

        new FarmGame(farm, save, maxFrames, screenshot, timeOfDay).run();

        try {
            java.nio.file.Files.createDirectories(save.getParent());
            FarmSave.save(farm, save, System.currentTimeMillis());
            log.info("saved on exit: coins={} xp={} level={}", farm.coins, farm.xp, farm.level);
        } catch (Exception e) {
            log.error("save on exit failed", e);
        }
    }

    /**
     * True when the macOS Java launcher started this JVM on the first thread, i.e. it was
     * given -XstartOnFirstThread (required by GLFW/Cocoa). The launcher consumes that flag
     * itself, so it never appears in RuntimeMXBean input arguments; instead it exports
     * JAVA_STARTED_ON_FIRST_THREAD_&lt;pid&gt;=1 into the process environment. LWJGL's GLFW
     * uses the same signal to decide whether glfwInit may run on this thread.
     */
    private static boolean startedOnFirstThread() {
        return "1".equals(System.getenv("JAVA_STARTED_ON_FIRST_THREAD_" + ProcessHandle.current().pid()));
    }
}
