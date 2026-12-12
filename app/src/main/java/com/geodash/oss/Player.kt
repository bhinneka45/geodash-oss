package com.geodash.oss

import kotlin.math.round

/**
 * Pemain berbentuk kubus. Semua satuan dalam "blok" (1 blok = lebar kubus).
 * y = tinggi kaki kubus di atas lantai (0 = menapak lantai).
 */
class Player {

    var x = 0f
    var y = 0f
    var vy = 0f
    var rotation = 0f // derajat, searah jarum jam
    var onGround = true
        private set

    fun reset() {
        x = 0f
        y = 0f
        vy = 0f
        rotation = 0f
        onGround = true
    }

    fun update(dt: Float, jumpHeld: Boolean) {
        x += SPEED * dt

        if (onGround && jumpHeld) {
            vy = JUMP_VELOCITY
            onGround = false
        }

        if (!onGround) {
            vy -= GRAVITY * dt
            y += vy * dt
            rotation += ROTATION_SPEED * dt

            if (y <= 0f) {
                y = 0f
                vy = 0f
                onGround = true
                rotation = (round(rotation / 90f) * 90f) % 360f
            }
        }
    }

    companion object {
        const val SPEED = 10f            // blok per detik
        const val GRAVITY = 70f          // blok per detik^2
        const val JUMP_VELOCITY = 17.6f  // tinggi lompatan ~2,2 blok
        const val ROTATION_SPEED = 360f  // derajat per detik di udara
    }
}
