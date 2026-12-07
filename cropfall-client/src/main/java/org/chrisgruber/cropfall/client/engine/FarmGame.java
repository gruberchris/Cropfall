package org.chrisgruber.cropfall.client.engine;

import static org.lwjgl.glfw.GLFW.GLFW_CLIENT_API;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_2;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_3;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_4;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_5;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_M;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_EQUAL;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_TAB;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_NO_API;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZABLE;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetCursorPos;
import static org.lwjgl.glfw.GLFW.glfwGetFramebufferSize;
import static org.lwjgl.glfw.GLFW.glfwGetWindowSize;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback;
import static org.lwjgl.glfw.GLFW.glfwSetFramebufferSizeCallback;
import static org.lwjgl.glfw.GLFW.glfwSetKeyCallback;
import static org.lwjgl.glfw.GLFW.glfwSetMouseButtonCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowShouldClose;
import static org.lwjgl.glfw.GLFW.glfwSetWindowTitle;
import static org.lwjgl.glfw.GLFW.glfwShowWindow;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import static org.lwjgl.system.MemoryUtil.NULL;

import java.nio.DoubleBuffer;
import java.nio.IntBuffer;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.chrisgruber.cropfall.client.audio.SoundManager;
import org.chrisgruber.cropfall.client.audio.SoundManager.SoundId;
import org.chrisgruber.cropfall.client.engine.InputState.Tool;
import org.chrisgruber.cropfall.client.graphics.Camera;
import org.chrisgruber.cropfall.client.graphics.FarmMeshBuilder;
import org.chrisgruber.cropfall.client.graphics.Renderer;
import org.chrisgruber.cropfall.client.graphics.SetDressingBuilder;
import org.chrisgruber.cropfall.client.graphics.VulkanRenderer;
import org.chrisgruber.cropfall.common.save.FarmSave;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.lwjgl.glfw.GLFWCursorPosCallback;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWFramebufferSizeCallback;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWMouseButtonCallback;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Engine loop: GLFW input + fixed-step sim (20 Hz) + damped orbit camera + Vulkan render each frame.
 * Controls: 1-5 tools, C cycle crop, S sell panel, E expand farm, click select+apply, click pond
 * refill can, Tab cycle, Space act, H harvest-all, M toggle ambient music, arrows orbit, +/- zoom,
 * R reset cam, Esc quit.
 */
public final class FarmGame {
    private static final Logger log = LoggerFactory.getLogger(FarmGame.class);
    private static final double SIM_HZ = 20.0;
    /** Max camera smoothing step per frame; avoids huge glides after stalls/tab-out. */
    private static final float MAX_FRAME_DT = 0.1f;

    /** Visual day/night cycle length; must match VulkanRenderer.calculateDayLighting. */
    private static final long DAY_CYCLE_MS = 120_000L;

    private final FarmState farm;
    private final Path saveSlot;
    private final int maxFrames;
    private final String screenshotPath;
    /**
     * Milliseconds added to the clock handed to renderer/HUD so --timeOfDay can pin the visual
     * day/night phase for deterministic screenshots. 0 = follow wall-clock (normal play). The
     * simulation and autosave timestamps deliberately keep using real time.
     */
    private final long timeOffsetMs;
    private final Camera camera = new Camera();
    private final InputState input = new InputState();
    private final SoundManager sound = new SoundManager();
    private final org.chrisgruber.cropfall.client.graphics.EffectManager effects =
            new org.chrisgruber.cropfall.client.graphics.EffectManager();
    /** A3.12 HUD motion state (intro, coin tick-up, XP ease, toasts, slot pulses, labels). */
    private final org.chrisgruber.cropfall.client.ui.HudMotion motion =
            new org.chrisgruber.cropfall.client.ui.HudMotion();
    /** A3.12 wither-warning scanner: one toast per crop instance entering the final minute. */
    private final WitherWatcher witherWatcher = new WitherWatcher();
    private Renderer renderer;
    private long window;
    private ScheduledExecutorService autosave;

    public FarmGame(FarmState farm, Path saveSlot, int maxFrames, String screenshotPath) {
        this(farm, saveSlot, maxFrames, screenshotPath, -1.0);
    }

