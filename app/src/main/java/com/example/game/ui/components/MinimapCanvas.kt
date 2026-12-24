package com.example.game.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.MinimapSnapshot
import com.example.game.model.Obstacle
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.StormCyan
import com.example.ui.theme.TacticalRed

@Composable
fun MinimapCanvas(
  minimap: MinimapSnapshot,
  obstacles: List<Obstacle>,
  islandRadius: Float,
  modifier: Modifier = Modifier,
) {
  val cd = stringResource(R.string.cd_minimap)
  Box(
    modifier = modifier
      .size(104.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(Color(0xB80A2636))
      .border(1.5.dp, Color(0x8838BDF8), RoundedCornerShape(12.dp))
      .semantics { contentDescription = cd },
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val w = size.width
      val h = size.height
      val cx = w * 0.5f
      val cy = h * 0.5f
      val scale = (minOf(w, h) * 0.45f) / islandRadius

      fun mapX(wx: Float) = cx + wx * scale
      fun mapY(wz: Float) = cy + wz * scale

      // Island landmass circle
      drawCircle(
        color = Color(0xFF285832),
        radius = islandRadius * scale,
        center = Offset(cx, cy),
      )

      // Crossroads dirt roads
      drawLine(
        color = Color(0x99C7A266),
        start = Offset(mapX(0f), mapY(-76f)),
        end = Offset(mapX(0f), mapY(76f)),
        strokeWidth = 3f,
      )
      drawLine(
        color = Color(0x99C7A266),
        start = Offset(mapX(-76f), mapY(0f)),
        end = Offset(mapX(76f), mapY(0f)),
        strokeWidth = 3f,
      )

      // Central helipad ring
      drawCircle(
        color = Color(0xFF6B7280),
        radius = 10.5f * scale,
        center = Offset(cx, cy),
      )

      // Static building & container footprints
      for (o in obstacles) {
        if (!o.showOnMinimap) continue
        drawRect(
          color = Color(0xCC94A3B8),
          topLeft = Offset(mapX(o.cx - o.halfW), mapY(o.cz - o.halfD)),
          size = Size((o.halfW * 2f * scale).coerceAtLeast(2f), (o.halfD * 2f * scale).coerceAtLeast(2f)),
        )
      }

      // Loot crate dots
      for ((lx, lz) in minimap.lootDots) {
        drawCircle(
          color = HeadshotGold.copy(alpha = 0.85f),
          radius = 1.9f,
          center = Offset(mapX(lx), mapY(lz)),
        )
      }

      // Next safe zone inner ring (white)
      drawCircle(
        color = Color.White.copy(alpha = 0.78f),
        radius = (minimap.targetZoneRadius * scale).coerceAtLeast(2f),
        center = Offset(mapX(minimap.targetZoneX), mapY(minimap.targetZoneZ)),
        style = Stroke(width = 1.4f),
      )

      // Active storm zone boundary (cyan)
      drawCircle(
        color = StormCyan,
        radius = (minimap.zoneRadius * scale).coerceAtLeast(2f),
        center = Offset(mapX(minimap.zoneX), mapY(minimap.zoneZ)),
        style = Stroke(width = 2.4f),
      )

      // Active gunfire radar pings (red)
      for ((px, pz) in minimap.pings) {
        drawCircle(
          color = TacticalRed.copy(alpha = 0.35f),
          radius = 6f,
          center = Offset(mapX(px), mapY(pz)),
        )
        drawCircle(
          color = TacticalRed,
          radius = 2.8f,
          center = Offset(mapX(px), mapY(pz)),
        )
      }

      // Player directional arrow
      val px = mapX(minimap.playerX)
      val py = mapY(minimap.playerZ)
      val deg = Math.toDegrees(minimap.playerYawRad.toDouble()).toFloat()
      rotate(degrees = deg, pivot = Offset(px, py)) {
        val arrow = Path().apply {
          moveTo(px, py - 6.5f)
          lineTo(px + 4.5f, py + 4.5f)
          lineTo(px, py + 1.8f)
          lineTo(px - 4.5f, py + 4.5f)
          close()
        }
        drawPath(arrow, color = Color(0xFFFFB703))
        drawPath(arrow, color = Color.Black, style = Stroke(width = 1.1f))
      }
    }
  }
}
