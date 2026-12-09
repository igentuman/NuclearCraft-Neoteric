package igentuman.nc.recipes;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ProcessingOrderTest {
    @Test
    void limitsBatchesAndRetainsReservationUntilAllWorkFinishes() {
        ProcessingOrder order = new ProcessingOrder(UUID.randomUUID(), new BlockPos(1, 2, 3), "nuclearcraft:alloy_smelter/test", 5);
        assertEquals(3, order.batchLimit(3));
        order.started(3);
        assertEquals(0, order.batchLimit(3));
        assertFalse(order.isComplete());
        order.completed();
        assertEquals(2, order.batchLimit(3));
        order.started(2);
        assertFalse(order.isComplete());
        order.completed();
        assertTrue(order.isComplete());
    }

    @Test
    void reloadPreservesRecipeOwnerAndInFlightBatch() {
        UUID job = UUID.randomUUID();
        BlockPos crafter = new BlockPos(10, 64, -20);
        ProcessingOrder order = new ProcessingOrder(job, crafter, "nuclearcraft:manufactory/test", 7);
        order.started(4);
        ProcessingOrder loaded = ProcessingOrder.load(order.save());

        assertNotNull(loaded);
        assertEquals(job, loaded.jobId());
        assertEquals(crafter, loaded.crafter());
        assertEquals(order.recipeId(), loaded.recipeId());
        assertEquals(0, loaded.batchLimit(4));
        loaded.completed();
        assertEquals(3, loaded.batchLimit(4));
    }

    @Test
    void refusesAnOverlappingBatch() {
        ProcessingOrder order = new ProcessingOrder(UUID.randomUUID(), BlockPos.ZERO, "nuclearcraft:manufactory/test", 5);
        order.started(2);
        assertThrows(IllegalStateException.class, () -> order.started(1));
    }
}
