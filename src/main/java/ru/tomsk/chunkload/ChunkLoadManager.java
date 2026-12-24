package ru.tomsk.chunkload;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/**
 * Управляет прогрузкой чанков и удержанием их в памяти.
 *
 * В Paper 1.8.9 нет API принудительной загрузки (setForceLoaded / plugin tickets),
 * поэтому уже прогруженные чанки удерживаются отменой ChunkUnloadEvent.
 */
public final class ChunkLoadManager {

    /** UUID мира -> множество ключей удерживаемых чанков */
    private final Map<UUID, Set<Long>> forced = new HashMap<UUID, Set<Long>>();
    private final List<LoadTask> tasks = new ArrayList<LoadTask>();
    private final ChunkLoadPlugin plugin;

    public ChunkLoadManager(ChunkLoadPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Запускает прогрузку круга чанков с центром в точке игрока.
     *
     * @param radius радиус в чанках
     */
    public synchronized void startCircle(Player player, int radius) {
        Location loc = player.getLocation();
        World world = loc.getWorld();

        // Позиция игрока в координатах чанков (1 чанк = 16 блоков)
        double centerX = loc.getX() / 16.0D;
        double centerZ = loc.getZ() / 16.0D;
        int centerChunkX = loc.getChunk().getX();
        int centerChunkZ = loc.getChunk().getZ();

        List<ChunkCoord> coords = new ArrayList<ChunkCoord>();
        int bound = radius + 1;
        double radiusSq = (double) radius * (double) radius;

        for (int dx = -bound; dx <= bound; dx++) {
            for (int dz = -bound; dz <= bound; dz++) {
                int cx = centerChunkX + dx;
                int cz = centerChunkZ + dz;
                // Расстояние от точки игрока до центра чанка в единицах чанков
                double ddx = (cx + 0.5D) - centerX;
                double ddz = (cz + 0.5D) - centerZ;
                double distSq = ddx * ddx + ddz * ddz;
                if (distSq <= radiusSq) {
                    coords.add(new ChunkCoord(cx, cz, distSq));
                }
            }
        }

        // Ближайшие чанки грузятся первыми
        Collections.sort(coords);

        // Новая команда отменяет только незавершённую очередь этого игрока,
        // ранее прогруженные чанки остаются удержанными
        cancelTasksOf(player.getUniqueId());

        Set<Long> worldChunks = getForcedSet(world.getUID());
        for (ChunkCoord coord : coords) {
            worldChunks.add(pack(coord.x, coord.z));
        }

        String prefix = ChunkLoadPlugin.color(
                plugin.getConfig().getString("prefix", "&8[&aChunkLoad&8] &r"));
        player.sendMessage(ChunkLoadPlugin.color(prefix
                + "&aПрогрузка круга радиусом &f" + radius
                + " &aчанков (&f" + coords.size() + " &aчанков) началась..."));

        LoadTask task = new LoadTask(player.getUniqueId(), world.getUID(), coords);
        task.tick(); // первая порция без задержки в 1 тик
        if (!task.isDone()) {
            BukkitTask bukkitTask = Bukkit.getScheduler().runTaskTimer(plugin, task, 1L, 1L);
            task.setBukkitTask(bukkitTask);
            tasks.add(task);
        }
    }

    /** Нужно ли удерживать чанк от выгрузки. Вызывается из ChunkUnloadEvent. */
    public synchronized boolean isForced(Chunk chunk) {
        Set<Long> set = forced.get(chunk.getWorld().getUID());
        return set != null && set.contains(pack(chunk.getX(), chunk.getZ()));
    }

    /** Снимает удержание со всех чанков и останавливает активные прогрузки. */
    public synchronized int clearAll() {
        for (LoadTask task : new ArrayList<LoadTask>(tasks)) {
            task.cancel();
        }
        tasks.clear();

        int count = 0;
        for (Set<Long> set : forced.values()) {
            count += set.size();
        }
        forced.clear();
        return count;
    }

    /** Корректное завершение при выключении сервера / плагина. */
    public synchronized void shutdown() {
        clearAll();
    }

    public synchronized int getActiveTaskCount() {
        return tasks.size();
    }

    public synchronized int getRemainingChunks() {
        int remaining = 0;
        for (LoadTask task : tasks) {
            remaining += task.remaining();
        }
        return remaining;
    }

    public synchronized int getForcedChunkCount() {
        int count = 0;
        for (Set<Long> set : forced.values()) {
            count += set.size();
        }
        return count;
    }

    private Set<Long> getForcedSet(UUID worldId) {
        Set<Long> set = forced.get(worldId);
        if (set == null) {
            set = new HashSet<Long>();
            forced.put(worldId, set);
        }
        return set;
    }

    private void cancelTasksOf(UUID playerId) {
        for (LoadTask task : new ArrayList<LoadTask>(tasks)) {
            if (task.playerId.equals(playerId)) {
                task.cancel();
                tasks.remove(task);
            }
        }
    }

    /** Упаковка координат чанка в long без коллизий для отрицательных координат. */
    private static long pack(int x, int z) {
        return (((long) x) << 32) | (z & 0xFFFFFFFFL);
    }

    /** Прогружает не более chunks-per-tick чанков за один тик. */
    private final class LoadTask implements Runnable {

        private final UUID playerId;
        private final UUID worldId;
        private final Queue<ChunkCoord> queue;
        private final int total;
        private final long startTime;
        private int loaded;
        private boolean done;
        private BukkitTask bukkitTask;

        LoadTask(UUID playerId, UUID worldId, List<ChunkCoord> coords) {
            this.playerId = playerId;
            this.worldId = worldId;
            this.queue = new ArrayDeque<ChunkCoord>(coords);
            this.total = coords.size();
            this.startTime = System.currentTimeMillis();
        }

        void setBukkitTask(BukkitTask bukkitTask) {
            this.bukkitTask = bukkitTask;
        }

        boolean isDone() {
            return done;
        }

        int remaining() {
            return queue.size();
        }

        @Override
        public void run() {
            tick();
        }

        void tick() {
            synchronized (ChunkLoadManager.this) {
                if (done) {
                    return;
                }

                World world = Bukkit.getWorld(worldId);
                if (world == null) {
                    finish(false, 0);
                    return;
                }

                int perTick = Math.max(1, plugin.getConfig().getInt("chunks-per-tick", 10));
                for (int i = 0; i < perTick && !queue.isEmpty(); i++) {
                    ChunkCoord coord = queue.poll();
                    if (!world.isChunkLoaded(coord.x, coord.z)) {
                        world.loadChunk(coord.x, coord.z, true);
                    }
                    loaded++;
                }

                if (queue.isEmpty()) {
                    long seconds = Math.max(1L, (System.currentTimeMillis() - startTime) / 1000L);
                    finish(true, seconds);
                }
            }
        }

        void cancel() {
            synchronized (ChunkLoadManager.this) {
                done = true;
                queue.clear();
                stopSchedulerTask();
                tasks.remove(this);
            }
        }

        private void finish(boolean loadedAll, long seconds) {
            done = true;
            stopSchedulerTask();
            tasks.remove(this);

            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                String prefix = ChunkLoadPlugin.color(
                        plugin.getConfig().getString("prefix", "&8[&aChunkLoad&8] &r"));
                if (loadedAll) {
                    player.sendMessage(ChunkLoadPlugin.color(prefix
                            + "&aПрогрузка завершена: &f" + total
                            + " &aчанков за &f" + seconds + " &aсек."));
                } else {
                    player.sendMessage(ChunkLoadPlugin.color(prefix
                            + "&cМир выгружен, прогрузка прервана (&f" + loaded
                            + " &cиз " + total + " &cчанков)."));
                }
            }
        }

        private void stopSchedulerTask() {
            if (bukkitTask != null) {
                bukkitTask.cancel();
                bukkitTask = null;
            }
        }
    }
}
