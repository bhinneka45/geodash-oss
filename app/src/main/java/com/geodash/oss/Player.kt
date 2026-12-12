package com.geodash.oss

import kotlin.math.max
import kotlin.math.round

enum class Mode { CUBE, SHIP }

/**
 * Pemain. Semua satuan dalam "blok" (1 blok = lebar kubus).
 *
 * Fisika dihitung di kerangka "lokal" di mana gravitasi selalu menarik ke arah y lokal = 0.
 * Saat gravitasi terbalik, kerangka lokal dicerminkan terhadap langit-langit (CEIL), sehingga
 * semua aturan tabrakan sama untuk gravitasi normal maupun terbalik.
 * [y] adalah tinggi kaki kubus di dunia (0 = lantai).
 *
 * Aturan:
 * - Kubus: tahan layar = lompat. Makin lama ditahan, makin tinggi dan jauh lompatannya.
 * - Pesawat: tahan layar = naik, lepas = turun.
 * - Mendarat/meluncur di atas blok, lantai, dan langit-langit aman.
 * - Menyentuh sisi blok (atau bawah blok untuk kubus) atau hitbox duri = mati.
 */
class Player {

    var x = 0f
    var mode = Mode.CUBE
        private set
    var gravityUp = false
        private set
    var rotation = 0f // derajat, searah jarum jam (hanya untuk kubus)
    var onGround = true
        private set
    var dead = false
        private set

    private var ly = 0f   // tinggi kaki di kerangka lokal
    private var lvy = 0f  // kecepatan vertikal di kerangka lokal
    private var nextPortal = 0
    private val usedPads = HashSet<Obstacle>()

    val y: Float get() = if (gravityUp) CEIL - 1f - ly else ly
    val worldVy: Float get() = if (gravityUp) -lvy else lvy

    fun reset() {
        x = 0f
        mode = Mode.CUBE
        gravityUp = false
        rotation = 0f
        onGround = true
        dead = false
        ly = 0f
        lvy = 0f
        nextPortal = 0
        usedPads.clear()
    }

