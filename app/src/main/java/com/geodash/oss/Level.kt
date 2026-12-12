package com.geodash.oss

import android.content.Context

enum class ObstacleType { BLOCK, SPIKE }

/** Posisi dalam satuan blok: x ke kanan, y ke atas dari lantai (0 = menapak lantai). */
class Obstacle(val type: ObstacleType, val x: Int, val y: Int)

class Level(val name: String, val obstacles: List<Obstacle>, val length: Float) {

    val blocks: List<Obstacle> = obstacles.filter { it.type == ObstacleType.BLOCK }
    val spikes: List<Obstacle> = obstacles.filter { it.type == ObstacleType.SPIKE }

    companion object {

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
         * '#' = blok, '^' = duri, karakter lain (mis. '.') = kosong.
         * Garis finis dipasang 6 blok setelah kolom terakhir peta.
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
                    when (ch) {
                        '#' -> list.add(Obstacle(ObstacleType.BLOCK, x, y))
                        '^' -> list.add(Obstacle(ObstacleType.SPIKE, x, y))
                    }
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
