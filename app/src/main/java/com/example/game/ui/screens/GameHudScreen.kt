package com.example.game.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.GamePhase
import com.example.game.model.HudSnapshot
import com.example.game.model.Obstacle
import com.example.game.ui.components.CombatActionCluster
import com.example.game.ui.components.HoldFireButton
import com.example.game.ui.components.LookDragSurface
import com.example.game.ui.components.MinimapCanvas
import com.example.game.ui.components.VirtualJoystick
import com.example.game.ui.components.WeaponSlotStrip
import com.example.ui.theme.FlameAmber
import com.example.ui.theme.FlameOrange
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.HealGreen
import com.example.ui.theme.HudGlass
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ShieldBlue
import com.example.ui.theme.StormCyan
import com.example.ui.theme.TacticalRed
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GameHudScreen(
  hud: HudSnapshot,
  obstacles: List<Obstacle>,
  islandRadius: Float,
  onMove: (Float, Float) -> Unit,
  onLookDelta: (Float, Float) -> Unit,
  onFiringChanged: (Boolean) -> Unit,
  onToggleAds: () -> Unit,
  onJump: () -> Unit,
  onToggleCrouch: () -> Unit,
  onReload: () -> Unit,
  onDeployGloo: () -> Unit,
  onUseMedkit: () -> Unit,
  onSelectWeapon: (Int) -> Unit,
  onTogglePause: () -> Unit,
  onToggleMute: () -> Unit,
  onReturnLobby: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val fullW = constraints.maxWidth.toFloat()
    val fullH = constraints.maxHeight.toFloat()

    // Full-screen touch-drag look area behind controls
    LookDragSurface(
      onLookDelta = onLookDelta,
      modifier = Modifier.fillMaxSize(),
    )

    // Sniper Scope Blackout Vignette + Tactical Reticle
    if (hud.isSniperScoped) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.minDimension * 0.42f
        drawRect(
          brush = Brush.radialGradient(
            0.0f to Color.Transparent,
            0.84f to Color.Transparent,
            0.88f to Color.Black,
            1.0f to Color.Black,
            center = Offset(cx, cy),
            radius = r,
          )
        )
        drawCircle(color = Color(0xCC000000), radius = r, center = Offset(cx, cy), style = Stroke(width = 6f))
        drawLine(Color(0xDD000000), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 2.4f)
        drawLine(Color(0xDD000000), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 2.4f)
        // Mildot ticks
        for (i in -3..3) {
          if (i == 0) continue
          val d = i * 32f
          drawLine(Color(0xBB000000), Offset(cx + d, cy - 8f), Offset(cx + d, cy + 8f), strokeWidth = 2f)
          drawLine(Color(0xBB000000), Offset(cx - 8f, cy + d), Offset(cx + 8f, cy + d), strokeWidth = 2f)
        }
        drawCircle(color = TacticalRed, radius = 4f, center = Offset(cx, cy))
      }
    }

    // Center Dynamic Crosshair + Hitmarker X + Hurt Direction Arc
    if (hud.phase == GamePhase.PLAYING) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f

        if (!hud.isSniperScoped) {
          val gap = if (hud.isAds) 6f else if (hud.isCrouching) 9f else 13f
          val len = 10f
          val crossCol = if (hud.enemyAimAlert) TacticalRed else Color.White.copy(alpha = 0.92f)
          drawLine(crossCol, Offset(cx - gap - len, cy), Offset(cx - gap, cy), strokeWidth = 3f)
          drawLine(crossCol, Offset(cx + gap, cy), Offset(cx + gap + len, cy), strokeWidth = 3f)
          drawLine(crossCol, Offset(cx, cy - gap - len), Offset(cx, cy - gap), strokeWidth = 3f)
          drawLine(crossCol, Offset(cx, cy + gap), Offset(cx, cy + gap + len), strokeWidth = 3f)
          drawCircle(color = FlameAmber, radius = 2.5f, center = Offset(cx, cy))
        }

        // Hitmarker X burst on confirmed hit
        if (hud.hitMarkerAlpha > 0.01f) {
          val hmCol = (if (hud.hitMarkerHeadshot) HeadshotGold else Color.White).copy(alpha = hud.hitMarkerAlpha)
          val inner = 7f
          val outer = if (hud.hitMarkerHeadshot) 22f else 17f
          drawLine(hmCol, Offset(cx - outer, cy - outer), Offset(cx - inner, cy - inner), strokeWidth = 4f)
          drawLine(hmCol, Offset(cx + outer, cy - outer), Offset(cx + inner, cy - inner), strokeWidth = 4f)
          drawLine(hmCol, Offset(cx - outer, cy + outer), Offset(cx - inner, cy + inner), strokeWidth = 4f)
          drawLine(hmCol, Offset(cx + outer, cy + outer), Offset(cx + inner, cy + inner), strokeWidth = 4f)
        }

        // Directional damage arc indicating shooter direction
        val hAng = hud.hurtAngleRad
        if (hAng != null && hud.hurtAngleAlpha > 0.02f) {
          val deg = Math.toDegrees(hAng.toDouble()).toFloat() - 90f
          val arcR = 96f
          drawArc(
            color = TacticalRed.copy(alpha = hud.hurtAngleAlpha * 0.9f),
            startAngle = deg - 22f,
            sweepAngle = 44f,
            useCenter = false,
            topLeft = Offset(cx - arcR, cy - arcR),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(width = 8f),
          )
        }
      }
    }

    // Floating 3D-projected damage numbers
    for (pop in hud.damagePopups) {
      if (pop.screenX in 0.05f..0.95f && pop.screenY in 0.05f..0.92f) {
        val alpha = (1f - pop.age / pop.maxAge).coerceIn(0f, 1f)
        Text(
          text = pop.amount.toString(),
          style = MaterialTheme.typography.titleMedium.copy(
            fontSize = if (pop.isHeadshot) 20.sp else 15.sp,
            fontWeight = FontWeight.Bold,
          ),
          color = (if (pop.isHeadshot) HeadshotGold else Color.White).copy(alpha = alpha),
          modifier = Modifier.offset {
            IntOffset((pop.screenX * fullW).roundToInt() - 16, (pop.screenY * fullH).roundToInt() - 16)
          },
        )
      }
    }

    // Damage / Storm red edge vignette
    if (hud.damageFlashAlpha > 0.01f || hud.inStorm) {
      val edgeAlpha = maxOf(hud.damageFlashAlpha * 0.45f, if (hud.inStorm) 0.24f else 0f)
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.radialGradient(
              colors = listOf(Color.Transparent, Color.Transparent, TacticalRed.copy(alpha = edgeAlpha))
            )
          )
      )
    }

    // Safe-area HUD chrome
    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      // TOP-LEFT: Live Minimap + Zone timer pill + Kill feed
      Column(
        modifier = Modifier.align(Alignment.TopStart),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
          MinimapCanvas(
            minimap = hud.minimap,
            obstacles = obstacles,
            islandRadius = islandRadius,
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (hud.inStorm) TacticalRed.copy(alpha = 0.85f) else HudGlass)
                .border(1.dp, if (hud.inStorm) Color.White else StormCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (hud.inStorm) Color.White else StormCyan,
                modifier = Modifier.size(13.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = when {
                  hud.inStorm -> stringResource(R.string.label_zone_warning)
                  hud.zoneIsShrinking -> "${stringResource(R.string.label_zone_shrinking)} ${hud.zoneTimerSec}s"
                  else -> "${stringResource(R.string.label_zone_next)} ${hud.zoneTimerSec}s"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White,
              )
            }

            // Kill feed entries
            hud.killFeed.take(3).forEach { kf ->
              val bg = if (kf.isPlayerInvolved) Color(0xCCFF6B1A) else HudGlass
              Text(
                text = "${kf.killer} ▸ ${kf.victim} [${kf.weaponCode}${if (kf.isHeadshot) " ★" else ""}]",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (kf.isPlayerInvolved) ObsidianBg else Color.White,
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(bg)
                  .padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      // TOP-RIGHT: Alive | Kills counters + Pause button
      Row(
        modifier = Modifier.align(Alignment.TopEnd),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HudCounterPill(label = stringResource(R.string.label_alive), value = hud.aliveCount.toString(), accent = FlameAmber)
        HudCounterPill(label = stringResource(R.string.label_kills), value = hud.kills.toString(), accent = FlameOrange)
        IconButton(
          onClick = onTogglePause,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(HudGlass)
            .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(8.dp))
            .testTag("pause_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Pause,
            contentDescription = stringResource(R.string.action_pause),
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      // CENTER-TOP: Parachute hint OR Pickup Banner
      Column(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (hud.phase == GamePhase.PARACHUTE) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xD90F172A))
              .border(1.5.dp, FlameAmber, RoundedCornerShape(10.dp))
              .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${stringResource(R.string.label_parachute_hint)} • ${hud.parachuteAltitude}m",
              style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
              color = FlameAmber,
            )
          }
        }
        AnimatedVisibility(
          visible = hud.pickupBanner != null && hud.phase == GamePhase.PLAYING,
          enter = fadeIn(),
          exit = fadeOut(),
        ) {
          Text(
            text = hud.pickupBanner.orEmpty(),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = ObsidianBg,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(HeadshotGold)
              .padding(horizontal = 12.dp, vertical = 4.dp),
          )
        }
      }

      // BOTTOM-LEFT: Virtual movement joystick + secondary left-hand Fire button
      Row(
        modifier = Modifier.align(Alignment.BottomStart),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        VirtualJoystick(
          onMove = onMove,
          size = 118.dp,
        )
        if (hud.phase == GamePhase.PLAYING) {
          HoldFireButton(
            onFiringChanged = onFiringChanged,
            size = 54.dp,
            testTag = "fire_button_left",
            modifier = Modifier.padding(bottom = 6.dp),
          )
        }
      }

      // BOTTOM-CENTER: Weapon slots + Armor & Health bars
      Column(
        modifier = Modifier.align(Alignment.BottomCenter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (hud.phase == GamePhase.PLAYING) {
          WeaponSlotStrip(
            weapons = hud.weapons,
            onSelectSlot = onSelectWeapon,
          )
        }
        HealthArmorBar(hp = hud.hp, maxHp = hud.maxHp, armor = hud.armor)
      }

      // BOTTOM-RIGHT: Combat action cluster
      if (hud.phase == GamePhase.PLAYING) {
        CombatActionCluster(
          isAds = hud.isAds,
          isCrouching = hud.isCrouching,
          isReloading = hud.isReloading,
          reloadProgress = hud.reloadProgress,
          isHealing = hud.isHealing,
          healProgress = hud.healProgress,
          glooCount = hud.glooWalls,
          medkitCount = hud.medkits,
          onFiringChanged = onFiringChanged,
          onToggleAds = onToggleAds,
          onJump = onJump,
          onToggleCrouch = onToggleCrouch,
          onReload = onReload,
          onDeployGloo = onDeployGloo,
          onUseMedkit = onUseMedkit,
          modifier = Modifier.align(Alignment.BottomEnd),
        )
      }
    }

    // Pause Overlay Modal
    if (hud.phase == GamePhase.PAUSED) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xB80B0F18)),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          modifier = Modifier
            .width(300.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF2141B29))
            .border(1.5.dp, FlameOrange, RoundedCornerShape(16.dp))
            .padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(R.string.label_paused),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
          )
          Button(
            onClick = onTogglePause,
            colors = ButtonDefaults.buttonColors(containerColor = FlameOrange, contentColor = ObsidianBg),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("resume_button"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.labelLarge)
          }
          OutlinedButton(
            onClick = onToggleMute,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_mute_button"),
          ) {
            Icon(
              if (hud.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              if (hud.isMuted) "SOUND: OFF" else "SOUND: ON",
              style = MaterialTheme.typography.labelLarge,
              color = Color.White,
            )
          }
          OutlinedButton(
            onClick = onReturnLobby,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_lobby_button"),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = null, tint = TacticalRed, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_lobby), style = MaterialTheme.typography.labelLarge, color = TacticalRed)
          }
        }
      }
    }
  }
}

