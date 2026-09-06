package org.chrisgruber.cropfall.server;

import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.PlotState;

/**
 * NetTank-style protocol messages for the authoritative Farmville server.
 * Format on wire: COMMAND [args...]\n
 */
public sealed interface FarmMessage permits
        FarmMessage.Connect,
        FarmMessage.FarmSnapshot,
        FarmMessage.PlotUpdate,
        FarmMessage.PlayerAction,
        FarmMessage.BalanceUpdate,
        FarmMessage.ErrorMessage {

    /** Client -> Server: Connect with a unique player ID. */
    record Connect(String playerId) implements FarmMessage {
        public Connect {
            if (playerId == null || playerId.isBlank()) {
                throw new IllegalArgumentException("playerId must not be blank");
            }
        }
    }

    /** Server -> Client: Initial snapshot of the farm dimensions and player state. */
    record FarmSnapshot(int width, int depth, long coins, long xp, int level) implements FarmMessage {
        public FarmSnapshot {
            if (width <= 0 || depth <= 0) throw new IllegalArgumentException("dimensions must be positive");
            if (coins < 0 || xp < 0 || level < 1) throw new IllegalArgumentException("invalid balance values");
        }
    }

    /** Server -> Client: State delta for an individual plot. */
    record PlotUpdate(int x, int z, PlotState state, CropType crop, boolean watered,
                      long readyAtMillis, long witherAtMillis) implements FarmMessage {
        public PlotUpdate {
            if (state == null) throw new IllegalArgumentException("state must not be null");
        }
    }

    /** Client -> Server: Request to execute a tool/action on a specific coordinate. */
    record PlayerAction(int x, int z, ActionType action, CropType crop) implements FarmMessage {
        public PlayerAction {
            if (action == null) throw new IllegalArgumentException("action must not be null");
        }
    }

    /** Server -> Client: Currency and progression balance update. */
    record BalanceUpdate(long coins, long xp, int level) implements FarmMessage {
        public BalanceUpdate {
            if (coins < 0 || xp < 0 || level < 1) throw new IllegalArgumentException("invalid balance values");
        }
    }

    /** Server -> Client or bidirectional error message. */
    record ErrorMessage(String code, String message) implements FarmMessage {
        public ErrorMessage {
            if (code == null || code.isBlank()) throw new IllegalArgumentException("code must not be blank");
            if (message == null) message = "";
        }
    }
}
