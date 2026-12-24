package com.example.game.world

import com.example.game.model.GlooWall
import com.example.game.model.LootItem
import com.example.game.model.LootKind
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.TreeProp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Deterministic tropical battle royale island (~220m playable diameter).
 * Shared single source of truth for heightfield rendering, collision physics, AI pathing, and minimap.
 */
class IslandMap {
  val islandRadius = 112f
  val playableRadius = 104f
  val waterLevel = 0.0f

  val obstacles = mutableListOf<Obstacle>()
  val trees = mutableListOf<TreeProp>()
  val initialLootSpawns = mutableListOf<LootItem>()

  init {
    buildLandmarks()
    buildTreesAndRocks()
    buildLootSpawns()
  }

  fun heightAt(x: Float, z: Float): Float {
    val dist = hypot(x, z)
    val normDist = dist / islandRadius

    // Smooth island falloff from plateau to sandy beach to seabed
    val islandMask = when {
      normDist < 0.72f -> 1f
      normDist < 1.18f -> {
        val t = (normDist - 0.72f) / 0.46f
        val s = t * t * (3f - 2f * t)
        1f - s
      }
      else -> 0f
    }

    // Rolling tactical hills + natural ridges
    val hills =
      sin(x * 0.036f + 0.6f) * cos(z * 0.034f - 0.2f) * 3.4f +
        sin(x * 0.078f - z * 0.062f) * 1.1f +
        cos(x * 0.022f + z * 0.025f) * 2.2f

    // Elevated north-east watch ridge & gentle central plateau
    val centerDist = hypot(x, z)
    val centerFlat = smoothstep(10f, 26f, centerDist)
    val neRidge = (1f - smoothstep(0f, 44f, hypot(x - 42f, z + 38f))) * 6.5f
    val portFlat = smoothstep(12f, 28f, hypot(x + 2f, z + 52f))
    val baseHeight = 2.6f + hills * centerFlat * portFlat + neRidge

    return -3.2f + (baseHeight + 3.2f) * islandMask
  }

  fun normalAt(x: Float, z: Float): FloatArray {
    val e = 0.75f
    val hL = heightAt(x - e, z)
    val hR = heightAt(x + e, z)
    val hD = heightAt(x, z - e)
    val hU = heightAt(x, z + e)
    val nx = hL - hR
    val ny = 2f * e
    val nz = hD - hU
    val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
    return floatArrayOf(nx / len, ny / len, nz / len)
  }

  fun terrainColorAt(x: Float, z: Float, y: Float): FloatArray {
    val dist = hypot(x, z)

    // Central helipad concrete circle
    if (dist < 10.5f) {
      return if (dist in 8.8f..9.7f) {
        floatArrayOf(0.95f, 0.72f, 0.16f, 1f) // Painted yellow helipad ring
      } else {
        floatArrayOf(0.46f, 0.49f, 0.52f, 1f) // Concrete pad
      }
    }

    // Crossroads dirt roads radiating from central helipad
    val onRoadNS = abs(x) < 3.6f && abs(z) < 76f
    val onRoadEW = abs(z) < 3.6f && abs(x) < 76f
    if ((onRoadNS || onRoadEW) && y > 0.7f) {
      return floatArrayOf(0.70f, 0.56f, 0.36f, 1f) // Warm sunlit dirt road
    }

    // North Container Port concrete apron
    if (abs(x + 2f) < 22f && abs(z + 52f) < 16f && y > 0.4f) {
      return floatArrayOf(0.48f, 0.50f, 0.53f, 1f)
    }

    return when {
      y < 0.1f -> floatArrayOf(0.68f, 0.62f, 0.44f, 1f) // Underwater sand
      y < 1.35f -> floatArrayOf(0.88f, 0.78f, 0.52f, 1f) // Warm golden beach sand
      y > 6.8f -> floatArrayOf(0.50f, 0.47f, 0.43f, 1f) // Rocky ridge crest
      y > 4.6f -> floatArrayOf(0.32f, 0.52f, 0.24f, 1f) // Upland olive grass
      else -> {
        val patch = (sin(x * 0.11f) * cos(z * 0.13f)) * 0.05f
        floatArrayOf(0.28f + patch, 0.58f + patch * 1.1f, 0.22f, 1f) // Lush tropical turf
      }
    }
  }

