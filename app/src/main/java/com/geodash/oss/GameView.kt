package com.geodash.oss

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private enum class State { PLAYING, DEAD, COMPLETE }

/**
 * View game dengan game loop timestep tetap (120 Hz) yang berjalan di thread sendiri.
 * Tahap 3: level dari file, progress bar, layar mati / selesai, dan musik latar.
 */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val player = Player()
    private val level = Level.load(context, "levels/level1.txt")
    private val music = MusicPlayer(context)
    private var thread: Thread? = null

    @Volatile private var running = false
    @Volatile private var jumpHeld = false
    @Volatile private var hasSurface = false
    @Volatile private var tapPending = false

    // Hanya diakses dari thread game
    private var state = State.PLAYING
    private var stateTimer = 0f
    private var attempts = 1
    private var bestPercent = 0
    private var lastPercent = 0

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
    private val finishPaint = Paint().apply { color = Color.argb(200, 255, 255, 255) }
    private val finishStripe = Paint().apply { color = Color.argb(200, 20, 28, 74) }

    private val barBg = Paint().apply {
        color = Color.argb(110, 0, 0, 0)
        isAntiAlias = true
    }
    private val barFill = Paint().apply {
        color = Color.rgb(120, 255, 170)
        isAntiAlias = true
    }
    private val dimPaint = Paint().apply { color = Color.argb(150, 0, 0, 0) }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }

    private val shipFill = Paint().apply {
        color = Color.rgb(255, 80, 200)
        isAntiAlias = true
    }
    private val padFill = Paint().apply { color = Color.rgb(255, 230, 60) }
    private val portalPaint = Paint()
    private val shipPath = Path()
    private val spikePath = Path()
    private val rect = RectF()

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
        music.release()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        hasSurface = true
        startLoop()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        blockSize = height / 9f
        groundY = height * 0.84f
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
        music.release()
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
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                jumpHeld = true
                tapPending = true
            }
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

    private fun percent(): Int =
        (player.x / level.length * 100f).toInt().coerceIn(0, 100)

    private fun restart() {
        player.reset()
        state = State.PLAYING
        stateTimer = 0f
        attempts++
        music.restart()
    }

    private fun step() {
        val tapped = tapPending
        tapPending = false

        when (state) {
            State.PLAYING -> {
                music.play()
                player.update(STEP, jumpHeld, level)
                if (player.dead) {
                    lastPercent = percent()
                    bestPercent = max(bestPercent, lastPercent)
                    state = State.DEAD
                    stateTimer = 0f
                    music.pause()
                } else if (player.x >= level.length) {
                    bestPercent = 100
                    state = State.COMPLETE
                    stateTimer = 0f
                    music.pause()
                }
            }

            State.DEAD -> {
                stateTimer += STEP
                if (stateTimer >= DEATH_DELAY || (tapped && stateTimer >= RETRY_MIN)) restart()
            }

            State.COMPLETE -> {
                stateTimer += STEP
                // Kubus tetap meluncur melewati garis finis
                player.update(STEP, false, level)
                if (tapped && stateTimer >= COMPLETE_MIN) restart()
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

        // Langit-langit
        val ceilY = groundY - Player.CEIL * blockSize
        c.drawRect(0f, 0f, w, ceilY, groundPaint)
        c.drawLine(0f, ceilY, w, ceilY, linePaint)

        drawFinishLine(c, w)
        drawPortals(c, w)
        drawObstacles(c, w)

        if (state == State.DEAD) drawDeath(c, w, h) else drawPlayer(c)

        drawHud(c, w)

        when (state) {
            State.DEAD -> drawDeadScreen(c, w, h)
            State.COMPLETE -> drawCompleteScreen(c, w, h)
            State.PLAYING -> Unit
        }
    }

    private fun drawFinishLine(c: Canvas, w: Float) {
        val bs = blockSize
        val sx = playerScreenX + (level.length - player.x) * bs
        if (sx > w || sx + bs < 0f) return
        val stripe = bs * 0.5f
        c.drawRect(sx, 0f, sx + stripe, groundY, finishPaint)
        var y = 0f
        var i = 0
        while (y < groundY) {
            if (i % 2 == 0) c.drawRect(sx, y, sx + stripe, y + stripe, finishStripe)
            y += stripe
            i++
        }
    }

    private fun drawObstacles(c: Canvas, w: Float) {
        val bs = blockSize
        for (o in level.obstacles) {
            val sx = playerScreenX + (o.x - player.x) * bs
            if (sx > w || sx + bs < 0f) continue
            val top = groundY - (o.y + 1) * bs
            val bottom = top + bs

            when (o.type) {
                ObstacleType.BLOCK -> {
                    c.drawRect(sx, top, sx + bs, bottom, blockFill)
                    val pad = bs * 0.18f
                    c.drawRect(sx + pad, top + pad, sx + bs - pad, bottom - pad, blockInner)
                    c.drawRect(sx, top, sx + bs, bottom, blockStroke)
                }
                ObstacleType.SPIKE -> {
                    spikePath.reset()
                    spikePath.moveTo(sx + 2f, bottom)
                    spikePath.lineTo(sx + bs / 2f, top + 2f)
                    spikePath.lineTo(sx + bs - 2f, bottom)
                    spikePath.close()
                    c.drawPath(spikePath, spikeFill)
                    c.drawPath(spikePath, spikeStroke)
                }
                ObstacleType.SPIKE_DOWN -> {
                    spikePath.reset()
                    spikePath.moveTo(sx + 2f, top)
                    spikePath.lineTo(sx + bs - 2f, top)
                    spikePath.lineTo(sx + bs / 2f, bottom - 2f)
                    spikePath.close()
                    c.drawPath(spikePath, spikeFill)
                    c.drawPath(spikePath, spikeStroke)
                }
                ObstacleType.PAD_UP ->
                    c.drawRect(sx + bs * 0.1f, bottom - bs * 0.2f, sx + bs * 0.9f, bottom, padFill)
                ObstacleType.PAD_DOWN ->
                    c.drawRect(sx + bs * 0.1f, top, sx + bs * 0.9f, top + bs * 0.2f, padFill)
                else -> Unit // portal digambar terpisah
            }
        }
    }

    private fun drawPlayer(c: Canvas) {
        if (player.mode == Mode.SHIP) drawShip(c) else drawCube(c)
    }

    private fun drawCube(c: Canvas) {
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

    /** Pesawat: badan miring mengikuti kecepatan vertikal, kubus kecil di kokpit. */
    private fun drawShip(c: Canvas) {
        val bs = blockSize
        val cx = playerScreenX + bs / 2f
        val cy = groundY - (player.y + 0.5f) * bs
        val tilt = Math.toDegrees(-atan2(player.worldVy, Player.SPEED).toDouble()).toFloat()

        c.save()
        c.rotate(tilt, cx, cy)
        if (player.gravityUp) c.scale(1f, -1f, cx, cy)

        shipPath.reset()
        shipPath.moveTo(cx - 0.5f * bs, cy + 0.32f * bs)
        shipPath.lineTo(cx + 0.45f * bs, cy + 0.32f * bs)
        shipPath.lineTo(cx + 0.62f * bs, cy + 0.02f * bs)
        shipPath.lineTo(cx - 0.5f * bs, cy + 0.02f * bs)
        shipPath.close()
        c.drawPath(shipPath, shipFill)
        c.drawPath(shipPath, cubeStroke)

        rect.set(cx - 0.25f * bs, cy - 0.45f * bs, cx + 0.25f * bs, cy + 0.05f * bs)
        c.drawRect(rect, cubeFill)
        c.drawRect(rect, cubeStroke)
        c.restore()
    }

    /** Portal berupa pita setinggi layar; warna menunjukkan jenisnya. */
    private fun drawPortals(c: Canvas, w: Float) {
        val bs = blockSize
        val top = groundY - Player.CEIL * bs
        for (p in level.portals) {
            val sx = playerScreenX + (p.x - player.x) * bs
            if (sx > w || sx + bs < 0f) continue
            portalPaint.color = when (p.type) {
                ObstacleType.PORTAL_SHIP -> Color.rgb(255, 80, 200)
                ObstacleType.PORTAL_CUBE -> Color.rgb(255, 214, 10)
                ObstacleType.PORTAL_GRAV_UP -> Color.rgb(80, 220, 255)
                else -> Color.rgb(255, 150, 60)
            }
            portalPaint.alpha = 70
            c.drawRect(sx + bs * 0.15f, top, sx + bs * 0.85f, groundY, portalPaint)
            portalPaint.alpha = 220
            c.drawRect(sx + bs * 0.42f, top, sx + bs * 0.58f, groundY, portalPaint)
        }
    }

    /** Efek mati: kilatan layar + kepingan kubus yang menyebar. */
    private fun drawDeath(c: Canvas, w: Float, h: Float) {
        val t = (stateTimer / DEATH_ANIM).coerceIn(0f, 1f)

        flashPaint.color = Color.argb(((1f - t) * 90f).toInt(), 255, 255, 255)
        c.drawRect(0f, 0f, w, h, flashPaint)

        val cx = playerScreenX + blockSize / 2f
        val cy = groundY - player.y * blockSize - blockSize / 2f
        val dist = stateTimer * blockSize * 6f
        val piece = blockSize * 0.28f * (1f - t)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0 + 22.5)
            val px = cx + (cos(a) * dist).toFloat()
            val py = cy + (sin(a) * dist).toFloat() + stateTimer * stateTimer * blockSize * 6f
            c.drawRect(px - piece, py - piece, px + piece, py + piece, particlePaint)
        }
    }

    /** Progress bar di atas + hitungan percobaan. */
    private fun drawHud(c: Canvas, w: Float) {
        val bs = blockSize
        val barW = w * 0.42f
        val barH = bs * 0.22f
        val left = (w - barW) / 2f
        val top = bs * 0.18f

        rect.set(left, top, left + barW, top + barH)
        c.drawRoundRect(rect, barH / 2f, barH / 2f, barBg)

        val progress = (player.x / level.length).coerceIn(0f, 1f)
        if (progress > 0f) {
            rect.set(left, top, left + max(barH, barW * progress), top + barH)
            c.drawRoundRect(rect, barH / 2f, barH / 2f, barFill)
        }

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = bs * 0.4f
        c.drawText("${percent()}%", left + barW + bs * 0.3f, top + barH + bs * 0.04f, textPaint)
        c.drawText("Percobaan $attempts", bs * 0.4f, top + barH + bs * 0.04f, textPaint)
    }

    private fun drawDeadScreen(c: Canvas, w: Float, h: Float) {
        if (stateTimer < DEATH_ANIM * 0.5f) return
        val bs = blockSize
        textPaint.textAlign = Paint.Align.CENTER

        textPaint.textSize = bs * 0.9f
        c.drawText("Gagal di $lastPercent%", w / 2f, h * 0.42f, textPaint)

        textPaint.textSize = bs * 0.4f
        c.drawText("Terbaik: $bestPercent%", w / 2f, h * 0.42f + bs * 0.7f, textPaint)
        if (stateTimer >= RETRY_MIN) {
            c.drawText("Sentuh untuk ulang", w / 2f, h * 0.42f + bs * 1.3f, textPaint)
        }
    }

    private fun drawCompleteScreen(c: Canvas, w: Float, h: Float) {
        val bs = blockSize
        c.drawRect(0f, 0f, w, h, dimPaint)
        textPaint.textAlign = Paint.Align.CENTER

        textPaint.textSize = bs * 0.45f
        c.drawText(level.name, w / 2f, h * 0.28f, textPaint)

        textPaint.textSize = bs * 1.1f
        c.drawText("Level Selesai!", w / 2f, h * 0.28f + bs * 1.3f, textPaint)

        textPaint.textSize = bs * 0.45f
        c.drawText("Percobaan: $attempts", w / 2f, h * 0.28f + bs * 2.1f, textPaint)
        if (stateTimer >= COMPLETE_MIN) {
            c.drawText("Sentuh untuk main lagi", w / 2f, h * 0.28f + bs * 2.8f, textPaint)
        }
    }

    companion object {
        private const val STEP = 1f / 120f
        private const val DEATH_ANIM = 0.6f    // lama animasi kepingan
        private const val DEATH_DELAY = 1.0f   // ulang otomatis setelah ini
        private const val RETRY_MIN = 0.25f    // sentuhan baru dihitung setelah ini
        private const val COMPLETE_MIN = 0.8f
    }
}
