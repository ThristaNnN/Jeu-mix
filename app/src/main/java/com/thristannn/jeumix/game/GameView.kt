package com.thristannn.jeumix.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.thristannn.jeumix.R
import kotlin.math.max
import kotlin.random.Random
import kotlin.random.nextInt

class GameView(context: Context) : View(context) {
    private val engine = GameEngine()
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val backgroundPaint = Paint()
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val stars = run {
        val random = Random(42)
        List(STAR_COUNT) {
            Star(
                x = random.nextFloat(),
                y = random.nextFloat(),
                radius = random.nextFloat(0.5f, 1.7f),
                speed = random.nextFloat(0.03f, 0.12f),
                alpha = random.nextInt(45, 150)
            )
        }
    }

    private var viewWidth = 0f
    private var viewHeight = 0f
    private var backgroundShader: LinearGradient? = null
    private var lastFrameNanos = 0L
    private var lastBounceCount = 0
    private var lastStatus = GameStatus.READY
    private var gameOverAt = 0L

    init {
        isClickable = true
        isFocusable = true
        engine.loadBestScore(preferences.getInt(KEY_BEST_SCORE, 0))
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        viewWidth = width.toFloat()
        viewHeight = height.toFloat()
        engine.reset(viewWidth, viewHeight)
        engine.loadBestScore(preferences.getInt(KEY_BEST_SCORE, 0))
        lastBounceCount = 0
        lastStatus = engine.status
        lastFrameNanos = 0L
        backgroundShader = LinearGradient(
            0f,
            0f,
            0f,
            viewHeight,
            intArrayOf(Color.rgb(5, 8, 24), Color.rgb(15, 20, 52), Color.rgb(5, 8, 24)),
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        advanceFrame()
        handleEngineEvents()
        drawBackground(canvas)
        drawStars(canvas)
        drawPlatforms(canvas)
        drawObstacles(canvas)
        drawPlayer(canvas)
        drawHud(canvas)
        drawOverlay(canvas)
        if (engine.status == GameStatus.PLAYING) {
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                when (engine.status) {
                    GameStatus.READY -> startGame()
                    GameStatus.PAUSED -> engine.resume()
                    GameStatus.GAME_OVER -> {
                        if (SystemClock.uptimeMillis() - gameOverAt > RESTART_DELAY_MILLIS) {
                            startGame()
                        }
                    }
                    GameStatus.PLAYING -> Unit
                }
                if (engine.status == GameStatus.PLAYING) {
                    engine.setDrag(event.x, true)
                }
                lastFrameNanos = 0L
                postInvalidateOnAnimation()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (engine.status == GameStatus.PLAYING) {
                    engine.setDrag(event.x, true)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (engine.status == GameStatus.PLAYING) {
                    engine.setDrag(event.x, false)
                }
                performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                engine.setDrag(event.x, false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun pauseGame() {
        engine.pause()
        lastFrameNanos = 0L
        invalidate()
    }

    fun onHostResume() {
        lastFrameNanos = 0L
        invalidate()
    }

    override fun onDetachedFromWindow() {
        engine.pause()
        super.onDetachedFromWindow()
    }

    private fun startGame() {
        engine.startNewGame()
        lastBounceCount = 0
        lastFrameNanos = 0L
        postInvalidateOnAnimation()
    }

    private fun advanceFrame() {
        val now = System.nanoTime()
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now
        }
        val deltaSeconds = (now - lastFrameNanos) / 1_000_000_000f
        lastFrameNanos = now
        if (engine.status == GameStatus.PLAYING) {
            engine.update(deltaSeconds.coerceAtMost(0.05f))
        }
    }

    private fun handleEngineEvents() {
        if (engine.bounceCount > lastBounceCount && engine.status == GameStatus.PLAYING) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        lastBounceCount = engine.bounceCount

        if (engine.status == lastStatus) return
        when (engine.status) {
            GameStatus.GAME_OVER -> {
                gameOverAt = SystemClock.uptimeMillis()
                preferences.edit().putInt(KEY_BEST_SCORE, engine.bestScore).apply()
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }

            GameStatus.PLAYING -> lastFrameNanos = 0L
            else -> Unit
        }
        lastStatus = engine.status
    }

    private fun drawBackground(canvas: Canvas) {
        backgroundPaint.shader = backgroundShader
        canvas.drawRect(0f, 0f, viewWidth, viewHeight, backgroundPaint)
    }

    private fun drawStars(canvas: Canvas) {
        shapePaint.color = Color.WHITE
        for (star in stars) {
            val y = (star.y * viewHeight + engine.distance * star.speed) % viewHeight
            shapePaint.alpha = star.alpha
            canvas.drawCircle(star.x * viewWidth, y, star.radius * density, shapePaint)
        }
        shapePaint.alpha = 255
    }

    private fun drawPlatforms(canvas: Canvas) {
        for (platform in engine.platforms) {
            shapePaint.color = if (platform.drift > 0f) NEON_PURPLE else NEON_CYAN
            shapePaint.alpha = 45
            canvas.drawRoundRect(
                platform.x - dp(5f),
                platform.y - dp(5f),
                platform.x + platform.width + dp(5f),
                platform.y + platform.height + dp(5f),
                dp(10f),
                dp(10f),
                shapePaint
            )
            shapePaint.alpha = 255
            canvas.drawRoundRect(
                platform.x,
                platform.y,
                platform.x + platform.width,
                platform.y + platform.height,
                platform.height * 0.5f,
                platform.height * 0.5f,
                shapePaint
            )
        }
    }

    private fun drawObstacles(canvas: Canvas) {
        for (obstacle in engine.obstacles) {
            shapePaint.color = NEON_PINK
            shapePaint.alpha = 55
            canvas.drawCircle(obstacle.x, obstacle.y, obstacle.radius * 1.55f, shapePaint)
            shapePaint.alpha = 255
            canvas.drawCircle(obstacle.x, obstacle.y, obstacle.radius, shapePaint)
            shapePaint.color = BACKGROUND
            canvas.drawCircle(obstacle.x, obstacle.y, obstacle.radius * 0.46f, shapePaint)
            shapePaint.color = Color.WHITE
            canvas.drawCircle(obstacle.x, obstacle.y, obstacle.radius * 0.16f, shapePaint)
        }
    }

    private fun drawPlayer(canvas: Canvas) {
        val player = engine.player
        shapePaint.color = NEON_PINK
        shapePaint.alpha = 50
        canvas.drawCircle(player.x, player.y, player.radius * 1.65f, shapePaint)
        shapePaint.alpha = 255
        shapePaint.color = NEON_CYAN
        canvas.drawCircle(player.x, player.y, player.radius, shapePaint)
        shapePaint.color = Color.WHITE
        shapePaint.alpha = 220
        canvas.drawCircle(
            player.x - player.radius * 0.25f,
            player.y - player.radius * 0.25f,
            player.radius * 0.38f,
            shapePaint
        )
        shapePaint.alpha = 255
    }

    private fun drawHud(canvas: Canvas) {
        if (engine.status == GameStatus.READY) return

        textPaint.textSize = dp(25f)
        textPaint.color = Color.WHITE
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            resources.getString(R.string.score_format, engine.score),
            dp(20f),
            dp(46f),
            textPaint
        )
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(
            resources.getString(R.string.best_score_format, max(engine.bestScore, engine.score)),
            viewWidth - dp(20f),
            dp(46f),
            textPaint
        )

        val barLeft = dp(20f)
        val barTop = dp(62f)
        val barWidth = dp(120f)
        val barHeight = dp(5f)
        shapePaint.color = Color.DKGRAY
        canvas.drawRoundRect(
            barLeft,
            barTop,
            barLeft + barWidth,
            barTop + barHeight,
            barHeight,
            barHeight,
            shapePaint
        )
        shapePaint.color = if (engine.difficulty > 0.5f) NEON_PINK else NEON_CYAN
        canvas.drawRoundRect(
            barLeft,
            barTop,
            barLeft + barWidth * engine.difficulty,
            barTop + barHeight,
            barHeight,
            barHeight,
            shapePaint
        )
    }

    private fun drawOverlay(canvas: Canvas) {
        if (engine.status == GameStatus.PLAYING) return

        shapePaint.color = Color.argb(205, 4, 7, 18)
        canvas.drawRect(0f, 0f, viewWidth, viewHeight, shapePaint)
        val centerY = viewHeight * 0.5f

        when (engine.status) {
            GameStatus.READY -> {
                drawCenteredText(canvas, resources.getString(R.string.ready_title), centerY - dp(120f), dp(42f), NEON_CYAN)
                drawCenteredText(canvas, resources.getString(R.string.ready_instruction_one), centerY - dp(35f), dp(19f), Color.WHITE)
                drawCenteredText(canvas, resources.getString(R.string.ready_instruction_two), centerY + dp(5f), dp(19f), Color.WHITE)
                drawCenteredText(canvas, resources.getString(R.string.play_prompt), centerY + dp(110f), dp(23f), NEON_PINK)
            }

            GameStatus.PAUSED -> {
                drawCenteredText(canvas, resources.getString(R.string.pause_title), centerY - dp(40f), dp(42f), NEON_CYAN)
                drawCenteredText(canvas, resources.getString(R.string.resume_prompt), centerY + dp(50f), dp(23f), NEON_PINK)
            }

            GameStatus.GAME_OVER -> {
                drawCenteredText(canvas, resources.getString(R.string.game_over_title), centerY - dp(120f), dp(38f), NEON_PINK)
                drawCenteredText(canvas, resources.getString(R.string.score_format, engine.score), centerY - dp(35f), dp(28f), Color.WHITE)
                drawCenteredText(canvas, resources.getString(R.string.best_score_format, engine.bestScore), centerY + dp(15f), dp(23f), Color.WHITE)
                drawCenteredText(canvas, resources.getString(R.string.restart_prompt), centerY + dp(110f), dp(23f), NEON_CYAN)
            }

            GameStatus.PLAYING -> Unit
        }
    }

    private fun drawCenteredText(canvas: Canvas, text: String, y: Float, size: Float, color: Int) {
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = size
        textPaint.color = color
        canvas.drawText(text, viewWidth * 0.5f, y, textPaint)
    }

    private fun dp(value: Float): Float = value * density

    private val density: Float
        get() = resources.displayMetrics.density

    private data class Star(
        val x: Float,
        val y: Float,
        val radius: Float,
        val speed: Float,
        val alpha: Int
    )

    private companion object {
        const val PREFERENCES_NAME = "jeu_mix_preferences"
        const val KEY_BEST_SCORE = "best_score"
        const val STAR_COUNT = 54
        const val RESTART_DELAY_MILLIS = 450L
        val NEON_CYAN = Color.rgb(34, 211, 238)
        val NEON_PINK = Color.rgb(253, 113, 206)
        val NEON_PURPLE = Color.rgb(168, 85, 247)
        val BACKGROUND = Color.rgb(5, 8, 24)
    }
}
