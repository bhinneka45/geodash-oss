package com.geodash.oss

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView

/**
 * View game dengan game loop timestep tetap (120 Hz) yang berjalan di thread sendiri.
 * Tahap 1: kubus, lompat (tahan layar untuk lompat terus), lantai dan latar bergulir.
 */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val player = Player()
    private var thread: Thread? = null

    @Volatile private var running = false
    @Volatile private var jumpHeld = false
    @Volatile private var hasSurface = false

    // Ukuran layar -> piksel
    private var blockSize = 0f
    private var groundY = 0f
    private var playerScreenX = 0f

    private val bgPaint = Paint()
    private val farPaint = Paint().apply { color = Color.argb(60, 255, 255, 255) }
    private val groundPaint = Paint().apply { color = Color.rgb(16, 22, 56) }
    private val linePaint = Paint().apply {
        color = Color.rgb(120, 220, 255)
        strokeWidth = 4f
    }
    private val tickPaint = Paint().apply {
        color = Color.argb(70, 120, 220, 255)
        strokeWidth = 2f
    }
    private val cubeFill = Paint().apply { color = Color.rgb(255, 214, 10) }
    private val cubeStroke = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val cubeDetail = Paint().apply { color = Color.BLACK }

    init {
        holder.addCallback(this)
        isFocusable = true
    }

    // ---- Siklus hidup ----

    fun resumeGame() {
        if (hasSurface) startLoop()
    }

    fun pauseGame() {
        stopLoop()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        hasSurface = true
        startLoop()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        blockSize = height / 9f
        groundY = height * 0.78f
        playerScreenX = width * 0.25f
        bgPaint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            Color.rgb(24, 40, 140), Color.rgb(90, 40, 160),
            Shader.TileMode.CLAMP
        )
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        hasSurface = false
        stopLoop()
    }

    private fun startLoop() {
        if (running) return
        running = true
        thread = Thread(this, "GameLoop").also { it.start() }
    }

    private fun stopLoop() {
        running = false
        thread?.join()
        thread = null
    }

    // ---- Input ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> jumpHeld = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> jumpHeld = false
        }
        return true
    }

    // ---- Game loop ----

    override fun run() {
        var last = System.nanoTime()
        var accumulator = 0f

        while (running) {
            val now = System.nanoTime()
            // Batasi lonjakan waktu (mis. setelah pause) agar fisika tidak meledak
            accumulator += ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
            last = now

            while (accumulator >= STEP) {
                player.update(STEP, jumpHeld)
                accumulator -= STEP
            }

            val canvas = holder.lockCanvas() ?: continue
            try {
                render(canvas)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }

    // ---- Render ----

    private fun render(c: Canvas) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val camX = player.x * blockSize // posisi kamera dalam piksel

        // Latar
        c.drawRect(0f, 0f, w, h, bgPaint)

        // Kolom latar berparalaks (0,3x kecepatan kamera)
        val colW = blockSize * 3f
        val farOffset = (camX * 0.3f) % (colW * 2f)
        var fx = -farOffset
        while (fx < w) {
            c.drawRect(fx, groundY - blockSize * 4f, fx + colW, groundY, farPaint)
            fx += colW * 2f
        }

        // Lantai
        c.drawRect(0f, groundY, w, h, groundPaint)
        c.drawLine(0f, groundY, w, groundY, linePaint)
        var tx = -(camX % blockSize)
        while (tx < w) {
            c.drawLine(tx, groundY, tx, h, tickPaint)
            tx += blockSize
        }

        drawPlayer(c)
    }

    private fun drawPlayer(c: Canvas) {
        val size = blockSize
        val cx = playerScreenX + size / 2f
        val cy = groundY - player.y * blockSize - size / 2f

        c.save()
        c.rotate(player.rotation, cx, cy)
        val half = size / 2f
        c.drawRect(cx - half, cy - half, cx + half, cy + half, cubeFill)
        c.drawRect(cx - half, cy - half, cx + half, cy + half, cubeStroke)

        // "Wajah" sederhana: dua mata dan mulut
        val eye = size * 0.16f
        c.drawRect(cx - size * 0.28f, cy - size * 0.22f, cx - size * 0.28f + eye, cy - size * 0.22f + eye, cubeDetail)
        c.drawRect(cx + size * 0.12f, cy - size * 0.22f, cx + size * 0.12f + eye, cy - size * 0.22f + eye, cubeDetail)
        c.drawRect(cx - size * 0.28f, cy + size * 0.14f, cx + size * 0.28f, cy + size * 0.14f + eye * 0.8f, cubeDetail)
        c.restore()
    }

    companion object {
        private const val STEP = 1f / 120f
    }
}
