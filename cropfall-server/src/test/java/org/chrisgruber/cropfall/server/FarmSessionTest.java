package org.chrisgruber.cropfall.server;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

class FarmSessionTest {

    @Test
    void initialSyncGeneratesSnapshotAndPlots() {
        FarmSession session = new FarmSession("player-1", 4, 4, 250);
        List<FarmMessage> sync = session.createInitialSync();

        assertEquals(1 + 16, sync.size());
        assertInstanceOf(FarmMessage.FarmSnapshot.class, sync.get(0));
        FarmMessage.FarmSnapshot snap = (FarmMessage.FarmSnapshot) sync.get(0);
        assertEquals(4, snap.width());
        assertEquals(4, snap.depth());
        assertEquals(250, snap.coins());
    }

    @Test
    void authoritativePlowPlantWaterHarvestFlow() {
        FarmSession session = new FarmSession("player-1", 3, 3, 200);
        long now = 10_000L;

        // 1. Plow
        List<FarmMessage> plowRes = session.handleAction(
                new FarmMessage.PlayerAction(0, 0, ActionType.PLOW, null), now);
        assertEquals(2, plowRes.size()); // PlotUpdate + BalanceUpdate
        assertInstanceOf(FarmMessage.PlotUpdate.class, plowRes.get(0));
        assertEquals(PlotState.PLOWED, ((FarmMessage.PlotUpdate) plowRes.get(0)).state());

        // 2. Plant Wheat
        List<FarmMessage> plantRes = session.handleAction(
                new FarmMessage.PlayerAction(0, 0, ActionType.PLANT, CropType.WHEAT), now);
        assertEquals(2, plantRes.size());
        FarmMessage.PlotUpdate plotUp = (FarmMessage.PlotUpdate) plantRes.get(0);
        assertEquals(PlotState.GROWING, plotUp.state());
        assertEquals(CropType.WHEAT, plotUp.crop());
        assertEquals(190, ((FarmMessage.BalanceUpdate) plantRes.get(1)).coins());

        // 3. Water
        List<FarmMessage> waterRes = session.handleAction(
                new FarmMessage.PlayerAction(0, 0, ActionType.WATER, null), now);
        assertEquals(2, waterRes.size());
        assertTrue(((FarmMessage.PlotUpdate) waterRes.get(0)).watered());

        // 4. Tick past growth time
        List<FarmMessage> tickRes = session.tick(now + 60_000L);
        assertEquals(1, tickRes.size());
        assertEquals(PlotState.READY, ((FarmMessage.PlotUpdate) tickRes.get(0)).state());

        // 5. Harvest
        List<FarmMessage> harvestRes = session.handleAction(
                new FarmMessage.PlayerAction(0, 0, ActionType.HARVEST, null), now + 60_000L);
        assertEquals(2, harvestRes.size());
        assertEquals(PlotState.PLOWED, ((FarmMessage.PlotUpdate) harvestRes.get(0)).state());
        // Harvest now yields inventory produce, not coins; balance is unchanged.
        assertEquals(190, ((FarmMessage.BalanceUpdate) harvestRes.get(1)).coins());
    }

    @Test
    void rejectsCheatingAndIllegalMoves() {
        FarmSession session = new FarmSession("cheater", 3, 3, 5); // only 5 coins
        long now = 1_000L;

        // Try planting on unplowed grass
        List<FarmMessage> r1 = session.handleAction(
                new FarmMessage.PlayerAction(0, 0, ActionType.PLANT, CropType.WHEAT), now);
        assertInstanceOf(FarmMessage.ErrorMessage.class, r1.get(0));

        // Plow plot
        session.handleAction(new FarmMessage.PlayerAction(0, 0, ActionType.PLOW, null), now);

        // Try planting Wheat with only 5 coins (costs 10)
        List<FarmMessage> r2 = session.handleAction(
                new FarmMessage.PlayerAction(0, 0, ActionType.PLANT, CropType.WHEAT), now);
        assertInstanceOf(FarmMessage.ErrorMessage.class, r2.get(0));

        // Try out of bounds
        List<FarmMessage> r3 = session.handleAction(
                new FarmMessage.PlayerAction(99, 99, ActionType.PLOW, null), now);
        assertInstanceOf(FarmMessage.ErrorMessage.class, r3.get(0));
    }
}
