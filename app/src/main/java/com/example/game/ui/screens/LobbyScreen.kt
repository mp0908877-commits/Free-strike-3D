package com.example.game.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.CareerStats
import com.example.game.model.OperatorSkin
import com.example.ui.theme.FlameAmber
import com.example.ui.theme.FlameOrange
import com.example.ui.theme.HudGlass
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StormCyan

@Composable
fun LobbyScreen(
  careerStats: CareerStats,
  isMuted: Boolean,
  onSelectSkin: (OperatorSkin) -> Unit,
  onToggleMute: () -> Unit,
  onStartMatch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val pulseTransition = rememberInfiniteTransition(label = "cta_pulse")
  val ctaScale by pulseTransition.animateFloat(
    initialValue = 1f,
    targetValue = 1.035f,
    animationSpec = infiniteRepeatable(
      animation = tween(1100, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "cta_scale",
  )

  Box(modifier = modifier.fillMaxSize()) {
    // Rich golden-hour tropical battle royale hero art layered over live 3D engine
    Image(
      painter = painterResource(id = R.drawable.img_lobby_banner_1798028255738),
      contentDescription = stringResource(R.string.cd_lobby_art),
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )

    // Atmospheric diagonal scrim so UI pops crisply with zero muddy box walls
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            colors = listOf(
              Color(0xD90B0F18),
              Color(0x700B0F18),
              Color(0xBF0B0F18),
            )
          )
        )
    )

    // Main safe-area content
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 24.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      // Top bar: Title emblem + sound toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(width = 6.dp, height = 34.dp)
                .background(Brush.verticalGradient(listOf(FlameAmber, FlameOrange)), RoundedCornerShape(3.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column {
              Text(
                text = "FIRE DROP",
                style = MaterialTheme.typography.displayMedium.copy(
                  fontSize = 36.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 3.sp,
                ),
                color = Color.White,
              )
              Text(
                text = stringResource(R.string.title_lobby_tagline),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
                color = StormCyan,
              )
            }
          }
        }

        IconButton(
          onClick = onToggleMute,
          modifier = Modifier
            .clip(CircleShape)
            .background(HudGlass)
            .border(1.dp, Color(0x55FFFFFF), CircleShape)
            .testTag("mute_button"),
        ) {
          Icon(
            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = stringResource(R.string.action_mute),
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      // Bottom row: Career stats + Skin selector on left, glowing DROP IN CTA on right
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          // Operator skin selector
          Column(
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(HudGlass)
              .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = stringResource(R.string.label_loadout),
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFFCBD5E1),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              OperatorSkin.entries.forEach { skin ->
                val selected = careerStats.selectedSkin == skin
                val labelRes = when (skin) {
                  OperatorSkin.BLAZE -> R.string.label_skin_blaze
                  OperatorSkin.COBALT -> R.string.label_skin_cobalt
                  OperatorSkin.VIPER -> R.string.label_skin_viper
                  OperatorSkin.GHOST -> R.string.label_skin_ghost
                }
                Row(
                  modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Color(0x44FF6B1A) else Color(0x330F172A))
                    .border(
                      width = if (selected) 2.dp else 1.dp,
                      color = if (selected) FlameAmber else Color(0x4494A3B8),
                      shape = RoundedCornerShape(8.dp),
                    )
                    .testTag("skin_${skin.id}")
                    .clickable { onSelectSkin(skin) }
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier = Modifier
                      .size(14.dp)
                      .clip(CircleShape)
                      .background(Color(skin.hexColor))
                      .border(1.dp, Color.White, CircleShape)
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White,
                  )
                }
              }
            }
          }

          // Compact career stats strip
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(HudGlass)
              .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(12.dp))
              .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            StatChip(stringResource(R.string.label_stat_matches), careerStats.matchesPlayed.toString())
            StatChip(stringResource(R.string.label_stat_wins), careerStats.wins.toString(), FlameAmber)
            StatChip(stringResource(R.string.label_stat_elims), careerStats.totalElims.toString(), StormCyan)
            StatChip(
              stringResource(R.string.label_stat_best),
              if (careerStats.bestRank == 0) "--" else "#${careerStats.bestRank}",
            )
          }
        }

        // Primary CTA: DROP IN
        Button(
          onClick = onStartMatch,
          colors = ButtonDefaults.buttonColors(containerColor = FlameOrange, contentColor = ObsidianBg),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .scale(ctaScale)
            .height(60.dp)
            .width(210.dp)
            .border(2.dp, FlameAmber, RoundedCornerShape(14.dp))
            .testTag("drop_in_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.FlightTakeoff,
            contentDescription = null,
            tint = ObsidianBg,
            modifier = Modifier.size(24.dp),
          )
          Spacer(Modifier.width(10.dp))
          Text(
            text = stringResource(R.string.action_drop_in),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp, letterSpacing = 1.6.sp),
            color = ObsidianBg,
          )
        }
      }
    }
  }
}

@Composable
private fun StatChip(label: String, value: String, valueColor: Color = Color.White) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = valueColor)
    Text(text = label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Color(0xFF94A3B8))
  }
}
