package ru.tomsk.chunkload;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkUnloadEvent;

/**
 * В 1.8.9 у чанков нет флага force-load, поэтому удержание прогруженных
 * чанков реализуется отменой события выгрузки.
 */
public final class ChunkUnloadListener implements Listener {

    private final ChunkLoadManager manager;

    public ChunkUnloadListener(ChunkLoadManager manager) {
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onChunkUnload(ChunkUnloadEvent event) {
        if (event.isCancelled()) {
            return;
        }
        if (manager.isForced(event.getChunk())) {
            event.setCancelled(true);
        }
    }
}
