package com.example.game.data

import android.content.Context
import com.example.game.model.CareerStats
import com.example.game.model.MatchResultStats
import com.example.game.model.OperatorSkin

class StatsStore(context: Context) {
  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): CareerStats {
    val skinId = prefs.getString(KEY_SKIN, OperatorSkin.BLAZE.id) ?: OperatorSkin.BLAZE.id
    return CareerStats(
      matchesPlayed = prefs.getInt(KEY_MATCHES, 0),
      wins = prefs.getInt(KEY_WINS, 0),
      totalElims = prefs.getInt(KEY_ELIMS, 0),
      bestRank = prefs.getInt(KEY_BEST_RANK, 0),
      selectedSkin = OperatorSkin.fromId(skinId),
      isMuted = prefs.getBoolean(KEY_MUTED, false),
    )
  }

  fun recordMatch(result: MatchResultStats): CareerStats {
    val current = load()
    val updatedBest = if (current.bestRank == 0) result.rank else minOf(current.bestRank, result.rank)
    val updated = current.copy(
      matchesPlayed = current.matchesPlayed + 1,
      wins = current.wins + if (result.isVictory) 1 else 0,
      totalElims = current.totalElims + result.kills,
      bestRank = updatedBest,
    )
    prefs.edit()
      .putInt(KEY_MATCHES, updated.matchesPlayed)
      .putInt(KEY_WINS, updated.wins)
      .putInt(KEY_ELIMS, updated.totalElims)
      .putInt(KEY_BEST_RANK, updated.bestRank)
      .apply()
    return updated
  }

  fun setSkin(skin: OperatorSkin): CareerStats {
    prefs.edit().putString(KEY_SKIN, skin.id).apply()
    return load()
  }

  fun setMuted(muted: Boolean): CareerStats {
    prefs.edit().putBoolean(KEY_MUTED, muted).apply()
    return load()
  }

  companion object {
    private const val PREFS_NAME = "fire_drop_career"
    private const val KEY_MATCHES = "matches"
    private const val KEY_WINS = "wins"
    private const val KEY_ELIMS = "elims"
    private const val KEY_BEST_RANK = "best_rank"
    private const val KEY_SKIN = "skin"
    private const val KEY_MUTED = "muted"
  }
}
