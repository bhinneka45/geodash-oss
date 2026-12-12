package com.geodash.oss

enum class ObstacleType { BLOCK, SPIKE }

/** Posisi dalam satuan blok: x ke kanan, y ke atas dari lantai (0 = menapak lantai). */
class Obstacle(val type: ObstacleType, val x: Int, val y: Int)

class Level(val obstacles: List<Obstacle>, val length: Float) {

    val blocks: List<Obstacle> = obstacles.filter { it.type == ObstacleType.BLOCK }
    val spikes: List<Obstacle> = obstacles.filter { it.type == ObstacleType.SPIKE }

    companion object {

        /** Level contoh tahap 2 (di tahap 3 diganti pemuat level dari file). */
        fun demo(): Level {
            val list = mutableListOf<Obstacle>()

            fun spike(x: Int, y: Int = 0) = list.add(Obstacle(ObstacleType.SPIKE, x, y))
            fun block(x: Int, y: Int = 0) = list.add(Obstacle(ObstacleType.BLOCK, x, y))
            fun column(x: Int, height: Int) {
                for (y in 0 until height) block(x, y)
            }

            // Duri tunggal, ganda, dan tiga
            spike(12)
            spike(19); spike(20)
            spike(27); spike(28); spike(29)

            // Platform datar 1 blok + duri di tanah setelahnya
            for (x in 36..39) column(x, 1)
            spike(43)

            // Tangga tiga anak tangga
            for (x in 48..50) column(x, 1)
            for (x in 51..53) column(x, 2)
            for (x in 54..56) column(x, 3)
            spike(64); spike(65)

            // Platform dengan duri di atasnya
            for (x in 70..73) column(x, 1)
            spike(72, 1)

            spike(80); spike(81)

            return Level(list, 90f)
        }
    }
}
