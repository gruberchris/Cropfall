package org.chrisgruber.cropfall.client.graphics;

import org.chrisgruber.cropfall.client.ui.HudMotion;
import org.chrisgruber.cropfall.common.sim.FarmState;

/** Game-owned renderer abstraction (wiki hedge: lets a future backend swap without touching sim). */
public interface Renderer {
    void init(long windowHandle) throws Exception;

    default void render(FarmState farm, Camera camera, int fbW, int fbH, int selX, int selZ, long nowMillis) {
        render(farm, camera, null, null, fbW, fbH, selX, selZ, nowMillis);
    }

    /** Convenience overload without HUD motion state (delegates with a null {@code HudMotion}). */
    default void render(FarmState farm, Camera camera, org.chrisgruber.cropfall.client.engine.InputState input,
                        EffectManager effects, int fbW, int fbH, int selX, int selZ, long nowMillis) {
        render(farm, camera, input, effects, null, fbW, fbH, selX, selZ, nowMillis);
    }

    void render(FarmState farm, Camera camera, org.chrisgruber.cropfall.client.engine.InputState input,
                EffectManager effects, HudMotion motion,
                int fbW, int fbH, int selX, int selZ, long nowMillis);

    void resize(int width, int height);

    /** Next rendered frame is also copied to a PNG file (visual-regression aid). */
    default void requestScreenshot(String path) {}

    void cleanup();

    String backendName();
}
