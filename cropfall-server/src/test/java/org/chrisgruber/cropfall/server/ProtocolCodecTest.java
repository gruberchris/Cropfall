package org.chrisgruber.cropfall.server;

import static org.junit.jupiter.api.Assertions.*;

import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

class ProtocolCodecTest {

    @Test
    void roundtripConnect() throws Exception {
        FarmMessage.Connect original = new FarmMessage.Connect("player-alice-42");
        String wire = ProtocolCodec.encode(original);
        assertEquals("CON player-alice-42", wire);

        FarmMessage decoded = ProtocolCodec.decode(wire);
        assertInstanceOf(FarmMessage.Connect.class, decoded);
        assertEquals(original, decoded);
    }

    @Test
    void roundtripFarmSnapshot() throws Exception {
        FarmMessage.FarmSnapshot original = new FarmMessage.FarmSnapshot(10, 12, 500, 150, 2);
        String wire = ProtocolCodec.encode(original);
        assertEquals("FAR 10 12 500 150 2", wire);

        FarmMessage decoded = ProtocolCodec.decode(wire);
        assertEquals(original, decoded);
    }

    @Test
    void roundtripPlotUpdateWithCrop() throws Exception {
        FarmMessage.PlotUpdate original = new FarmMessage.PlotUpdate(3, 4, PlotState.GROWING,
                CropType.CARROT, true, 1000L, 2000L);
        String wire = ProtocolCodec.encode(original);
        assertEquals("PLU 3 4 GROWING CARROT 1 1000 2000", wire);

        FarmMessage decoded = ProtocolCodec.decode(wire);
        assertEquals(original, decoded);
    }

    @Test
    void roundtripPlotUpdateWithoutCrop() throws Exception {
        FarmMessage.PlotUpdate original = new FarmMessage.PlotUpdate(1, 2, PlotState.PLOWED,
                null, false, 0L, 0L);
        String wire = ProtocolCodec.encode(original);
        assertEquals("PLU 1 2 PLOWED NONE 0 0 0", wire);

        FarmMessage decoded = ProtocolCodec.decode(wire);
        assertEquals(original, decoded);
    }

    @Test
    void roundtripPlayerAction() throws Exception {
        FarmMessage.PlayerAction original = new FarmMessage.PlayerAction(5, 5, ActionType.PLANT, CropType.WHEAT);
        String wire = ProtocolCodec.encode(original);
        assertEquals("ACT 5 5 PLANT WHEAT", wire);

        FarmMessage decoded = ProtocolCodec.decode(wire);
        assertEquals(original, decoded);
    }

    @Test
    void roundtripBalanceUpdate() throws Exception {
        FarmMessage.BalanceUpdate original = new FarmMessage.BalanceUpdate(1250, 450, 4);
        String wire = ProtocolCodec.encode(original);
        assertEquals("BAL 1250 450 4", wire);

        FarmMessage decoded = ProtocolCodec.decode(wire);
        assertEquals(original, decoded);
    }

    @Test
    void roundtripErrorMessage() throws Exception {
        FarmMessage.ErrorMessage original = new FarmMessage.ErrorMessage("INVALID_MOVE", "Tile is already occupied");
        String wire = ProtocolCodec.encode(original);
        assertEquals("ERR INVALID_MOVE Tile is already occupied", wire);

        FarmMessage decoded = ProtocolCodec.decode(wire);
        assertEquals(original, decoded);
    }

    @Test
    void rejectsMalformedFrames() {
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode(""));
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode("   "));
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode(null));
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode("UNKNOWN 123"));
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode("CON"));
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode("FAR 10 10 not_a_number 0 1"));
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode("PLU 1 2"));
        assertThrows(ProtocolException.class, () -> ProtocolCodec.decode("BAL 100"));
    }
}