  private fun buildLandmarks() {
    var nextId = 1

    fun addBox(
      kind: ObstacleKind,
      cx: Float,
      cz: Float,
      halfW: Float,
      halfD: Float,
      height: Float,
      color: FloatArray,
      accent: FloatArray = floatArrayOf(0.25f, 0.27f, 0.30f, 1f),
      minimap: Boolean = true,
      yOffset: Float = 0f,
    ) {
      val base = heightAt(cx, cz) - 0.8f + yOffset
      val top = max(heightAt(cx, cz), base + 0.8f) + height + yOffset
      obstacles.add(
        Obstacle(
          id = nextId++,
          kind = kind,
          cx = cx,
          cz = cz,
          halfW = halfW,
          halfD = halfD,
          yMin = base,
          yMax = top,
          color = color,
          accentColor = accent,
          blocksBullets = true,
          showOnMinimap = minimap,
        )
      )
    }

    val concrete = floatArrayOf(0.76f, 0.73f, 0.67f, 1f)
    val darkRoof = floatArrayOf(0.24f, 0.28f, 0.34f, 1f)
    val terracotta = floatArrayOf(0.78f, 0.34f, 0.18f, 1f)
    val containerTeal = floatArrayOf(0.14f, 0.52f, 0.58f, 1f)
    val containerOrange = floatArrayOf(0.86f, 0.42f, 0.14f, 1f)
    val containerOlive = floatArrayOf(0.34f, 0.44f, 0.26f, 1f)
    val crateWood = floatArrayOf(0.64f, 0.44f, 0.22f, 1f)
    val sandbag = floatArrayOf(0.68f, 0.60f, 0.44f, 1f)

    // 1. Central Helipad Cover Barriers
    addBox(ObstacleKind.WALL, -9.5f, 0f, 0.65f, 3.2f, 1.35f, sandbag, darkRoof)
    addBox(ObstacleKind.WALL, 9.5f, 0f, 0.65f, 3.2f, 1.35f, sandbag, darkRoof)
    addBox(ObstacleKind.WALL, 0f, -9.5f, 3.2f, 0.65f, 1.35f, sandbag, darkRoof)
    addBox(ObstacleKind.WALL, 0f, 9.5f, 3.2f, 0.65f, 1.35f, sandbag, darkRoof)
    addBox(ObstacleKind.CRATE, 6.2f, 6.2f, 1.15f, 1.15f, 1.3f, crateWood, darkRoof, minimap = false)
    addBox(ObstacleKind.CRATE, -6.2f, -6.2f, 1.15f, 1.15f, 1.3f, crateWood, darkRoof, minimap = false)

    // 2. North Shipping Container Port (classic Free Fire dockyard feel)
    addBox(ObstacleKind.CONTAINER, -14f, -46f, 5.5f, 2.1f, 3.1f, containerOrange, darkRoof)
    addBox(ObstacleKind.CONTAINER, 6f, -46f, 5.5f, 2.1f, 3.1f, containerTeal, darkRoof)
    addBox(ObstacleKind.CONTAINER, -4f, -56f, 2.1f, 5.5f, 3.1f, containerOlive, darkRoof)
    addBox(ObstacleKind.CONTAINER, 15f, -56f, 2.1f, 5.5f, 3.1f, containerOrange, darkRoof)
    addBox(ObstacleKind.CONTAINER, -18f, -58f, 4.8f, 2.1f, 3.1f, containerTeal, darkRoof)
    // Stacked second-tier shipping container
    addBox(ObstacleKind.CONTAINER, -14f, -46f, 5.2f, 2.0f, 2.9f, containerOlive, darkRoof, minimap = false, yOffset = 3.1f)
    // Port Warehouse Building
    addBox(ObstacleKind.BUILDING, -2f, -68f, 9.0f, 4.8f, 5.6f, concrete, terracotta)

    // 3. East Watchtower & Military Outpost
    addBox(ObstacleKind.BUILDING, 46f, -34f, 4.2f, 4.2f, 8.8f, concrete, darkRoof)
    addBox(ObstacleKind.BUILDING, 34f, -24f, 5.6f, 4.0f, 4.8f, concrete, terracotta)
    addBox(ObstacleKind.WALL, 39f, -44f, 4.2f, 0.7f, 1.5f, sandbag, darkRoof)
    addBox(ObstacleKind.CONTAINER, 54f, -18f, 4.5f, 2.0f, 3.0f, containerOlive, darkRoof)

    // 4. West Palm Village Compound
    addBox(ObstacleKind.BUILDING, -46f, -8f, 5.2f, 4.2f, 4.6f, concrete, terracotta)
    addBox(ObstacleKind.BUILDING, -52f, 10f, 4.4f, 5.0f, 4.2f, concrete, terracotta)
    addBox(ObstacleKind.BUILDING, -34f, 14f, 4.0f, 3.8f, 4.4f, floatArrayOf(0.84f, 0.78f, 0.66f, 1f), terracotta)
    addBox(ObstacleKind.WALL, -38f, 0f, 3.2f, 0.65f, 1.4f, concrete, darkRoof)
    addBox(ObstacleKind.CRATE, -44f, 2f, 1.1f, 1.1f, 1.25f, crateWood, darkRoof, minimap = false)

    // 5. South Beach Bunker & Hangar
    addBox(ObstacleKind.BUILDING, -16f, 44f, 7.2f, 4.2f, 4.4f, floatArrayOf(0.62f, 0.64f, 0.60f, 1f), darkRoof)
    addBox(ObstacleKind.BUILDING, 20f, 42f, 6.2f, 4.6f, 4.6f, concrete, containerTeal)
    addBox(ObstacleKind.CONTAINER, 2f, 54f, 5.2f, 2.0f, 3.0f, containerOrange, darkRoof)
    addBox(ObstacleKind.WALL, 4f, 35f, 4.4f, 0.7f, 1.45f, sandbag, darkRoof)
    addBox(ObstacleKind.WALL, -28f, 38f, 0.7f, 3.6f, 1.45f, sandbag, darkRoof)

    // 6. Mid-field Tactical Cover Clusters
    val coverPoints = listOf(
      Pair(24f, 8f), Pair(28f, -4f), Pair(-24f, -26f), Pair(-18f, 24f),
      Pair(18f, -22f), Pair(46f, 22f), Pair(-48f, -34f), Pair(42f, 46f),
      Pair(-38f, 52f), Pair(62f, 4f), Pair(-66f, 28f),
    )
    coverPoints.forEachIndexed { i, (px, pz) ->
      if (i % 2 == 0) {
        addBox(ObstacleKind.CONTAINER, px, pz, 3.6f, 1.8f, 2.8f, if (i % 4 == 0) containerTeal else containerOrange, darkRoof)
      } else {
        addBox(ObstacleKind.CRATE, px, pz, 1.4f, 1.4f, 1.5f, crateWood, darkRoof, minimap = false)
        addBox(ObstacleKind.WALL, px + 2.6f, pz - 1.2f, 2.4f, 0.6f, 1.3f, sandbag, darkRoof, minimap = false)
      }
    }
  }

