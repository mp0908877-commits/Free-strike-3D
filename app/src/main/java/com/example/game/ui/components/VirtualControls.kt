package com.example.game.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.South
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.HudWeaponSnapshot
import com.example.ui.theme.FlameAmber
import com.example.ui.theme.FlameOrange
import com.example.ui.theme.HealGreen
import com.example.ui.theme.HudGlass
import com.example.ui.theme.StormCyan
import kotlin.math.hypot

@Composable
fun VirtualJoystick(
  onMove: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
  size: Dp = 124.dp,
) {
  var thumbOffset by remember { mutableStateOf(Offset.Zero) }
  var isSprinting by remember { mutableStateOf(false) }

  Box(
    modifier = modifier
      .size(size)
      .testTag("virtual_joystick")
      .pointerInput(Unit) {
        val maxR = this.size.width * 0.36f
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
          fun update(pos: Offset) {
            val delta = pos - center
            val dist = hypot(delta.x, delta.y)
            val clamped = if (dist > maxR) delta * (maxR / dist) else delta
            thumbOffset = clamped
            val nx = (clamped.x / maxR).coerceIn(-1f, 1f)
            val ny = (clamped.y / maxR).coerceIn(-1f, 1f)
            isSprinting = hypot(nx, ny) > 0.78f
            onMove(nx, ny)
          }
          update(down.position)
          do {
            val event = awaitPointerEvent()
            val ptr = event.changes.firstOrNull { it.id == down.id }
            if (ptr != null && ptr.pressed) {
              update(ptr.position)
              ptr.consume()
            } else {
              break
            }
          } while (true)
          thumbOffset = Offset.Zero
          isSprinting = false
          onMove(0f, 0f)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val radius = this.size.minDimension * 0.44f
      val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
      drawCircle(color = Color(0x4D0F172A), radius = radius, center = center)
      drawCircle(
        color = if (isSprinting) FlameAmber.copy(alpha = 0.85f) else Color(0x88E2E8F0),
        radius = radius,
        center = center,
        style = Stroke(width = if (isSprinting) 4f else 2.2f),
      )
      drawCircle(
        color = if (isSprinting) FlameOrange.copy(alpha = 0.92f) else Color(0xCCF8FAFC),
        radius = radius * 0.38f,
        center = center + thumbOffset,
      )
    }
    if (isSprinting) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.DirectionsRun,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 6.dp)
          .size(16.dp),
      )
    }
  }
}

@Composable
fun LookDragSurface(
  onLookDelta: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .testTag("look_drag_surface")
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          var lastPos = down.position
          do {
            val event = awaitPointerEvent()
            val ptr = event.changes.firstOrNull { it.id == down.id }
            if (ptr != null && ptr.pressed) {
              val delta = ptr.position - lastPos
              lastPos = ptr.position
              if (delta.x != 0f || delta.y != 0f) {
                onLookDelta(delta.x, delta.y)
              }
              ptr.consume()
            } else {
              break
            }
          } while (true)
        }
      }
  )
}

@Composable
fun HoldFireButton(
  onFiringChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  size: Dp = 76.dp,
  testTag: String = "fire_button",
) {
  var pressed by remember { mutableStateOf(false) }
  val cd = stringResource(R.string.action_fire)

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(if (pressed) FlameOrange.copy(alpha = 0.92f) else Color(0xCCFF5A1F))
      .border(2.5.dp, if (pressed) Color.White else FlameAmber, CircleShape)
      .testTag(testTag)
      .semantics { contentDescription = cd }
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          pressed = true
          onFiringChanged(true)
          down.consume()
          do {
            val event = awaitPointerEvent()
            val ptr = event.changes.firstOrNull { it.id == down.id }
            if (ptr == null || !ptr.pressed) break
            ptr.consume()
          } while (true)
          pressed = false
          onFiringChanged(false)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.AdsClick,
      contentDescription = null,
      tint = Color.White,
      modifier = Modifier.size(size * 0.48f),
    )
  }
}

