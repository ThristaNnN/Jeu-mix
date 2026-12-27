package com.thristannn.jeumix.game

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {
    private fun createEngine(): GameEngine = GameEngine(Random(7)).apply {
        reset(WORLD_WIDTH, WORLD_HEIGHT)
    }

    @Test
    fun `new game starts with an automatic upward bounce`() {
        val engine = createEngine()

        assertEquals(GameStatus.READY, engine.status)
        engine.startNewGame()

        assertEquals(GameStatus.PLAYING, engine.status)
        assertTrue(engine.player.velocityY < 0f)
        assertEquals(7, engine.platforms.size)
        assertEquals(0, engine.score)
    }

    @Test
    fun `pause freezes the simulation and resume continues it`() {
        val engine = createEngine()
        engine.startNewGame()
        engine.pause()
        val frozenY = engine.player.y

        engine.update(0.05f)

        assertEquals(GameStatus.PAUSED, engine.status)
        assertEquals(frozenY, engine.player.y, 0f)
        engine.resume()
        assertEquals(GameStatus.PLAYING, engine.status)
    }

    @Test
    fun `dragging steers the player toward the finger`() {
        val engine = createEngine()
        engine.startNewGame()
        val initialX = engine.player.x

        engine.setDrag(WORLD_WIDTH * 0.85f, true)
        engine.update(0.1f)

        assertTrue(engine.player.x > initialX)
    }

    @Test
    fun `crossing a platform while falling triggers a bounce`() {
        val engine = createEngine()
        engine.startNewGame()
        val platform = engine.platforms.first()
        engine.player.x = platform.x + platform.width * 0.5f
        engine.player.y = platform.y - engine.player.radius - 4f
        engine.player.velocityY = 500f

        engine.update(1f / 120f)

        assertEquals(1, engine.bounceCount)
        assertTrue(engine.player.velocityY < 0f)
    }

    @Test
    fun `ascending scrolls the world and increases the score`() {
        val engine = createEngine()
        engine.startNewGame()
        engine.player.y = WORLD_HEIGHT * 0.05f
        engine.player.velocityY = -500f

        engine.update(1f / 120f)

        assertTrue(engine.distance > 0f)
        assertTrue(engine.score > 0)
    }

    @Test
    fun `falling ends the game and restart resets the run`() {
        val engine = createEngine()
        engine.startNewGame()
        engine.player.y = WORLD_HEIGHT * 1.2f

        engine.update(1f / 120f)

        assertEquals(GameStatus.GAME_OVER, engine.status)
        engine.startNewGame()
        assertEquals(GameStatus.PLAYING, engine.status)
        assertEquals(0, engine.score)
        assertEquals(0, engine.bounceCount)
    }

    @Test
    fun `best score is preserved across runs`() {
        val engine = createEngine()
        engine.loadBestScore(120)
        engine.startNewGame()
        engine.player.y = WORLD_HEIGHT * 0.05f
        engine.update(1f / 120f)
        val currentScore = engine.score
        engine.player.y = WORLD_HEIGHT * 1.2f

        engine.update(1f / 120f)

        assertEquals(GameStatus.GAME_OVER, engine.status)
        assertEquals(maxOf(120, currentScore), engine.bestScore)
        engine.startNewGame()
        assertEquals(maxOf(120, currentScore), engine.bestScore)
    }

    @Test
    fun `extended simulation keeps the world valid and spawns obstacles`() {
        val engine = createEngine()
        engine.startNewGame()
        var highestScore = 0
        var sawObstacles = false

        repeat(1_000) {
            if (engine.status != GameStatus.PLAYING) {
                engine.startNewGame()
            }
            engine.player.x = WORLD_WIDTH * 0.5f
            engine.player.y = WORLD_HEIGHT * 0.05f
            engine.player.velocityY = -500f
            engine.update(1f / 120f)

            highestScore = maxOf(highestScore, engine.score)
            sawObstacles = sawObstacles || engine.obstacles.isNotEmpty()
            assertTrue(engine.platforms.isNotEmpty())
            assertTrue(engine.platforms.all {
                it.width > 0f && it.x >= 0f && it.x + it.width <= WORLD_WIDTH + 0.01f
            })
            assertTrue(engine.obstacles.all {
                it.x - it.radius >= -0.01f && it.x + it.radius <= WORLD_WIDTH + 0.01f
            })
        }

        assertTrue(highestScore >= 80)
        assertTrue(sawObstacles)
    }

    private companion object {
        const val WORLD_WIDTH = 1080f
        const val WORLD_HEIGHT = 1920f
    }
}
