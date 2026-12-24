package com.example.game.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.MatchResultStats
import com.example.ui.theme.FlameAmber
import com.example.ui.theme.FlameOrange
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StormCyan
import com.example.ui.theme.TacticalRed

@Composable
fun MatchResultScreen(
  result: MatchResultStats,
  onPlayAgain: () -> Unit,
  onReturnLobby: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = if (result.isVictory) HeadshotGold else TacticalRed
  val minutes = result.survivalSeconds / 60
  val secs = result.survivalSeconds % 60
  val timeText = "${minutes}:${secs.toString().padStart(2, '0')}"

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(Color(0xCC0B0F18), Color(0xE60B0F18))
        )
      ),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .width(460.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(Color(0xF5141B29))
        .border(2.dp, accent, RoundedCornerShape(18.dp))
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
          imageVector = if (result.isVictory) Icons.Rounded.EmojiEvents else Icons.Rounded.Warning,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(34.dp),
        )
        Text(
          text = if (result.isVictory) stringResource(R.string.label_booyah) else stringResource(R.string.label_eliminated),
          style = MaterialTheme.typography.displayMedium.copy(fontSize = 30.sp, letterSpacing = 2.sp),
          color = accent,
        )
      }

      Text(
        text = "${stringResource(R.string.label_rank)} #${result.rank} / ${result.totalPlayers}",
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
        color = Color.White,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ResultStatTile(stringResource(R.string.label_kills), result.kills.toString(), FlameOrange, Modifier.weight(1f))
        ResultStatTile(stringResource(R.string.label_damage), result.damageDealt.toString(), FlameAmber, Modifier.weight(1f))
        ResultStatTile(stringResource(R.string.label_headshots), result.headshots.toString(), HeadshotGold, Modifier.weight(1f))
        ResultStatTile(stringResource(R.string.label_time), timeText, StormCyan, Modifier.weight(1f))
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(
          onClick = onReturnLobby,
          modifier = Modifier.weight(1f).height(50.dp).testTag("result_lobby_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Rounded.Home, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.action_lobby), style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        Button(
          onClick = onPlayAgain,
          colors = ButtonDefaults.buttonColors(containerColor = FlameOrange, contentColor = ObsidianBg),
          modifier = Modifier.weight(1.4f).height(50.dp).testTag("play_again_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Rounded.Replay, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.action_play_again), style = MaterialTheme.typography.labelLarge, color = ObsidianBg)
        }
      }
    }
  }
}

@Composable
private fun ResultStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Color(0xFF1E293B))
      .padding(vertical = 10.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = value,
      style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
      color = color,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
      color = Color(0xFF94A3B8),
    )
  }
}