    /**
     * @param timeOfDay visual day/night phase in [0,1) to pin the render clock to, or a negative
     *                  value to follow wall-clock (normal play). See {@link #timeOffsetMs}.
     */
    public FarmGame(FarmState farm, Path saveSlot, int maxFrames, String screenshotPath,
                    double timeOfDay) {
        this.farm = farm;
        this.saveSlot = saveSlot;
        this.maxFrames = maxFrames;
        this.screenshotPath = screenshotPath;
        // A3.12: seed the coin display with the loaded balance — loading a save must never replay
        // an earn as a tick-up animation.
        motion.seedCoins(farm.coins);
        if (timeOfDay < 0.0 || timeOfDay >= 1.0) {
            this.timeOffsetMs = 0L;
        } else {
            // Shift the wall clock so (now + offset) % cycle == timeOfDay * cycle at construction.
            long target = (long) (timeOfDay * DAY_CYCLE_MS);
            this.timeOffsetMs = ((target - System.currentTimeMillis()) % DAY_CYCLE_MS + DAY_CYCLE_MS)
                    % DAY_CYCLE_MS;
        }
    }

    public void run() {
        GLFWErrorCallback errorCb = GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) throw new IllegalStateException("glfwInit failed");
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        window = glfwCreateWindow(1280, 720, "Cropfall", NULL, NULL);
        if (window == NULL) {
            glfwTerminate();
            throw new IllegalStateException("glfwCreateWindow failed");
        }
        input.selX = farm.width / 2;
        input.selZ = farm.depth / 2;
        input.hasSelection = true;

        GLFWKeyCallback keyCb = glfwSetKeyCallback(window, this::onKey);
        GLFWMouseButtonCallback mouseCb = glfwSetMouseButtonCallback(window, this::onMouse);
        GLFWCursorPosCallback cursorCb = glfwSetCursorPosCallback(window, this::onCursorMove);
        GLFWFramebufferSizeCallback fbCb = glfwSetFramebufferSizeCallback(window,
                (win, w, h) -> {
                    if (renderer != null) renderer.resize(w, h);
                });
        glfwShowWindow(window);

        sound.init();
        renderer = new VulkanRenderer();
        try {
            renderer.init(window);
            if (screenshotPath != null) renderer.requestScreenshot(screenshotPath);
        } catch (Exception e) {
            log.error("Vulkan init failed; cannot render", e);
            cleanup(errorCb, keyCb, mouseCb, cursorCb, fbCb);
            throw new IllegalStateException(e);
        }

