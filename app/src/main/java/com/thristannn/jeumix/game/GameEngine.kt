package com.thristannn.jeumix.game

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal fun Random.nextFloat(from: Float, until: Float): Float {
    require(from <= until) { "Random range must be ordered" }
    if (from == until) return from
    return from + nextFloat() * (until - from)
}

enum class GameStatus {
    READY,
    PLAYING,
    PAUSED,
    GAME_OVER
}

data class Player(
    var x: Float,
    var y: Float,
    var velocityX: Float,
    var velocityY: Float,
    var radius: Float
)

data class Platform(
    var baseX: Float,
    var x: Float,
    var y: Float,
    var width: Float,
    val height: Float,
    var drift: Float,
    var phase: Float
)

data class Obstacle(
    var baseX: Float,
    var x: Float,
    var y: Float,
    val radius: Float,
    var drift: Float,
    var phase: Float
)

class GameEngine(private val random: Random = Random.Default) {
    var status: GameStatus = GameStatus.READY
        private set

    var score: Int = 0
        private set

    var bestScore: Int = 0
        private set

    var bounceCount: Int = 0
        private set

    var distance: Float = 0f
        private set

    val player = Player(0f, 0f, 0f, 0f, 0f)

    private val platformList = mutableListOf<Platform>()
    private val obstacleList = mutableListOf<Obstacle>()

    val platforms: List<Platform>
        get() = platformList

    val obstacles: List<Obstacle>
        get() = obstacleList

    val difficulty: Float
        get() = (score / 1_500f).coerceIn(0f, 1f)

    private var worldWidth = 0f
    private var worldHeight = 0f
    private var elapsedSeconds = 0f
    private var targetX = 0f
    private var dragging = false

    fun reset(width: Float, height: Float) {
        require(width > 0f && height > 0f) { "Game dimensions must be positive" }
        worldWidth = width
        worldHeight = height
        status = GameStatus.READY
        score = 0
        distance = 0f
        bounceCount = 0
        elapsedSeconds = 0f
        dragging = false

        player.radius = min(width, height) * 0.035f
        player.x = width * 0.5f
        player.y = height * 0.88f - player.radius
        player.velocityX = 0f
        player.velocityY = 0f
        targetX = player.x

        platformList.clear()
        obstacleList.clear()

        val platformHeight = height * 0.012f
        for (index in 0 until INITIAL_PLATFORM_COUNT) {
            val platformWidth = width * (0.30f - index * 0.008f)
            val maxX = (width - platformWidth).coerceAtLeast(0f)
            val baseX = if (index == 0) {
                (width - platformWidth) * 0.5f
            } else {
                random.nextFloat() * maxX
            }
            val y = height * 0.88f - index * height * 0.15f
            platformList += Platform(
                baseX = baseX,
                x = baseX,
                y = y,
                width = platformWidth,
                height = platformHeight,
                drift = 0f,
                phase = random.nextFloat() * TWO_PI
            )
        }
    }

    fun startNewGame() {
        check(worldWidth > 0f && worldHeight > 0f) { "GameEngine must be reset before starting" }
        reset(worldWidth, worldHeight)
        status = GameStatus.PLAYING
        player.velocityY = -jumpVelocity()
    }

    fun pause() {
        if (status == GameStatus.PLAYING) {
            status = GameStatus.PAUSED
            dragging = false
        }
    }

    fun resume() {
        if (status == GameStatus.PAUSED) {
            status = GameStatus.PLAYING
            targetX = player.x
            dragging = false
        }
    }

    fun setDrag(x: Float, active: Boolean) {
        if (status != GameStatus.PLAYING) return
        val maxX = (worldWidth - player.radius).coerceAtLeast(player.radius)
        targetX = x.coerceIn(player.radius, maxX)
        dragging = active
    }

    fun loadBestScore(value: Int) {
        bestScore = value.coerceAtLeast(0)
    }

    fun update(deltaSeconds: Float) {
        if (status != GameStatus.PLAYING || deltaSeconds <= 0f) return
        var remaining = deltaSeconds.coerceAtMost(MAX_FRAME_SECONDS)
        while (remaining > 0f && status == GameStatus.PLAYING) {
            val step = min(remaining, MAX_PHYSICS_STEP)
            updateStep(step)
            remaining -= step
        }
    }

    private fun updateStep(delta: Float) {
        elapsedSeconds += delta
        updatePlatforms()
        updateObstacles()
        updatePlayer(delta)
        if (status != GameStatus.PLAYING) return
        scrollWorld()
        recycleWorld()
        checkObstacleCollisions()
        if (status != GameStatus.PLAYING) return
        checkFall()
    }

    private fun updatePlatforms() {
        val speed = 1.1f + difficulty * 1.4f
        for (platform in platformList) {
            val maxX = (worldWidth - platform.width).coerceAtLeast(0f)
            platform.x = (platform.baseX + sin(elapsedSeconds * speed + platform.phase) * platform.drift)
                .coerceIn(0f, maxX)
        }
    }