  private fun buildTreesAndRocks() {
    val rng = Random(7742)
    var nextId = 500

    // Scatter scenic boulders
    repeat(18) {
      val angle = rng.nextFloat() * Math.PI.toFloat() * 2f
      val r = 22f + rng.nextFloat() * 68f
      val x = cos(angle) * r
      val z = sin(angle) * r
      val y = heightAt(x, z)
      if (y > 0.9f && !isNearRoadOrHelipad(x, z) && !isInsideAnyObstacle(x, z, 3.0f)) {
        val hw = 1.6f + rng.nextFloat() * 1.4f
        val hd = 1.5f + rng.nextFloat() * 1.3f
        val h = 1.4f + rng.nextFloat() * 1.6f
        obstacles.add(
          Obstacle(
            id = nextId++,
            kind = ObstacleKind.ROCK,
            cx = x,
            cz = z,
            halfW = hw,
            halfD = hd,
            yMin = y - 0.8f,
            yMax = y + h,
            color = floatArrayOf(0.46f, 0.45f, 0.44f, 1f),
            accentColor = floatArrayOf(0.36f, 0.35f, 0.34f, 1f),
            blocksBullets = true,
            showOnMinimap = false,
          )
        )
      }
    }

    // Scatter lush palm & pine trees across the island
    repeat(95) {
      val angle = rng.nextFloat() * Math.PI.toFloat() * 2f
      val r = 15f + rng.nextFloat() * 82f
      val x = cos(angle) * r
      val z = sin(angle) * r
      val y = heightAt(x, z)
      if (y > 0.85f && !isNearRoadOrHelipad(x, z) && !isInsideAnyObstacle(x, z, 2.5f)) {
        val isPalm = y < 3.6f || r > 62f
        val h = if (isPalm) 6.5f + rng.nextFloat() * 3.8f else 5.8f + rng.nextFloat() * 3.2f
        trees.add(
          TreeProp(
            x = x,
            y = y,
            z = z,
            height = h,
            isPalm = isPalm,
            rotationDeg = rng.nextFloat() * 360f,
          )
        )
        obstacles.add(
          Obstacle(
            id = nextId++,
            kind = ObstacleKind.TREE_TRUNK,
            cx = x,
            cz = z,
            halfW = 0.42f,
            halfD = 0.42f,
            yMin = y - 0.4f,
            yMax = y + 3.4f,
            color = floatArrayOf(0.44f, 0.28f, 0.16f, 1f),
            blocksBullets = false,
            showOnMinimap = false,
          )
        )
      }
    }
  }

