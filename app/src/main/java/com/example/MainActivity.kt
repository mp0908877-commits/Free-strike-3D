package com.example

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.audio.SoundEngine
import com.example.game.data.StatsStore
import com.example.game.engine.GameEngine
import com.example.game.model.GamePhase
import com.example.game.render.GameGLView
import com.example.game.ui.screens.GameHudScreen
import com.example.game.ui.screens.LobbyScreen
import com.example.game.ui.screens.MatchResultScreen
import com.example.ui.theme.FireDropTheme

class MainActivity : ComponentActivity() {
  private lateinit var soundEngine: SoundEngine
  private lateinit var gameEngine: GameEngine
  private var vibrator: Vibrator? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    hideSystemBars()

    vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
      vm?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    val statsStore = StatsStore(applicationContext)
    val saved = statsStore.load()
    soundEngine = SoundEngine(initiallyMuted = saved.isMuted)
    gameEngine = GameEngine(
      statsStore = statsStore,
      soundEngine = soundEngine,
      onHapticLight = { triggerHaptic(14L, 70) },
      onHapticHeavy = { triggerHaptic(45L, 180) },
    )

    setContent {
      FireDropTheme {
        val hud by gameEngine.hudState.collectAsStateWithLifecycle()

        BackHandler(enabled = hud.phase != GamePhase.LOBBY) {
          when (hud.phase) {
            GamePhase.PLAYING, GamePhase.PARACHUTE, GamePhase.PAUSED -> gameEngine.togglePause()
            GamePhase.VICTORY, GamePhase.ELIMINATED -> gameEngine.returnToLobby()
            GamePhase.LOBBY -> Unit
          }
        }

        Box(modifier = Modifier.fillMaxSize()) {
          // Mount the 3D OpenGL ES 2.0 SurfaceView only when entering the island match
          // so cold launch renders the lobby immediately with no SurfaceSyncGroup stall.
          if (hud.phase != GamePhase.LOBBY) {
            GameGLView(
              engine = gameEngine,
              modifier = Modifier.fillMaxSize(),
            )
          }

          when (hud.phase) {
            GamePhase.LOBBY -> LobbyScreen(
              careerStats = hud.careerStats,
              isMuted = hud.isMuted,
              onSelectSkin = gameEngine::selectSkin,
              onToggleMute = gameEngine::toggleMute,
              onStartMatch = gameEngine::startMatch,
            )

            GamePhase.PARACHUTE, GamePhase.PLAYING, GamePhase.PAUSED -> GameHudScreen(
              hud = hud,
              obstacles = gameEngine.map.obstacles,
              islandRadius = gameEngine.map.islandRadius,
              onMove = { mx, my ->
                gameEngine.moveInputX = mx
                gameEngine.moveInputY = my
              },
              onLookDelta = gameEngine::applyLookDelta,
              onFiringChanged = gameEngine::setFiring,
              onToggleAds = gameEngine::toggleAds,
              onJump = gameEngine::triggerJump,
              onToggleCrouch = gameEngine::toggleCrouch,
              onReload = gameEngine::triggerReload,
              onDeployGloo = gameEngine::deployGlooWall,
              onUseMedkit = gameEngine::useMedkit,
              onSelectWeapon = gameEngine::switchWeapon,
              onTogglePause = gameEngine::togglePause,
              onToggleMute = gameEngine::toggleMute,
              onReturnLobby = gameEngine::returnToLobby,
            )

            GamePhase.VICTORY, GamePhase.ELIMINATED -> {
              hud.matchResult?.let { res ->
                MatchResultScreen(
                  result = res,
                  onPlayAgain = gameEngine::startMatch,
                  onReturnLobby = gameEngine::returnToLobby,
                )
              }
            }
          }
        }
      }
    }
  }

  override fun onPause() {
    super.onPause()
    if (::gameEngine.isInitialized &&
      (gameEngine.phase == GamePhase.PLAYING || gameEngine.phase == GamePhase.PARACHUTE)
    ) {
      gameEngine.togglePause()
    }
  }

  override fun onDestroy() {
    if (::soundEngine.isInitialized) soundEngine.release()
    super.onDestroy()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) hideSystemBars()
  }

  private fun hideSystemBars() {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  }

  private fun triggerHaptic(durationMs: Long, amplitude: Int) {
    try {
      val v = vibrator ?: return
      if (!v.hasVibrator()) return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
      } else {
        @Suppress("DEPRECATION")
        v.vibrate(durationMs)
      }
    } catch (_: Throwable) {
      // Ignore if vibrator permission is unavailable on virtual device.
    }
  }
}
