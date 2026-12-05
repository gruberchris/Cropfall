package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class InventoryTest {
    @Test
    void addAndCount() {
        Inventory inv = new Inventory();
        assertEquals(0, inv.count(CropType.WHEAT));
        inv.add(CropType.WHEAT, 3);
        inv.add(CropType.WHEAT, 2);
        assertEquals(5, inv.count(CropType.WHEAT));
        assertEquals(0, inv.count(CropType.CARROT)); // absent crop stays zero
    }

    @Test
    void removeFailsCleanlyWhenInsufficient() {
        Inventory inv = new Inventory();
        inv.add(CropType.PUMPKIN, 2);
        assertFalse(inv.remove(CropType.PUMPKIN, 3));
        assertEquals(2, inv.count(CropType.PUMPKIN)); // untouched on failure
        assertTrue(inv.remove(CropType.PUMPKIN, 2));
        assertEquals(0, inv.count(CropType.PUMPKIN));
    }

    @Test
    void clearAndTotal() {
        Inventory inv = new Inventory();
        inv.add(CropType.WHEAT, 4);
        inv.add(CropType.CARROT, 6);
        assertEquals(10, inv.totalUnits());
        assertFalse(inv.isEmpty());
        inv.clear();
        assertTrue(inv.isEmpty());
        assertEquals(0, inv.totalUnits());
    }

    @Test
    void snapshotHasDeterministicOrdinalOrder() {
        Inventory inv = new Inventory();
        inv.add(CropType.PUMPKIN, 1); // insert out of order on purpose
        inv.add(CropType.WHEAT, 2);
        var keys = inv.snapshot().keySet().toArray();
        assertArrayEquals(new CropType[]{CropType.WHEAT, CropType.CARROT, CropType.PUMPKIN}, keys);
        assertEquals(2L, inv.snapshot().get(CropType.WHEAT));
        assertEquals(0L, inv.snapshot().get(CropType.CARROT));
    }

    @Test
    void negativeUnitsRejected() {
        Inventory inv = new Inventory();
        assertThrows(IllegalArgumentException.class, () -> inv.add(CropType.WHEAT, -1));
        assertThrows(IllegalArgumentException.class, () -> inv.remove(CropType.WHEAT, -1));
    }
}