  private fun buildLootSpawns() {
    val coords = listOf(
      Pair(3f, 3f), Pair(-4f, -3f), Pair(0f, -15f), Pair(14f, 0f), Pair(-14f, 2f),
      Pair(-8f, -49f), Pair(2f, -49f), Pair(10f, -55f), Pair(-12f, -62f),
      Pair(36f, -32f), Pair(46f, -24f), Pair(48f, -42f),
      Pair(-42f, -1f), Pair(-42f, 11f), Pair(-56f, 2f),
      Pair(-12f, 36f), Pair(16f, 34f), Pair(2f, 47f),
      Pair(24f, 14f), Pair(30f, -10f), Pair(-28f, -22f), Pair(-22f, 28f),
      Pair(20f, -18f), Pair(40f, 22f), Pair(-40f, -34f), Pair(36f, 46f),
      Pair(-32f, 50f), Pair(56f, 2f), Pair(-60f, 22f), Pair(0f, 26f),
      Pair(0f, -30f), Pair(-28f, 2f), Pair(28f, 26f), Pair(54f, -10f),
    )
    val kinds = listOf(
      LootKind.AR, LootKind.SMG, LootKind.SHOTGUN, LootKind.SNIPER,
      LootKind.MEDKIT, LootKind.GLOO_WALL, LootKind.ARMOR, LootKind.AMMO,
    )
    coords.forEachIndexed { idx, (x, z) ->
      val y = heightAt(x, z) + 0.55f
      initialLootSpawns.add(
        LootItem(
          id = idx + 1,
          kind = kinds[idx % kinds.size],
          x = x,
          y = y,
          z = z,
          bobPhase = idx * 0.65f,
        )
      )
    }
  }

  private fun isNearRoadOrHelipad(x: Float, z: Float): Boolean {
    if (hypot(x, z) < 13.5f) return true
    if (abs(x) < 5.5f && abs(z) < 78f) return true
    if (abs(z) < 5.5f && abs(x) < 78f) return true
    if (abs(x + 2f) < 23f && abs(z + 52f) < 17f) return true
    return false
  }

  fun isInsideAnyObstacle(x: Float, z: Float, margin: Float = 0.5f): Boolean {
    for (o in obstacles) {
      if (o.kind == ObstacleKind.TREE_TRUNK) continue
      if (o.containsXZ(x, z, margin)) return true
    }
    return false
  }

  /**
   * Pushes a circle entity (player/bot) out of overlapping AABBs, gloo walls, and island ocean boundary.
   */
  fun resolvePosition(
    x: Float,
    z: Float,
    yFeet: Float,
    radius: Float,
    glooWalls: List<GlooWall>,
  ): Pair<Float, Float> {
    var rx = x
    var rz = z

    for (o in obstacles) {
      // Allow jumping onto or walking past low things if clearly above
      if (yFeet >= o.yMax - 0.1f) continue
      if (yFeet + 1.5f <= o.yMin) continue

      val closestX = rx.coerceIn(o.cx - o.halfW, o.cx + o.halfW)
      val closestZ = rz.coerceIn(o.cz - o.halfD, o.cz + o.halfD)
      val dx = rx - closestX
      val dz = rz - closestZ
      val distSq = dx * dx + dz * dz
      if (distSq < radius * radius) {
        if (distSq > 0.00001f) {
          val dist = sqrt(distSq)
          val push = radius - dist
          rx += (dx / dist) * push
          rz += (dz / dist) * push
        } else {
          // Deep inside: push along shortest axis
          val penLeft = (rx - (o.cx - o.halfW))
          val penRight = ((o.cx + o.halfW) - rx)
          val penBack = (rz - (o.cz - o.halfD))
          val penFront = ((o.cz + o.halfD) - rz)
          val m = min(min(penLeft, penRight), min(penBack, penFront))
          when (m) {
            penLeft -> rx = o.cx - o.halfW - radius
            penRight -> rx = o.cx + o.halfW + radius
            penBack -> rz = o.cz - o.halfD - radius
            else -> rz = o.cz + o.halfD + radius
          }
        }
      }
    }

    // Oriented gloo wall collisions
    for (g in glooWalls) {
      if (g.hp <= 0f) continue
      if (yFeet > g.yBase + g.height) continue
      val cosY = cos(-g.yawRad)
      val sinY = sin(-g.yawRad)
      val lx = (rx - g.cx) * cosY - (rz - g.cz) * sinY
      val lz = (rx - g.cx) * sinY + (rz - g.cz) * cosY
      val hw = g.width * 0.5f
      val hd = g.thickness * 0.5f
      val cx = lx.coerceIn(-hw, hw)
      val cz = lz.coerceIn(-hd, hd)
      val dx = lx - cx
      val dz = lz - cz
      val distSq = dx * dx + dz * dz
      if (distSq < radius * radius) {
        val dist = sqrt(distSq).coerceAtLeast(0.001f)
        val push = radius - dist
        val nlx = lx + (dx / dist) * push
        val nlz = lz + (dz / dist) * push
        val cosBack = cos(g.yawRad)
        val sinBack = sin(g.yawRad)
        rx = g.cx + nlx * cosBack - nlz * sinBack
        rz = g.cz + nlx * sinBack + nlz * cosBack
      }
    }

    // Clamp to island coast
    val distFromCenter = hypot(rx, rz)
    if (distFromCenter > playableRadius) {
      val scale = playableRadius / distFromCenter
      rx *= scale
      rz *= scale
    }

    return Pair(rx, rz)
  }

