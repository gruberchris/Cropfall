package org.chrisgruber.cropfall.server;

import java.util.ArrayList;
import java.util.List;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;

/**
 * Authoritative session managing a player's farm simulation on the server.
 * Validates player actions, applies game rules, and generates state deltas.
 */
public final class FarmSession {
    private final String playerId;
    private final FarmState farm;
    private final PlotState[][] previousStates;

    public FarmSession(String playerId, int width, int depth, long initialCoins) {
        this.playerId = playerId;
        this.farm = new FarmState(width, depth, initialCoins);
        this.previousStates = new PlotState[width][depth];
        cacheStates();
    }

    public String playerId() {
        return playerId;
    }

    public FarmState farm() {
        return farm;
    }

    /** Generate initial synchronization payload (FAR snapshot + all non-grass plots). */
    public List<FarmMessage> createInitialSync() {
        List<FarmMessage> messages = new ArrayList<>();
        messages.add(new FarmMessage.FarmSnapshot(farm.width, farm.depth, farm.coins, farm.xp, farm.level));
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                Plot p = farm.plot(x, z);
                messages.add(toPlotUpdate(x, z, p));
            }
        }
        return messages;
    }

    /** Execute a validated player action against authoritative simulation. */
    public List<FarmMessage> handleAction(FarmMessage.PlayerAction action, long nowMillis) {
        List<FarmMessage> responses = new ArrayList<>();
        int x = action.x();
        int z = action.z();

        if (x < 0 || x >= farm.width || z < 0 || z >= farm.depth) {
            responses.add(new FarmMessage.ErrorMessage("OUT_OF_BOUNDS", "Coordinates outside farm grid: " + x + "," + z));
            return responses;
        }

        boolean success = false;
        String failureReason = null;

        switch (action.action()) {
            case PLOW -> {
                success = farm.plow(x, z);
                if (!success) failureReason = "Plot cannot be plowed (current state: " + farm.plot(x, z).state + ")";
            }
            case PLANT -> {
                CropType crop = action.crop();
                if (crop == null) {
                    failureReason = "No crop specified for PLANT action";
                } else if (farm.level < crop.requiredLevel) {
                    failureReason = "Crop requires level " + crop.requiredLevel + " (current: " + farm.level + ")";
                } else if (farm.seeds.count(crop) <= 0) {
                    // Tier-1 #2: planting consumes held seeds bought at the market, not coins.
                    failureReason = "No " + crop.displayName + " seeds held - buy packets at the market";
                } else {
                    success = farm.plant(x, z, crop, nowMillis);
                    if (!success) failureReason = "Plot cannot be planted (current state: " + farm.plot(x, z).state + ")";
                }
            }
            case WATER -> {
                success = farm.water(x, z, nowMillis);
                if (!success) failureReason = "Plot cannot be watered (must be unwatered GROWING)";
            }
            case HARVEST -> {
                Plot p = farm.plot(x, z);
                if (p.state == PlotState.READY || p.state == PlotState.WITHERED) {
                    long earned = farm.harvest(x, z, nowMillis);
                    success = true;
                } else {
                    failureReason = "Plot is not ready to harvest (current state: " + p.state + ")";
                }
            }
        }

        if (success) {
            Plot p = farm.plot(x, z);
            responses.add(toPlotUpdate(x, z, p));
            responses.add(new FarmMessage.BalanceUpdate(farm.coins, farm.xp, farm.level));
            previousStates[x][z] = p.state;
        } else {
            responses.add(new FarmMessage.ErrorMessage("ACTION_REJECTED", failureReason != null ? failureReason : "Action failed"));
        }

        return responses;
    }

    /** Tick simulation and generate state deltas for any plots whose state changed. */
    public List<FarmMessage> tick(long nowMillis) {
        farm.tick(nowMillis);
        List<FarmMessage> deltas = new ArrayList<>();

        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                Plot p = farm.plot(x, z);
                if (p.state != previousStates[x][z]) {
                    deltas.add(toPlotUpdate(x, z, p));
                    previousStates[x][z] = p.state;
                }
            }
        }
        return deltas;
    }

    private void cacheStates() {
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                previousStates[x][z] = farm.plot(x, z).state;
            }
        }
    }

    private FarmMessage.PlotUpdate toPlotUpdate(int x, int z, Plot p) {
        return new FarmMessage.PlotUpdate(x, z, p.state, p.crop, p.watered, p.readyAtMillis, p.witherAtMillis);
    }
}
