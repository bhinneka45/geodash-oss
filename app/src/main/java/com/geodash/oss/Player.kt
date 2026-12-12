package com.geodash.oss

import kotlin.math.max
import kotlin.math.round

/**
 * Pemain berbentuk kubus. Semua satuan dalam "blok" (1 blok = lebar kubus).
 * y = tinggi kaki kubus di atas lantai (0 = menapak lantai).
 *
 * Aturan tabrakan:
 * - Menapak di atas blok / lantai = aman (kubus mendarat).
 * - Menyentuh sisi atau bawah blok = mati.
 * - Menyentuh hitbox duri = mati.
 */
class Player {

    var x = 0f
    var y = 0f
    var vy = 0f
    var rotation = 0f // derajat, searah jarum jam
    var onGround = true
        private set
    var dead = false
        private set

    fun reset() {
        x = 0f
        y = 0f
        vy = 0f
        rotation = 0f
        onGround = true
        dead = false
    }

    fun update(dt: Float, jumpHeld: Boolean, level: Level) {
        if (dead) return

        val prevY = y
        val wasOnGround = onGround
        x += SPEED * dt

        if (onGround && jumpHeld) {
            vy = JUMP_VELOCITY
            onGround = false
        }

        if (!onGround) {
            vy -= GRAVITY * dt
            y += vy * dt
            rotation += ROTATION_SPEED * dt
        }

        // --- Tabrakan dengan blok ---
        var landingTop = -1f
        var supportTop = 0f
        for (b in level.blocks) {
            if (b.x > x + 1f || b.x + 1f < x) continue
            val overlapX = x + 1f - EPS > b.x && x + EPS < b.x + 1f
            if (!overlapX) continue

            val top = b.y + 1f
            if (y < top - EPS && y + 1f > b.y + EPS) {
                if (vy <= 0f && prevY >= top - LAND_TOLERANCE) {
                    landingTop = max(landingTop, top)
                } else {
                    dead = true
                }
            }
            if (top <= y + EPS) supportTop = max(supportTop, top)
        }

        // --- Tabrakan dengan duri (hitbox lebih kecil dari gambarnya agar adil) ---
        for (s in level.spikes) {
            if (s.x > x + 1f || s.x + 1f < x) continue
            val hit = x + 0.9f > s.x + 0.3f && x + 0.1f < s.x + 0.7f &&
                y + 0.9f > s.y && y + 0.1f < s.y + 0.45f
            if (hit) dead = true
        }

        if (dead) return

        when {
            landingTop >= 0f -> {
                y = landingTop
                land()
            }
            !onGround && y <= 0f -> {
                y = 0f
                land()
            }
            // Berjalan melewati tepi blok -> mulai jatuh
            wasOnGround && onGround && y > supportTop + EPS -> {
                onGround = false
                vy = 0f
            }
        }
    }

    private fun land() {
        vy = 0f
        onGround = true
        rotation = (round(rotation / 90f) * 90f) % 360f
    }

    companion object {
        const val SPEED = 10f            // blok per detik
        const val GRAVITY = 70f          // blok per detik^2
        const val JUMP_VELOCITY = 17.6f  // tinggi lompatan ~2,2 blok
        const val ROTATION_SPEED = 360f  // derajat per detik di udara

        private const val EPS = 0.001f
        private const val LAND_TOLERANCE = 0.01f
    }
}