    private fun updateObstacles() {
        val speed = 1.4f + difficulty * 1.8f
        for (obstacle in obstacleList) {
            val maxX = (worldWidth - obstacle.radius).coerceAtLeast(obstacle.radius)
            obstacle.x = (obstacle.baseX + sin(elapsedSeconds * speed + obstacle.phase) * obstacle.drift)
                .coerceIn(obstacle.radius, maxX)
        }
    }

    private fun updatePlayer(delta: Float) {
        val previousBottom = player.y + player.radius
        val maxSpeed = worldWidth * 1.4f
        if (dragging) {
            player.velocityX = ((targetX - player.x) * 10f).coerceIn(-maxSpeed, maxSpeed)
        } else {
            player.velocityX *= max(0f, 1f - 5f * delta)
        }

        val maxX = (worldWidth - player.radius).coerceAtLeast(player.radius)
        player.x = (player.x + player.velocityX * delta).coerceIn(player.radius, maxX)
        player.velocityY += gravity() * delta
        player.y += player.velocityY * delta

        if (player.velocityY <= 0f) return

        val currentBottom = player.y + player.radius
        for (platform in platformList) {
            val overlapsHorizontally = player.x + player.radius * 0.65f >= platform.x &&
                player.x - player.radius * 0.65f <= platform.x + platform.width
            val crossedPlatform = previousBottom <= platform.y && currentBottom >= platform.y
            if (overlapsHorizontally && crossedPlatform) {
                player.y = platform.y - player.radius
                player.velocityY = -jumpVelocity()
                bounceCount += 1
                break
            }
        }
    }

    private fun scrollWorld() {
        val threshold = worldHeight * 0.30f
        if (player.y >= threshold) return

        val scroll = threshold - player.y
        player.y = threshold
        distance += scroll
        score = (distance / worldHeight * 100f).toInt()

        for (platform in platformList) {
            platform.y += scroll
        }
        for (obstacle in obstacleList) {
            obstacle.y += scroll
        }
    }

    private fun recycleWorld() {
        val removalLine = worldHeight * 1.25f
        for (platform in platformList) {
            if (platform.y - platform.height > removalLine) {
                recyclePlatform(platform)
            }
        }
        obstacleList.removeAll { it.y - it.radius > removalLine }
    }

    private fun recyclePlatform(platform: Platform) {
        val highest = platformList.minBy { it.y }
        val gap = worldHeight * (random.nextFloat(0.12f, 0.16f) + difficulty * 0.025f)
        platform.y = highest.y - gap
        platform.width = (worldWidth * (0.30f - difficulty * 0.12f) * random.nextFloat(0.85f, 1.10f))
            .coerceIn(worldWidth * 0.14f, worldWidth * 0.32f)

        val maxDelta = worldWidth * (0.55f - difficulty * 0.18f)
        val referenceCenter = highest.x + highest.width * 0.5f
        val desiredCenter = referenceCenter + random.nextFloat(-maxDelta, maxDelta)
        val maxX = (worldWidth - platform.width).coerceAtLeast(0f)
        platform.baseX = (desiredCenter - platform.width * 0.5f).coerceIn(0f, maxX)
        platform.x = platform.baseX
        platform.drift = if (difficulty > 0.12f) {
            worldWidth * random.nextFloat(0.03f, 0.16f) * difficulty
        } else {
            0f
        }
        platform.phase = random.nextFloat() * TWO_PI

        val obstacleChance = 0.18f + difficulty * 0.30f
        if (score >= 80 && obstacleList.size < MAX_OBSTACLES && random.nextFloat() < obstacleChance) {
            val radius = worldWidth * random.nextFloat(0.025f, 0.04f)
            val minX = radius
            val obstacleMaxX = (worldWidth - radius).coerceAtLeast(minX)
            val baseX = random.nextFloat(minX, obstacleMaxX)
            obstacleList += Obstacle(
                baseX = baseX,
                x = baseX,
                y = platform.y + gap * 0.45f,
                radius = radius,
                drift = if (difficulty > 0.25f) worldWidth * 0.10f * difficulty else 0f,
                phase = random.nextFloat() * TWO_PI
            )
        }
    }

    private fun checkObstacleCollisions() {
        for (obstacle in obstacleList) {
            val deltaX = player.x - obstacle.x
            val deltaY = player.y - obstacle.y
            val collisionDistance = player.radius * 0.72f + obstacle.radius * 0.80f
            if (deltaX * deltaX + deltaY * deltaY < collisionDistance * collisionDistance) {
                endGame()
                return
            }
        }
    }

    private fun checkFall() {
        if (player.y - player.radius > worldHeight * 1.08f) {
            endGame()
        }
    }

    private fun endGame() {
        status = GameStatus.GAME_OVER
        dragging = false
        player.velocityX = 0f
        player.velocityY = 0f
        bestScore = max(bestScore, score)
    }

    private fun gravity(): Float = worldHeight * (1.85f + difficulty * 0.45f)

    private fun jumpVelocity(): Float = worldHeight * (1.02f + difficulty * 0.12f)

    private companion object {
        const val INITIAL_PLATFORM_COUNT = 7
        const val MAX_OBSTACLES = 6
        const val MAX_FRAME_SECONDS = 0.1f
        const val MAX_PHYSICS_STEP = 1f / 120f
        const val TWO_PI = 6.2831855f
    }
}
