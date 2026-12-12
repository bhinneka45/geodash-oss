package com.geodash.oss

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.cos
import kotlin.math.sin

/**
 * View game dengan game loop timestep tetap (120 Hz) yang berjalan di thread sendiri.
 * Tahap 2: rintangan (blok & duri), deteksi tabrakan, efek mati, dan mulai ulang otomatis.
 */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val player = Player()
    private val level = Level.demo()
    private var thread: Thread? = null

    @Volatile private var running = false
    @Volatile private var jumpHeld = false
    @Volatile private var hasSurface = false

    // Hanya diakses dari thread game
    private var deadTimer = 0f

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

    private val blockFill = Paint().apply { color = Color.rgb(20, 28, 74) }
    private val blockStroke = Paint().apply {
        color = Color.rgb(120, 220, 255)
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val blockInner = Paint().apply {
        color = Color.argb(60, 120, 220, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val spikeFill = Paint().apply {
        color = Color.rgb(20, 8, 30)
        isAntiAlias = true
    }
    private val spikeStroke = Paint().apply {
        color = Color.rgb(255, 90, 120)
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }
    private val flashPaint = Paint()
    private val particlePaint = Paint().apply { color = Color.rgb(255, 214, 10) }
    private val spikePath = Path()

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
                step()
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

    private fun step() {
        if (player.dead) {
            deadTimer += STEP
            if (deadTimer >= DEATH_DELAY) {
                player.reset()
                deadTimer = 0f
            }
            return
        }
        player.update(STEP, jumpHeld, level)
        // Tahap 3 akan menambah layar "level selesai"; sementara ulang dari awal
        if (player.x > level.length) player.reset()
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

        drawObstacles(c, w)

        if (player.dead) {
            drawDeath(c, w, h)
        } else {
            drawPlayer(c)
        }
    }

    private fun drawObstacles(c: Canvas, w: Float) {
        val bs = blockSize
        for (o in level.obstacles) {
            val sx = playerScreenX + (o.x - player.x) * bs
            if (sx > w || sx + bs < 0f) continue
            val top = groundY - (o.y + 1) * bs
            val bottom = top + bs

            if (o.type == ObstacleType.BLOCK) {
                c.drawRect(sx, top, sx + bs, bottom, blockFill)
                val pad = bs * 0.18f
                c.drawRect(sx + pad, top + pad, sx + bs - pad, bottom - pad, blockInner)
                c.drawRect(sx, top, sx + bs, bottom, blockStroke)
            } else {
                spikePath.reset()
                spikePath.moveTo(sx + 2f, bottom)
                spikePath.lineTo(sx + bs / 2f, top + 2f)
                spikePath.lineTo(sx + bs - 2f, bottom)
                spikePath.close()
                c.drawPath(spikePath, spikeFill)
                c.drawPath(spikePath, spikeStroke)
            }
        }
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

    /** Efek mati: kilatan layar + kepingan kubus yang menyebar. */
    private fun drawDeath(c: Canvas, w: Float, h: Float) {
        val t = (deadTimer / DEATH_DELAY).coerceIn(0f, 1f)

        flashPaint.color = Color.argb(((1f - t) * 90f).toInt(), 255, 255, 255)
        c.drawRect(0f, 0f, w, h, flashPaint)

        val cx = playerScreenX + blockSize / 2f
        val cy = groundY - player.y * blockSize - blockSize / 2f
        val dist = deadTimer * blockSize * 6f
        val piece = blockSize * 0.28f * (1f - t)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0 + 22.5)
            val px = cx + (cos(a) * dist).toFloat()
            val py = cy + (sin(a) * dist).toFloat() + deadTimer * deadTimer * blockSize * 6f
            c.drawRect(px - piece, py - piece, px + piece, py + piece, particlePaint)
        }
    }

    companion object {
        private const val STEP = 1f / 120f
        private const val DEATH_DELAY = 0.6f
    }
}
