package com.bedwarsbot.world;

import com.bedwarsbot.observation.BlockObservation;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DynamicBlockOverlayTest {
    @Test
    public void storesSparseChangesAndChunkLifecycle() {
        DynamicBlockOverlay overlay = new DynamicBlockOverlay();

        assertTrue(overlay.apply(BlockObservation.chunk(
            BlockObservation.Type.CHUNK_LOADED, 1L, 2L, 0, 3, 4, "test"
        )));
        assertTrue(overlay.apply(BlockObservation.blockChanged(
            1L, 2L, 0, 49, 70, 65, "minecraft:wool@14", "test"
        )));
        assertFalse(overlay.apply(BlockObservation.blockChanged(
            2L, 3L, 0, 49, 70, 65, "minecraft:wool@14", "test"
        )));

        assertEquals(1, overlay.loadedChunkCount());
        assertEquals(1, overlay.changedBlockCount());
        assertEquals("minecraft:wool@14", overlay.get(0, 49, 70, 65).block);

        overlay.apply(BlockObservation.worldReset(0, "test"));
        assertEquals(0, overlay.loadedChunkCount());
        assertEquals(0, overlay.changedBlockCount());
        assertNull(overlay.get(0, 49, 70, 65));
    }
}
