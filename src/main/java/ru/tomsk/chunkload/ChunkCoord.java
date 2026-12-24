package ru.tomsk.chunkload;

/**
 * Координаты чанка вместе с квадратом расстояния до центра прогрузки.
 */
final class ChunkCoord implements Comparable<ChunkCoord> {

    final int x;
    final int z;
    final double distanceSq;

    ChunkCoord(int x, int z, double distanceSq) {
        this.x = x;
        this.z = z;
        this.distanceSq = distanceSq;
    }

    @Override
    public int compareTo(ChunkCoord other) {
        int cmp = Double.compare(this.distanceSq, other.distanceSq);
        if (cmp != 0) {
            return cmp;
        }
        cmp = Integer.compare(this.x, other.x);
        return cmp != 0 ? cmp : Integer.compare(this.z, other.z);
    }
}