@Composable
fun TacticalActionCircle(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
  size: Dp = 50.dp,
  active: Boolean = false,
  accentColor: Color = Color.White,
  badgeCount: Int? = null,
  progress: Float = 0f,
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(if (active) accentColor.copy(alpha = 0.35f) else HudGlass)
      .border(1.6.dp, if (active) accentColor else Color(0x77CBD5E1), CircleShape)
      .testTag(testTag)
      .semantics { this.contentDescription = contentDescription }
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    if (progress > 0f) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawArc(
          color = accentColor,
          startAngle = -90f,
          sweepAngle = 360f * progress,
          useCenter = false,
          style = Stroke(width = 6f),
        )
      }
    }
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (active) Color.White else accentColor,
      modifier = Modifier.size(22.dp),
    )
    if (badgeCount != null) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(3.dp)
          .clip(CircleShape)
          .background(accentColor)
          .padding(horizontal = 4.dp, vertical = 1.dp),
      ) {
        Text(
          text = badgeCount.toString(),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
          color = Color(0xFF0B0F18),
        )
      }
    }
  }
}

@Composable
fun CombatActionCluster(
  isAds: Boolean,
  isCrouching: Boolean,
  isReloading: Boolean,
  reloadProgress: Float,
  isHealing: Boolean,
  healProgress: Float,
  glooCount: Int,
  medkitCount: Int,
  onFiringChanged: (Boolean) -> Unit,
  onToggleAds: () -> Unit,
  onJump: () -> Unit,
  onToggleCrouch: () -> Unit,
  onReload: () -> Unit,
  onDeployGloo: () -> Unit,
  onUseMedkit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.End,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      TacticalActionCircle(
        icon = Icons.Rounded.LocalHospital,
        contentDescription = stringResource(R.string.action_medkit),
        onClick = onUseMedkit,
        testTag = "medkit_button",
        active = isHealing,
        accentColor = HealGreen,
        badgeCount = medkitCount,
        progress = healProgress,
      )
      TacticalActionCircle(
        icon = Icons.Rounded.Shield,
        contentDescription = stringResource(R.string.action_gloo),
        onClick = onDeployGloo,
        testTag = "gloo_wall_button",
        accentColor = StormCyan,
        badgeCount = glooCount,
      )
      TacticalActionCircle(
        icon = Icons.Rounded.CenterFocusStrong,
        contentDescription = stringResource(R.string.action_ads),
        onClick = onToggleAds,
        testTag = "ads_button",
        active = isAds,
        accentColor = FlameAmber,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
      TacticalActionCircle(
        icon = Icons.Rounded.Refresh,
        contentDescription = stringResource(R.string.action_reload),
        onClick = onReload,
        testTag = "reload_button",
        active = isReloading,
        accentColor = FlameAmber,
        progress = reloadProgress,
      )
      TacticalActionCircle(
        icon = Icons.Rounded.South,
        contentDescription = stringResource(R.string.action_crouch),
        onClick = onToggleCrouch,
        testTag = "crouch_button",
        active = isCrouching,
        accentColor = Color.White,
      )
      HoldFireButton(
        onFiringChanged = onFiringChanged,
        size = 76.dp,
        testTag = "fire_button_right",
      )
      TacticalActionCircle(
        icon = Icons.Rounded.ArrowUpward,
        contentDescription = stringResource(R.string.action_jump),
        onClick = onJump,
        testTag = "jump_button",
        size = 54.dp,
        accentColor = Color.White,
      )
    }
  }
}

@Composable
fun WeaponSlotStrip(
  weapons: List<HudWeaponSnapshot>,
  onSelectSlot: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    weapons.forEachIndexed { idx, slot ->
      val borderColor = if (slot.isSelected) FlameOrange else Color(0x5594A3B8)
      val bg = if (slot.isSelected) Color(0xCC1E293B) else HudGlass
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(bg)
          .border(1.5.dp, borderColor, RoundedCornerShape(8.dp))
          .testTag("weapon_slot_$idx")
          .clickable { onSelectSlot(idx) }
          .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = slot.type.displayName,
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
          color = if (slot.isSelected) FlameAmber else Color(0xFFCBD5E1),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = "${slot.magAmmo}",
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
          color = if (slot.magAmmo == 0) Color(0xFFFF453A) else Color.White,
        )
        Text(
          text = "/${slot.reserveAmmo}",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = Color(0xFF94A3B8),
        )
      }
    }
  }
}
