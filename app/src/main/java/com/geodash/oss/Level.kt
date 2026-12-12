package com.geodash.oss

import android.content.Context

enum class ObstacleType(val isPortal: Boolean = false) {
    BLOCK,
    SPIKE,
    SPIKE_DOWN,
    PAD_UP,
    PAD_DOWN,
    PORTAL_SHIP(true),
    PORTAL_CUBE(true),
    PORTAL_GRAV_UP(true),
    PORTAL_GRAV_DOWN(true),
}

/** Posisi dalam satuan blok: x ke kanan, y ke atas dari lantai (0 = menapak lantai). */
class Obstacle(val type: ObstacleType, val x: Int, val y: Int)

class Level(val name: String, val obstacles: List<Obstacle>, val length: Float) {

    val blocks: List<Obstacle> = obstacles.filter { it.type == ObstacleType.BLOCK }
    val spikes: List<Obstacle> = obstacles.filter {
        it.type == ObstacleType.SPIKE || it.type == ObstacleType.SPIKE_DOWN
    }
    val pads: List<Obstacle> = obstacles.filter {
        it.type == ObstacleType.PAD_UP || it.type == ObstacleType.PAD_DOWN
    }

    /** Portal aktif ketika kubus melewati kolomnya (setinggi layar), urut dari kiri ke kanan. */
    val portals: List<Obstacle> = obstacles
        .filter { it.type.isPortal }
        .distinctBy { it.type to it.x }
        .sortedBy { it.x }

    companion object {

        private val CHARS: Map<Char, ObstacleType> = mapOf(
            '#' to ObstacleType.BLOCK,
            '^' to ObstacleType.SPIKE,
            'v' to ObstacleType.SPIKE_DOWN,
            'P' to ObstacleType.PAD_UP,
            'p' to ObstacleType.PAD_DOWN,
            'S' to ObstacleType.PORTAL_SHIP,
            'C' to ObstacleType.PORTAL_CUBE,
            'U' to ObstacleType.PORTAL_GRAV_UP,
            'D' to ObstacleType.PORTAL_GRAV_DOWN,
        )

        /**
         * Format file level (folder assets/levels, berekstensi .txt):
         *
         *     name: Nama Level
         *     ---
         *     ....^...
         *     ..###...
         *     ########
         *
         * Setelah baris "---" adalah peta: baris terakhir = lantai (y = 0), kolom pertama = x 0.
         * Karakter:
         *   #  blok
         *   ^  duri menghadap atas        v  duri menghadap bawah (menggantung)
         *   P  pad lompat (melontar ke atas)   p  pad lompat menghadap bawah
         *   S  portal pesawat   C  portal kubus
         *   U  portal gravitasi terbalik   D  portal gravitasi normal
         *   .  kosong (karakter lain juga dianggap kosong)
         * Tinggi peta ideal 7 baris (y 0 sampai 6). Garis finis dipasang 6 blok setelah kolom terakhir.
         */
        fun parse(text: String): Level {
            val lines = text.lines()
            val sep = lines.indexOfFirst { it.trim() == "---" }
            val header = if (sep >= 0) lines.subList(0, sep) else emptyList()
            val grid = (if (sep >= 0) lines.drop(sep + 1) else lines)
                .map { it.trimEnd() }
                .filter { it.isNotEmpty() }

            val name = header
                .firstOrNull { it.startsWith("name:") }
                ?.substringAfter(':')?.trim()
                ?.ifEmpty { null } ?: "Tanpa Nama"

            val list = mutableListOf<Obstacle>()
            val rows = grid.size
            for ((r, row) in grid.withIndex()) {
                val y = rows - 1 - r
                for ((x, ch) in row.withIndex()) {
                    CHARS[ch]?.let { list.add(Obstacle(it, x, y)) }
                }
            }

            val width = grid.maxOfOrNull { it.length } ?: 0
            return Level(name, list, (width + 6).toFloat())
        }

        fun load(context: Context, assetPath: String): Level {
            val text = context.assets.open(assetPath).bufferedReader().use { it.readText() }
            return parse(text)
        }
    }
}