  data class RayHit(val distance: Float, val glooWallId: Int = -1)

  /**
   * Finds the closest world obstacle or gloo wall hit along a 3D ray.
   */
  fun raycastWorld(
    ox: Float,
    oy: Float,
    oz: Float,
    dx: Float,
    dy: Float,
    dz: Float,
    maxDist: Float,
    glooWalls: List<GlooWall>,
  ): RayHit {
    var best = maxDist
    var hitGlooId = -1

    // Obstacles AABB slab test
    for (o in obstacles) {
      if (!o.blocksBullets) continue
      val t = intersectRayAABB(
        ox, oy, oz, dx, dy, dz,
        o.cx - o.halfW, o.yMin, o.cz - o.halfD,
        o.cx + o.halfW, o.yMax, o.cz + o.halfD,
        best,
      )
      if (t != null && t < best) {
        best = t
        hitGlooId = -1
      }
    }

    // Oriented gloo walls
    for (g in glooWalls) {
      if (g.hp <= 0f) continue
      val cosY = cos(-g.yawRad)
      val sinY = sin(-g.yawRad)
      val lox = (ox - g.cx) * cosY - (oz - g.cz) * sinY
      val loz = (ox - g.cx) * sinY + (oz - g.cz) * cosY
      val ldx = dx * cosY - dz * sinY
      val ldz = dx * sinY + dz * cosY
      val t = intersectRayAABB(
        lox, oy, loz, ldx, dy, ldz,
        -g.width * 0.5f, g.yBase, -g.thickness * 0.5f,
        g.width * 0.5f, g.yBase + g.height, g.thickness * 0.5f,
        best,
      )
      if (t != null && t < best) {
        best = t
        hitGlooId = g.id
      }
    }

    // Coarse terrain occlusion check (8 steps)
    val steps = 10
    val stepLen = best / steps
    for (i in 1..steps) {
      val dist = i * stepLen
      val px = ox + dx * dist
      val py = oy + dy * dist
      val pz = oz + dz * dist
      if (py < heightAt(px, pz)) {
        best = dist
        hitGlooId = -1
        break
      }
    }

    return RayHit(best, hitGlooId)
  }

  private fun intersectRayAABB(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    minX: Float, minY: Float, minZ: Float,
    maxX: Float, maxY: Float, maxZ: Float,
    maxDist: Float,
  ): Float? {
    var tMin = 0f
    var tMax = maxDist

    if (abs(dx) < 1e-6f) {
      if (ox < minX || ox > maxX) return null
    } else {
      val inv = 1f / dx
      var t1 = (minX - ox) * inv
      var t2 = (maxX - ox) * inv
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tMin = max(tMin, t1)
      tMax = min(tMax, t2)
      if (tMin > tMax) return null
    }

    if (abs(dy) < 1e-6f) {
      if (oy < minY || oy > maxY) return null
    } else {
      val inv = 1f / dy
      var t1 = (minY - oy) * inv
      var t2 = (maxY - oy) * inv
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tMin = max(tMin, t1)
      tMax = min(tMax, t2)
      if (tMin > tMax) return null
    }

    if (abs(dz) < 1e-6f) {
      if (oz < minZ || oz > maxZ) return null
    } else {
      val inv = 1f / dz
      var t1 = (minZ - oz) * inv
      var t2 = (maxZ - oz) * inv
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tMin = max(tMin, t1)
      tMax = min(tMax, t2)
      if (tMin > tMax) return null
    }

    return if (tMin >= 0f && tMin <= maxDist) tMin else null
  }

  private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
  }
}