        autosave = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "autosave");
            t.setDaemon(true);
            return t;
        });
        autosave.scheduleAtFixedRate(this::autosaveNow, 30, 30, TimeUnit.SECONDS);

        long lastSimNanos = System.nanoTime();
        double acc = 0;
        double step = 1.0 / SIM_HZ;
        long frames = 0;
        long fpsWindowStart = System.nanoTime();
        int fpsCount = 0;
        updateTitle();
        try {
            while (!glfwWindowShouldClose(window) && (maxFrames <= 0 || frames < maxFrames)) {
                glfwPollEvents();
                long now = System.nanoTime();
                // Per-frame delta for camera smoothing, clamped so stalls/tab-out don't cause a huge step.
                float frameDt = Math.min(MAX_FRAME_DT, (float) ((now - lastSimNanos) / 1e9));
                camera.update(frameDt);
                // A3.12 HUD motion runs on the same clamped session dt as the camera — no wall
                // clock — and re-syncs the sim-driven values every frame so toasts, tick-ups and
                // labels animate deterministically.
                motion.update(frameDt);
                motion.setCoinTarget(farm.coins);
                motion.syncXp(farm.xp, farm.level);
                acc += (now - lastSimNanos) / 1e9;
                lastSimNanos = now;
                int steps = 0;
                boolean simChanged = false;
                long simVersionBefore = farm.version;
                while (acc >= step && steps < 5) {
                    farm.tick(System.currentTimeMillis());
                    acc -= step;
                    steps++;
                }
                if (farm.version != simVersionBefore) {
                    simChanged = true;
                }
                // A3.12 wither warnings: SIM clock — the same one readyAt/witherAt are stamped
                // with (the visual clock's --timeOfDay offset must not shift these).
                for (String msg : witherWatcher.poll(farm, System.currentTimeMillis())) {
                    motion.pushToast(msg);
                }
                long nowMs = System.currentTimeMillis() + timeOffsetMs; // visual clock (see field)
                sound.updateAmbience(nowMs); // B4: crossfade/schedule ambience for this frame's time
                // A3.13 night fireflies: same visual clock and the same night rule as the ambience,
                // so fireflies and crickets always agree on what "night" means.
                float timeOfDay = (float) ((nowMs % DAY_CYCLE_MS) / (double) DAY_CYCLE_MS);
                effects.tickAmbient(timeOfDay,
                        farm.width * FarmMeshBuilder.PITCH / 2f,
                        farm.depth * FarmMeshBuilder.PITCH / 2f, nowMs);
                int fbW;
                int fbH;
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    IntBuffer w = stack.mallocInt(1);
                    IntBuffer h = stack.mallocInt(1);
                    glfwGetFramebufferSize(window, w, h);
                    fbW = w.get(0);
                    fbH = h.get(0);
                }
                renderer.render(farm, camera, input, effects, motion, fbW, fbH,
                        input.hasSelection ? input.selX : -1,
                        input.hasSelection ? input.selZ : -1, nowMs);
                frames++;
                fpsCount++;
                if (simChanged) updateTitle();
                long fpsElapsed = System.nanoTime() - fpsWindowStart;
                if (fpsElapsed >= 2_000_000_000L) {
                    double fps = fpsCount * 1e9 / (double) fpsElapsed;
                    log.info("fps={} frames={} coins={} xp={} level={}",
                            String.format("%.1f", fps), frames, farm.coins, farm.xp, farm.level);
                    fpsWindowStart = System.nanoTime();
                    fpsCount = 0;
                }
            }
        } finally {
            log.info("SMOKE frames={} (maxFrames={})", frames, maxFrames);
            autosave.shutdown();
            try {
                autosave.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            autosaveNow();
            cleanup(errorCb, keyCb, mouseCb, cursorCb, fbCb);
        }
    }

    private void cleanup(GLFWErrorCallback errorCb, GLFWKeyCallback keyCb,
                         GLFWMouseButtonCallback mouseCb, GLFWCursorPosCallback cursorCb,
                         GLFWFramebufferSizeCallback fbCb) {
        if (renderer != null) {
            try {
                renderer.cleanup();
            } catch (Throwable t) {
                log.warn("renderer cleanup failed", t);
            }
            renderer = null;
        }
        sound.cleanup();
        if (keyCb != null) keyCb.free();
        if (mouseCb != null) mouseCb.free();
        if (cursorCb != null) cursorCb.free();
        if (fbCb != null) fbCb.free();
        if (window != NULL) {
            glfwDestroyWindow(window);
            window = NULL;
        }
        glfwTerminate();
        errorCb.free();
    }

    // ---- input ----

    private double lastCursorX = -1;
    private double lastCursorY = -1;
    private boolean dragging = false;

    private void onCursorMove(long win, double x, double y) {
        if (dragging && lastCursorX >= 0) {
            camera.orbit((float) (x - lastCursorX) * 0.3f, (float) (lastCursorY - y) * 0.3f);
        }
        lastCursorX = x;
        lastCursorY = y;
        // A2.9 hover highlight: track the plot under the cursor while just moving the mouse
        // (not orbiting, not clicking through the modal sell panel).
        if (!dragging && !input.sellPanelOpen) {
            int[] plot = plotUnderCursor();
            input.hoverX = plot != null ? plot[0] : -1;
            input.hoverZ = plot != null ? plot[1] : -1;
        } else {
            input.hoverX = -1;
            input.hoverZ = -1;
        }
    }

    /** Plot grid coords under the cursor, or null when the ray misses the farm. */
    private int[] plotUnderCursor() {
        int fbW;
        int fbH;
        int winW;
        int winH;
        double mx;
        double my;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            glfwGetFramebufferSize(window, w, h);
            fbW = w.get(0);
            fbH = h.get(0);
            IntBuffer ww = stack.mallocInt(1);
            IntBuffer wh = stack.mallocInt(1);
            glfwGetWindowSize(window, ww, wh);
            winW = ww.get(0);
            winH = wh.get(0);
            DoubleBuffer x = stack.mallocDouble(1);
            DoubleBuffer y = stack.mallocDouble(1);
            glfwGetCursorPos(window, x, y);
            mx = x.get(0);
            my = y.get(0);
        }
        // Same HiDPI conversion as pickAtCursor: GLFW points -> framebuffer pixels.
        double[] pix = Camera.cursorToPixels(mx, my, winW, winH, fbW, fbH);
        float[] ray = camera.pickRay(pix[0], pix[1], fbW, fbH);
        float[] ground = Camera.intersectGround(ray);
        if (ground == null) return null;
        return FarmMeshBuilder.worldToPlot(farm, ground[0], ground[1]);
    }

    private void onMouse(long win, int button, int action, int mods) {
        if (button == GLFW_MOUSE_BUTTON_LEFT && action == GLFW_PRESS) {
            dragging = true;
            pickAtCursor(true);
        } else if (button == GLFW_MOUSE_BUTTON_LEFT) {
            dragging = false;
        }
    }

    private void pickAtCursor(boolean applyTool) {
        int fbW;
        int fbH;
        int winW;
        int winH;
        double mx;
        double my;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            glfwGetFramebufferSize(window, w, h);
            fbW = w.get(0);
            fbH = h.get(0);
            IntBuffer ww = stack.mallocInt(1);
            IntBuffer wh = stack.mallocInt(1);
            glfwGetWindowSize(window, ww, wh);
            winW = ww.get(0);
            winH = wh.get(0);
            DoubleBuffer x = stack.mallocDouble(1);
            DoubleBuffer y = stack.mallocDouble(1);
            glfwGetCursorPos(window, x, y);
            mx = x.get(0);
            my = y.get(0);
        }

        // GLFW reports the cursor in window screen coordinates (points), but pickRay and the HUD hit
        // tests work in framebuffer pixels — on HiDPI displays those differ by the content scale
        // (2x on Retina), so raw coordinates would land every click far from the cursor. Convert once
        // here; all consumers below must use pixel space.
        double[] pix = Camera.cursorToPixels(mx, my, winW, winH, fbW, fbH);
        mx = pix[0];
        my = pix[1];

        // Market sell panel is modal: while open, every click is consumed by it (a row sells,
        // the title/padding does nothing, and a click outside dismisses without touching the world).
        if (input.sellPanelOpen) {
            var click = org.chrisgruber.cropfall.client.ui.HudBuilder.hitTestSellPanel(mx, my, fbW, fbH, farm);
            switch (click.action()) {
                case OUTSIDE_PANEL -> input.sellPanelOpen = false;
                case DEAD_ZONE -> { }
                case SELL_CROP -> sellCropAtMarket(click.crop());
                case SELL_ALL -> sellEverythingAtMarket();
                case BUY_FERTILIZER -> buyFertilizerAtMarket();
                case BUY_SEEDS -> buySeedsAtMarket(click.crop());
            }
            updateTitle();
            return;
        }

        // Check if click hit bottom hotbar slots
        int slot = org.chrisgruber.cropfall.client.ui.HudBuilder.getClickedSlot(mx, my, fbW, fbH);
        if (slot != -1) {
            switch (slot) {
                case 0 -> input.tool = Tool.PLOW;
                case 1 -> {
                    input.tool = Tool.PLANT;
                    input.crop = CropType.WHEAT;
                }
                case 2 -> {
                    input.tool = Tool.PLANT;
                    input.crop = CropType.CARROT;
                }
                case 3 -> {
                    input.tool = Tool.PLANT;
                    input.crop = CropType.PUMPKIN;
                }
                case 4 -> input.tool = Tool.HARVEST;
            }
            uiSlotChosen(slot); // A3.12: UI_CLICK + slot pulse (shared with keys 1-5)
            updateTitle();
            return;
        }

        float[] ray = camera.pickRay(mx, my, fbW, fbH);
        float[] ground = Camera.intersectGround(ray);
        if (ground == null) return;
        // Tier-1 #1: clicking the pond refills the watering can — location-based, works with any
        // tool, and deliberately does NOT touch the plot selection (the click is off-grid).
        if (SetDressingBuilder.pointInPond(farm, ground[0], ground[1])) {
            refillCanAtPond();
            return;
        }
        int[] plot = FarmMeshBuilder.worldToPlot(farm, ground[0], ground[1]);
        if (plot == null) return;
        input.selX = plot[0];
        input.selZ = plot[1];
        input.hasSelection = true;
        if (applyTool) applyTool(plot[0], plot[1]);
        updateTitle();
    }

    private void onKey(long win, int key, int scancode, int action, int mods) {
        if (action != GLFW_PRESS) return;
        long now = System.currentTimeMillis();
        switch (key) {
            case GLFW_KEY_ESCAPE -> glfwSetWindowShouldClose(window, true);
            case GLFW_KEY_1 -> {
                input.tool = Tool.PLOW;
                uiSlotChosen(0); // A3.12: click + pulse feedback for keyboard tool choice too
            }
            case GLFW_KEY_2 -> {
                input.tool = Tool.PLANT;
                input.crop = CropType.WHEAT;
                uiSlotChosen(1);
            }
            case GLFW_KEY_3 -> {
                input.tool = Tool.PLANT;
                input.crop = CropType.CARROT;
                uiSlotChosen(2);
            }
            case GLFW_KEY_4 -> {
                input.tool = Tool.PLANT;
                input.crop = CropType.PUMPKIN;
                uiSlotChosen(3);
            }
            case GLFW_KEY_5 -> {
                input.tool = Tool.HARVEST;
                uiSlotChosen(4);
            }
            case GLFW_KEY_S -> {
                input.sellPanelOpen = !input.sellPanelOpen;
                sound.play(SoundId.UI_CLICK);
            }
            case GLFW_KEY_E -> expandFarm();
            case GLFW_KEY_C -> input.cycleCrop(1);
            case GLFW_KEY_TAB -> cycleSelection(1);
            case GLFW_KEY_SPACE -> {
                if (input.hasSelection) applyTool(input.selX, input.selZ);
            }
            case GLFW_KEY_H -> harvestAll(now);
            case GLFW_KEY_F -> fertilizeSelected();
            case GLFW_KEY_M -> sound.toggleMusic();
            case GLFW_KEY_LEFT -> camera.orbit(-6, 0);
            case GLFW_KEY_RIGHT -> camera.orbit(6, 0);
            case GLFW_KEY_UP -> camera.orbit(0, 4);
            case GLFW_KEY_DOWN -> camera.orbit(0, -4);
            case GLFW_KEY_EQUAL -> camera.zoom(0.9f);
            case GLFW_KEY_MINUS -> camera.zoom(1.1f);
            case GLFW_KEY_R -> camera.reset();
            default -> {
                return;
            }
        }
        updateTitle();
    }

    private void cycleSelection(int dir) {
        if (!input.hasSelection) {
            input.selX = 0;
            input.selZ = 0;
            input.hasSelection = true;
            return;
        }
        int i = input.selZ * farm.width + input.selX;
        i = (i + dir + farm.width * farm.depth) % (farm.width * farm.depth);
        input.selX = i % farm.width;
        input.selZ = i / farm.width;
    }

    /** Applies the current tool; ACT mode does the smart thing per plot state. */
    void applyTool(int x, int z) {
        long now = System.currentTimeMillis();
        Plot p = farm.plot(x, z);
        PlotState stateBefore = p.state;
        int levelBefore = farm.level;
        boolean acted = false;
        SoundId successSound = null;
        // A3.13: effects are spawned by the action that succeeded, NOT guessed from the post-action
        // plot state — the old guesswork showed plow dirt on harvest (harvest resets to PLOWED) and
        // golden sparkles + a stale hardcoded "+25" badge on plant (left over from the pre-inventory
        // era when harvest paid coins directly).
        float cx = FarmMeshBuilder.centerX(farm, x);
        float cz = FarmMeshBuilder.centerZ(farm, z);
        switch (input.tool) {
            case PLOW -> {
                acted = farm.plow(x, z);
                if (acted) {
                    successSound = SoundId.PLOW;
                    effects.spawnPlow(cx, cz, now);
                }
            }
            case PLANT -> {
                acted = farm.plant(x, z, input.crop, now);
                if (acted) {
                    successSound = SoundId.PLANT;
                    effects.spawnPlantLeaves(cx, cz, now);
                } else {
                    toastIfNoSeeds(p, input.crop); // Tier-1 #2: name the blocker when it was seeds
                }
            }
            case WATER -> {
                acted = farm.water(x, z, now);
                if (acted) {
                    successSound = SoundId.WATER;
                    effects.spawnWaterSplash(cx, cz, now);
                } else {
                    toastIfCanEmpty(p); // Tier-1 #1: name the blocker when it was the empty can
                }
            }
            case HARVEST -> {
                CropType harvestedCrop = p.crop;      // capture before harvest() clears the plot
                boolean highQuality = p.fertilized;   // drives quality AND the label tint
                long earned = farm.harvest(x, z, now);
                // stateBefore (not p.state): harvest() mutates a WITHERED plot to PLOWED,
                // so clearing withered must be judged on the pre-action state.
                acted = earned > 0 || stateBefore == PlotState.WITHERED;
                if (earned > 0) {
                    successSound = SoundId.HARVEST;
                    effects.spawnHarvest(cx, cz, now);
                    pushHarvestLabel(harvestedCrop, highQuality, cx, cz);
                } else if (stateBefore == PlotState.WITHERED) {
                    effects.spawnWitherPuff(cx, cz, now); // gray crumble on clear
                }
            }
            case ACT -> {
                switch (stateBefore) {
                    case GRASS -> {
                        acted = farm.plow(x, z);
                        if (acted) {
                            successSound = SoundId.PLOW;
                            effects.spawnPlow(cx, cz, now);
                        }
                    }
                    case PLOWED -> {
                        acted = farm.plant(x, z, input.crop, now);
                        if (acted) {
                            successSound = SoundId.PLANT;
                            effects.spawnPlantLeaves(cx, cz, now);
                        } else {
                            toastIfNoSeeds(p, input.crop); // Tier-1 #2: same seed feedback as PLANT tool
                        }
                    }
                    case GROWING -> {
                        acted = farm.water(x, z, now);
                        if (acted) {
                            successSound = SoundId.WATER;
                            effects.spawnWaterSplash(cx, cz, now);
                        } else {
                            toastIfCanEmpty(p); // Tier-1 #1: same empty-can feedback as the WATER tool
                        }
                    }
                    case READY, WITHERED -> {
                        CropType harvestedCrop = p.crop;   // same pre-mutation capture as above
                        boolean highQuality = p.fertilized;
                        long earned = farm.harvest(x, z, now);
                        // Same pre-action-state check as the HARVEST tool case.
                        acted = earned > 0 || stateBefore == PlotState.WITHERED;
                        if (earned > 0) {
                            successSound = SoundId.HARVEST;
                            effects.spawnHarvest(cx, cz, now);
                            pushHarvestLabel(harvestedCrop, highQuality, cx, cz);
                        } else if (stateBefore == PlotState.WITHERED) {
                            effects.spawnWitherPuff(cx, cz, now);
                        }
                    }
                }
            }
        }
        if (acted) {
            if (successSound != null) sound.play(successSound);
            if (successSound == SoundId.HARVEST && farm.level > levelBefore) {
                sound.play(SoundId.LEVEL_UP);
                camera.triggerShake(0.4f); // A3.11: level-up kick
            }
            announceProgress(levelBefore); // A3.12: level-up / crop-unlock toasts
            updateTitle();
        } else {
            // Failed action: give the player audible feedback instead of silence.
            sound.play(SoundId.DENIED);
        }
    }

    /** A3.12 floating "+1 CROP" label at the harvested plot; HIGH quality (fertilized) reads green. */
    private void pushHarvestLabel(CropType crop, boolean highQuality, float wx, float wz) {
        String name = crop != null ? crop.displayName.toUpperCase() : "CROP";
        if (highQuality) {
            motion.pushLabel(wx, 0.9f, wz, "+1 " + name, 0.55f, 0.95f, 0.60f);
        } else {
            motion.pushLabel(wx, 0.9f, wz, "+1 " + name, 1.0f, 0.88f, 0.25f);
        }
    }

    /** A3.12 toasts for a level-up and any crop unlocks crossed between the two levels. */
    private void announceProgress(int levelBefore) {
        if (farm.level <= levelBefore) return;
        motion.pushToast("LEVEL UP! LEVEL " + farm.level);
        for (CropType c : CropType.values()) {
            if (c.requiredLevel > levelBefore && c.requiredLevel <= farm.level) {
                motion.pushToast(c.displayName.toUpperCase() + " UNLOCKED");
            }
        }
    }

    private void harvestAll(long now) {
        long total = 0;
        int levelBefore = farm.level;
        for (int[] rc : farm.readyPlots()) {
            Plot p = farm.plot(rc[0], rc[1]);
            CropType harvestedCrop = p.crop;    // capture before harvest() clears the plot
            boolean highQuality = p.fertilized;
            float cx = FarmMeshBuilder.centerX(farm, rc[0]);
            float cz = FarmMeshBuilder.centerZ(farm, rc[1]);
            long earned = farm.harvest(rc[0], rc[1], now);
            if (earned > 0) {
                total += earned;
                effects.spawnHarvest(cx, cz, now);
                pushHarvestLabel(harvestedCrop, highQuality, cx, cz); // pool caps the swarm
            }
        }
        if (total > 0) {
            // One pooled source per play call, so this never cuts off other active sounds.
            sound.play(SoundId.HARVEST);
            camera.triggerShake(0.28f); // A3.11: harvest-all kick
            if (farm.level > levelBefore) {
                sound.play(SoundId.LEVEL_UP);
                camera.triggerShake(0.4f); // stronger kick wins when both fire
            }
            announceProgress(levelBefore); // A3.12: level-up / crop-unlock toasts
            log.info("harvest-all: +{} coins", total);
        }
        updateTitle();
    }

    /** Sells one crop's whole stack at its current market price; coin feedback via sound + log. */
    private void sellCropAtMarket(CropType crop) {
        long now = System.currentTimeMillis();
        long units = farm.inventory.count(crop);
        long earned = farm.sellHeld(crop, now);
        if (earned > 0) {
            sound.play(SoundId.SELL);
            log.info("sold {}x {} at market price: +{} coins", units, crop.displayName, earned);
        } else {
            // Row vanished between paint and click (or empty stack): audible no-op instead of silence.
            sound.play(SoundId.DENIED);
        }
    }

    /** Sells every unit held at current market prices; coin feedback via sound + log. */
    private void sellEverythingAtMarket() {
        long earned = farm.sellEverything(System.currentTimeMillis());
        if (earned > 0) {
            sound.play(SoundId.SELL);
            log.info("sold entire barn at market prices: +{} coins", earned);
        } else {
            sound.play(SoundId.DENIED);
        }
    }

    /**
     * Buys one fertilizer bag from the market panel's buy row. The SELL chime doubles as the
     * transaction sound (coins change hands either direction); DENIED with a logged reason when
     * short on coins, mirroring {@link #expandFarm}'s refusal pattern.
     */
    private void buyFertilizerAtMarket() {
        if (farm.buyFertilizerBag()) {
            sound.play(SoundId.SELL);
            log.info("bought fertilizer bag for {} coins: {} held",
                    FarmState.FERTILIZER_BAG_PRICE, farm.fertilizerBags);
        } else {
            sound.play(SoundId.DENIED);
            log.info("fertilizer purchase refused: costs {} coins, have {}",
                    FarmState.FERTILIZER_BAG_PRICE, farm.coins);
        }
    }

    /**
     * Tier-1 #2: buys one seed packet ({@link FarmState#SEED_PACKET_SIZE} seeds) of {@code crop}
     * from the market panel's seed shop. Same transaction pattern as {@link #buyFertilizerAtMarket}:
     * SELL chime on success, DENIED plus a logged reason when short on coins.
     */
    private void buySeedsAtMarket(CropType crop) {
        if (farm.buySeeds(crop, FarmState.SEED_PACKET_SIZE)) {
            sound.play(SoundId.SELL);
            log.info("bought {}x {} seeds for {} coins: {} held",
                    FarmState.SEED_PACKET_SIZE, crop.displayName,
                    (long) FarmState.SEED_PACKET_SIZE * crop.seedCost, farm.seeds.count(crop));
        } else {
            sound.play(SoundId.DENIED);
            log.info("seed purchase refused: {}x {} costs {} coins, have {}",
                    FarmState.SEED_PACKET_SIZE, crop.displayName,
                    (long) FarmState.SEED_PACKET_SIZE * crop.seedCost, farm.coins);
        }
    }

    /**
     * Tier-1 #2 feedback for a refused planting: when the plot was plantable in every other
     * respect (PLOWED, level gate passed) and the ONLY blocker was an empty seed store, say so —
     * the generic DENIED buzz alone does not teach where seeds come from. Safe after the failed
     * call: plant() mutates nothing on any refusal path, so {@code p} still shows pre-action state.
     */
    private void toastIfNoSeeds(Plot p, CropType crop) {
        if (farm.seeds.count(crop) <= 0 && p.state == PlotState.PLOWED
                && crop.requiredLevel <= farm.level) {
            motion.pushToast("NO " + crop.displayName.toUpperCase()
                    + " SEEDS - BUY AT MARKET [S]");
        }
    }

    /**
     * Tier-1 #1 pond interaction: a click on the pond (see {@link SetDressingBuilder#pointInPond})
     * refills the watering can. A real refill gets the WATER cue plus a splash at the pond itself;
     * an already-full can just acknowledges with UI_CLICK so the player knows the click landed.
     */
    private void refillCanAtPond() {
        if (farm.refillCan()) {
            sound.play(SoundId.WATER);
            SetDressingBuilder.PondRect pond = SetDressingBuilder.pondRect(farm);
            effects.spawnWaterSplash(pond.cx(), pond.cz(), System.currentTimeMillis());
            log.info("watering can refilled at the pond: {}/{}", farm.canWater, FarmState.CAN_CAPACITY);
        } else {
            sound.play(SoundId.UI_CLICK); // already full: acknowledge, nothing changed
        }
    }

    /**
     * Tier-1 #1 feedback for a refused watering: when the plot was otherwise waterable (GROWING,
     * below max moisture) and the ONLY blocker was an empty can, say so — the generic DENIED buzz
     * alone does not teach where to refill. Safe after the failed call: water() mutates nothing
     * on any refusal path, so {@code p} still shows the pre-action state.
     */
    private void toastIfCanEmpty(Plot p) {
        if (farm.canWater <= 0 && p.state == PlotState.GROWING
                && p.moisture < FarmState.MOISTURE_MAX) {
            motion.pushToast("CAN EMPTY - CLICK THE POND TO REFILL");
        }
    }

    /**
     * Applies fertilizer to the selected plot with [F]: consumes a bag, marks the crop for HIGH
     * quality yield. No selection is a silent no-op (same contract as SPACE); anything fertilize()
     * refuses — not GROWING, already fertilized, no bags — gets the DENIED cue. Success feedback:
     * the FERTILIZE chime plus the inspector's FERT tag / bag-count drop on the next frame.
     */
    private void fertilizeSelected() {
        if (!input.hasSelection) return;
        boolean applied = farm.fertilize(input.selX, input.selZ);
        if (applied) {
            sound.play(SoundId.FERTILIZE);
            log.info("fertilized plot [{},{}]: {} bags left",
                    input.selX, input.selZ, farm.fertilizerBags);
        } else {
            sound.play(SoundId.DENIED);
        }
    }

    /**
     * Buys the next land ring via {@link FarmState#expand()}: ka-ching on success, DENIED with a
     * reason in the log when at the cap or short on coins. The renderer needs no rebuild plumbing —
     * it rebuilds the whole mesh from the farm every frame and sizes its buffers for MAX_FARM_SIZE.
     */
    private void expandFarm() {
        if (!farm.canExpand()) {
            sound.play(SoundId.DENIED);
            log.info("expansion refused: farm already at the {}x{} cap", farm.width, farm.depth);
            return;
        }
        long cost = farm.expansionCost();
        if (farm.coins < cost) {
            sound.play(SoundId.DENIED);
            log.info("expansion refused: next ring costs {} coins, have {}", cost, farm.coins);
            return;
        }
        boolean expanded = farm.expand(); // re-checked internally; cannot fail between the two checks (single-threaded input)
        if (expanded && input.hasSelection) {
            // expand() re-indexes every plot +1 per axis into a new grid; shift the selection by
            // the same offset so the highlight stays on the same physical tile. With nothing
            // selected (hasSelection == false) the stale selX/selZ are never read as valid —
            // every consumer gates on hasSelection or bounds — so they stay untouched.
            input.selX++;
            input.selZ++;
        }
        sound.play(SoundId.SELL);
        motion.pushToast("FARM EXPANDED TO " + farm.width + "X" + farm.depth); // A3.12
        log.info("expanded farm to {}x{} for {} coins", farm.width, farm.depth, cost);
    }

    /** A3.12 shared feedback for choosing a hotbar tool: click chime plus the slot's gold pulse. */
    private void uiSlotChosen(int slot) {
        sound.play(SoundId.UI_CLICK);
        motion.pulseSlot(slot);
    }

    private void updateTitle() {
        // Window title displays strictly the game name; in-engine HUD communicates all game state.
        if (window != NULL) {
            glfwSetWindowTitle(window, "Cropfall");
        }
    }

    private void autosaveNow() {
        if (saveSlot == null) return;
        try {
            java.nio.file.Files.createDirectories(saveSlot.getParent());
            FarmSave.save(farm, saveSlot, System.currentTimeMillis());
            log.info("autosaved: coins={} xp={} level={}", farm.coins, farm.xp, farm.level);
        } catch (Exception e) {
            log.error("autosave failed", e);
        }
    }
}