@Composable
private fun HudCounterPill(label: String, value: String, accent: Color) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .background(HudGlass)
      .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
      .padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
    Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = accent)
  }
}

@Composable
private fun HealthArmorBar(hp: Int, maxHp: Int, armor: Int) {
  val hpRatio = (hp.toFloat() / maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
  val armorRatio = (armor.toFloat() / 100f).coerceIn(0f, 1f)
  val hpColor = when {
    hpRatio > 0.5f -> HealGreen
    hpRatio > 0.25f -> FlameAmber
    else -> TacticalRed
  }

  Column(
    modifier = Modifier
      .width(210.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(HudGlass)
      .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(10.dp))
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // Armor bar
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(Icons.Rounded.Shield, contentDescription = null, tint = ShieldBlue, modifier = Modifier.size(12.dp))
      Box(
        modifier = Modifier
          .weight(1f)
          .height(5.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(Color(0x44000000)),
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(armorRatio)
            .clip(RoundedCornerShape(3.dp))
            .background(ShieldBlue),
        )
      }
      Text(text = armor.toString(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = ShieldBlue)
    }
    // Health bar
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(Icons.Rounded.Favorite, contentDescription = null, tint = hpColor, modifier = Modifier.size(12.dp))
      Box(
        modifier = Modifier
          .weight(1f)
          .height(9.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(Color(0x55000000)),
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(hpRatio)
            .clip(RoundedCornerShape(4.dp))
            .background(hpColor),
        )
      }
      Text(text = "$hp", style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp), color = Color.White)
    }
  }
}