    fun update(dt: Float, jumpHeld: Boolean, level: Level) {
        if (dead) return
        x += SPEED * dt

        // --- Portal ---
        while (nextPortal < level.portals.size && x >= level.portals[nextPortal].x) {
            applyPortal(level.portals[nextPortal].type)
            nextPortal++
        }

        // --- Pad lompat ---
        val wy = y
        for (p in level.pads) {
            if (p in usedPads) continue
            if (p.x > x + 1f || p.x + 1f < x) continue
            if (!(x + 0.9f > p.x + 0.1f && x + 0.1f < p.x + 0.9f)) continue
            val up = p.type == ObstacleType.PAD_UP
            val hit = if (up) {
                wy >= p.y - 0.2f && wy <= p.y + 0.35f
            } else {
                wy + 1f >= p.y + 0.65f && wy + 1f <= p.y + 1.2f
            }
            if (hit) {
                usedPads.add(p)
                lvy = if (up != gravityUp) PAD_VELOCITY else -PAD_VELOCITY
                onGround = false
            }
        }

        val prevLy = ly
        val wasOnGround = onGround

        // --- Gerak ---
        if (mode == Mode.CUBE) {
            if (onGround && jumpHeld) {
                lvy = JUMP_VELOCITY
                onGround = false
            }
            if (!onGround) {
                // Dilepas saat masih naik -> gravitasi lebih besar -> lompatan lebih pendek
                val g = if (lvy > 0f && !jumpHeld) RELEASE_GRAVITY else GRAVITY
                lvy = max(lvy - g * dt, -MAX_FALL_SPEED)
                ly += lvy * dt
                rotation += (if (gravityUp) -ROTATION_SPEED else ROTATION_SPEED) * dt
            }
        } else {
            val a = if (jumpHeld) SHIP_THRUST else -SHIP_FALL
            lvy = (lvy + a * dt).coerceIn(-SHIP_MAX_SPEED, SHIP_MAX_SPEED)
            ly += lvy * dt
        }

        // --- Tabrakan dengan blok (di kerangka lokal) ---
        var landingTop = -1f
        var ceilingBottom = Float.MAX_VALUE
        var supportTop = 0f
        for (b in level.blocks) {
            if (b.x > x + 1f || b.x + 1f < x) continue
            val overlapX = x + 1f - EPS > b.x && x + EPS < b.x + 1f
            if (!overlapX) continue

            val lb: Float
            val lt: Float
            if (gravityUp) {
                lb = CEIL - (b.y + 1f)
                lt = CEIL - b.y
            } else {
                lb = b.y.toFloat()
                lt = lb + 1f
            }

            if (ly < lt - EPS && ly + 1f > lb + EPS) {
                if (lvy <= 0f && prevLy >= lt - LAND_TOLERANCE) {
                    landingTop = max(landingTop, lt)
                } else if (mode == Mode.SHIP && lvy > 0f && prevLy + 1f <= lb + LAND_TOLERANCE) {
                    ceilingBottom = minOf(ceilingBottom, lb)
                } else {
                    dead = true
                }
            }
            if (lt <= ly + EPS) supportTop = max(supportTop, lt)
        }

        if (dead) return

        if (landingTop >= 0f) {
            ly = landingTop
            land()
        } else if (ly < 0f) {
            ly = 0f
            land()
        } else if (wasOnGround && onGround && ly > supportTop + EPS) {
            // Berjalan melewati tepi blok -> mulai jatuh
            onGround = false
            lvy = 0f
        }

        if (ceilingBottom < Float.MAX_VALUE) {
            ly = ceilingBottom - 1f
            if (lvy > 0f) lvy = 0f
        }
        if (ly > CEIL - 1f) {
            ly = CEIL - 1f
            if (lvy > 0f) lvy = 0f
        }

        // --- Duri (hitbox lebih kecil dari gambarnya agar adil), koordinat dunia ---
        val fy = y
        for (s in level.spikes) {
            if (s.x > x + 1f || s.x + 1f < x) continue
            val sy = s.y.toFloat()
            val lo = if (s.type == ObstacleType.SPIKE) sy else sy + 0.55f
            val hi = if (s.type == ObstacleType.SPIKE) sy + 0.45f else sy + 1f
            val hit = x + 0.9f > s.x + 0.3f && x + 0.1f < s.x + 0.7f &&
                fy + 0.9f > lo && fy + 0.1f < hi
            if (hit) {
                dead = true
                return
            }
        }
    }

    private fun land() {
        lvy = 0f
        if (mode == Mode.CUBE) {
            onGround = true
            rotation = (round(rotation / 90f) * 90f) % 360f
        }
    }

    private fun applyPortal(type: ObstacleType) {
        when (type) {
            ObstacleType.PORTAL_SHIP -> {
                mode = Mode.SHIP
                onGround = false
                rotation = 0f
            }
            ObstacleType.PORTAL_CUBE -> {
                mode = Mode.CUBE
                onGround = false
                rotation = 0f
            }
            ObstacleType.PORTAL_GRAV_UP -> setGravity(true)
            ObstacleType.PORTAL_GRAV_DOWN -> setGravity(false)
            else -> Unit
        }
    }

    private fun setGravity(up: Boolean) {
        if (gravityUp == up) return
        // Posisi dunia dipertahankan: cerminkan kerangka lokal
        ly = CEIL - 1f - ly
        lvy = -lvy
        gravityUp = up
        onGround = false
    }

    companion object {
        const val SPEED = 8f              // blok per detik
        const val GRAVITY = 56f           // blok per detik^2
        const val RELEASE_GRAVITY = 180f  // gravitasi saat layar dilepas di tengah lompatan
        const val JUMP_VELOCITY = 15f     // tahan penuh: tinggi ~2 blok, jarak ~4,3 blok
        const val PAD_VELOCITY = 20.5f    // pad lompat: tinggi ~3,75 blok
        const val MAX_FALL_SPEED = 26f
        const val ROTATION_SPEED = 360f   // derajat per detik di udara

        const val SHIP_THRUST = 50f
        const val SHIP_FALL = 42f
        const val SHIP_MAX_SPEED = 10f

        const val CEIL = 7f               // tinggi langit-langit (blok dari lantai)

        private const val EPS = 0.001f
        private const val LAND_TOLERANCE = 0.01f
    }
}
