package com.example.game.render

import android.opengl.GLES20
import com.example.game.model.ObstacleKind
import com.example.game.world.IslandMap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GlMesh(
  val vboId: Int,
  val vertexCount: Int,
  val strideBytes: Int,
)

/**
 * Procedural 3D mesh generator uploading interleaved (pos3 + norm3 + color4) geometry
 * into static GPU VBOs once during surface creation for fast first-frame rendering.
 */
object MeshBuilder {
  const val FLOATS_PER_LIT_VERTEX = 10
  const val LIT_STRIDE_BYTES = FLOATS_PER_LIT_VERTEX * 4

  const val FLOATS_PER_UNLIT_VERTEX = 7
  const val UNLIT_STRIDE_BYTES = FLOATS_PER_UNLIT_VERTEX * 4

  fun buildIslandTerrain(map: IslandMap, gridRes: Int = 36): GlMesh {
    val half = 128f
    val step = (half * 2f) / gridRes
    val side = gridRes + 1

    // Precompute height & color grid once instead of sampling 5x per triangle vertex
    val heights = FloatArray(side * side)
    val colors = FloatArray(side * side * 4)
    val normals = FloatArray(side * side * 3)

    for (gz in 0..gridRes) {
      val z = -half + gz * step
      for (gx in 0..gridRes) {
        val x = -half + gx * step
        val gi = gz * side + gx
        val y = map.heightAt(x, z)
        heights[gi] = y
        val c = map.terrainColorAt(x, z, y)
        val ci = gi * 4
        colors[ci] = c[0]
        colors[ci + 1] = c[1]
        colors[ci + 2] = c[2]
        colors[ci + 3] = c[3]
      }
    }

    for (gz in 0..gridRes) {
      val zPrev = (gz - 1).coerceAtLeast(0)
      val zNext = (gz + 1).coerceAtMost(gridRes)
      for (gx in 0..gridRes) {
        val xPrev = (gx - 1).coerceAtLeast(0)
        val xNext = (gx + 1).coerceAtMost(gridRes)
        val hL = heights[gz * side + xPrev]
        val hR = heights[gz * side + xNext]
        val hD = heights[zPrev * side + gx]
        val hU = heights[zNext * side + gx]
        val nx = hL - hR
        val ny = 2f * step
        val nz = hD - hU
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        val ni = (gz * side + gx) * 3
        normals[ni] = nx / len
        normals[ni + 1] = ny / len
        normals[ni + 2] = nz / len
      }
    }

    val out = FloatArray(gridRes * gridRes * 6 * FLOATS_PER_LIT_VERTEX)
    var idx = 0

    fun pushGridVertex(gx: Int, gz: Int) {
      val gi = gz * side + gx
      val ni = gi * 3
      val ci = gi * 4
      out[idx++] = -half + gx * step
      out[idx++] = heights[gi]
      out[idx++] = -half + gz * step
      out[idx++] = normals[ni]
      out[idx++] = normals[ni + 1]
      out[idx++] = normals[ni + 2]
      out[idx++] = colors[ci]
      out[idx++] = colors[ci + 1]
      out[idx++] = colors[ci + 2]
      out[idx++] = colors[ci + 3]
    }

    for (gz in 0 until gridRes) {
      for (gx in 0 until gridRes) {
        pushGridVertex(gx, gz)
        pushGridVertex(gx, gz + 1)
        pushGridVertex(gx + 1, gz + 1)
        pushGridVertex(gx, gz)
        pushGridVertex(gx + 1, gz + 1)
        pushGridVertex(gx + 1, gz)
      }
    }

    return uploadVbo(out, idx / FLOATS_PER_LIT_VERTEX, LIT_STRIDE_BYTES)
  }

  /**
   * Builds all static island obstacles (buildings with roofs, containers, crates, boulders, walls, trees)
   * into a single static GPU VBO for single-draw-call rendering.
   */
  fun buildStaticObstacles(map: IslandMap): GlMesh {
    val data = FloatArrayList(65536)

    for (o in map.obstacles) {
      if (o.kind == ObstacleKind.TREE_TRUNK) continue
      val w = o.halfW * 2f
      val d = o.halfD * 2f
      val h = o.yMax - o.yMin
      val cy = (o.yMin + o.yMax) * 0.5f

      when (o.kind) {
        ObstacleKind.BUILDING -> {
          appendBox(data, o.cx, cy, o.cz, w, h, d, o.color)
          appendBox(data, o.cx, o.yMax + 0.25f, o.cz, w + 0.6f, 0.5f, d + 0.6f, o.accentColor)
          val bandColor = floatArrayOf(0.18f, 0.26f, 0.34f, 1f)
          appendBox(data, o.cx, o.yMin + h * 0.66f, o.cz, w + 0.08f, 0.55f, d + 0.08f, bandColor)
          appendBox(data, o.cx, o.yMin + 1.35f, o.cz + o.halfD + 0.04f, 1.5f, 2.3f, 0.12f, floatArrayOf(0.14f, 0.16f, 0.20f, 1f))
        }
        ObstacleKind.CONTAINER -> {
          appendBox(data, o.cx, cy, o.cz, w, h, d, o.color)
          val trim = floatArrayOf(o.color[0] * 0.72f, o.color[1] * 0.72f, o.color[2] * 0.72f, 1f)
          appendBox(data, o.cx, o.yMax - 0.18f, o.cz, w + 0.08f, 0.36f, d + 0.08f, trim)
          appendBox(data, o.cx, o.yMin + 0.18f, o.cz, w + 0.08f, 0.36f, d + 0.08f, trim)
        }
        ObstacleKind.ROCK -> {
          appendBox(data, o.cx, cy, o.cz, w, h * 0.8f, d, o.color)
          appendBox(data, o.cx + 0.15f, o.yMax - h * 0.25f, o.cz - 0.1f, w * 0.72f, h * 0.45f, d * 0.72f, o.accentColor)
        }
        else -> {
          appendBox(data, o.cx, cy, o.cz, w, h, d, o.color)
          if (o.kind == ObstacleKind.CRATE) {
            appendBox(data, o.cx, o.yMax + 0.05f, o.cz, w + 0.08f, 0.16f, d + 0.08f, floatArrayOf(0.42f, 0.28f, 0.14f, 1f))
          }
        }
      }
    }

    for (t in map.trees) {
      val trunkCol = floatArrayOf(0.46f, 0.30f, 0.16f, 1f)
      appendBox(data, t.x, t.y + t.height * 0.45f, t.z, 0.56f, t.height * 0.9f, 0.56f, trunkCol)
      if (t.isPalm) {
        val frondA = floatArrayOf(0.22f, 0.62f, 0.22f, 1f)
        val frondB = floatArrayOf(0.16f, 0.52f, 0.18f, 1f)
        val crownY = t.y + t.height * 0.9f
        for (i in 0 until 5) {
          val ang = (t.rotationDeg + i * 72f) * (PI / 180.0)
          val fx = t.x + cos(ang).toFloat() * 1.45f
          val fz = t.z + sin(ang).toFloat() * 1.45f
          val fCol = if (i % 2 == 0) frondA else frondB
          appendBox(data, fx, crownY - 0.15f, fz, 2.2f, 0.28f, 1.0f, fCol)
        }
        appendBox(data, t.x, crownY + 0.25f, t.z, 1.2f, 0.55f, 1.2f, frondA)
      } else {
        val pineA = floatArrayOf(0.14f, 0.42f, 0.18f, 1f)
        val pineB = floatArrayOf(0.18f, 0.50f, 0.22f, 1f)
        appendBox(data, t.x, t.y + t.height * 0.55f, t.z, 3.2f, 1.6f, 3.2f, pineA)
        appendBox(data, t.x, t.y + t.height * 0.78f, t.z, 2.2f, 1.5f, 2.2f, pineB)
        appendBox(data, t.x, t.y + t.height * 0.96f, t.z, 1.15f, 1.2f, 1.15f, pineA)
      }
    }

    return uploadVbo(data.toArray(), data.size / FLOATS_PER_LIT_VERTEX, LIT_STRIDE_BYTES)
  }

  /** Unit cube centered at origin with crisp per-face normals. */
  fun buildUnitCube(): GlMesh {
    val data = FloatArrayList(360)
    appendBox(data, 0f, 0f, 0f, 1f, 1f, 1f, floatArrayOf(1f, 1f, 1f, 1f))
    return uploadVbo(data.toArray(), data.size / FLOATS_PER_LIT_VERTEX, LIT_STRIDE_BYTES)
  }

  /** Open-ended ocean plane at y = 0. */
  fun buildOcean(): GlMesh {
    val r = 340f
    val c = floatArrayOf(0.05f, 0.44f, 0.62f, 0.88f)
    val verts = floatArrayOf(
      -r, 0f, -r, 0f, 1f, 0f, c[0], c[1], c[2], c[3],
      -r, 0f, r, 0f, 1f, 0f, c[0], c[1], c[2], c[3],
      r, 0f, r, 0f, 1f, 0f, c[0], c[1], c[2], c[3],
      -r, 0f, -r, 0f, 1f, 0f, c[0], c[1], c[2], c[3],
      r, 0f, r, 0f, 1f, 0f, c[0], c[1], c[2], c[3],
      r, 0f, -r, 0f, 1f, 0f, c[0], c[1], c[2], c[3],
    )
    return uploadVbo(verts, 6, LIT_STRIDE_BYTES)
  }

  /** Sunset-to-cerulean tropical sky dome (unlit vertex color). */
  fun buildSkyDome(radius: Float = 290f, rings: Int = 7, sectors: Int = 14): GlMesh {
    val data = FloatArrayList(rings * sectors * 6 * FLOATS_PER_UNLIT_VERTEX)
    for (r in 0 until rings) {
      val v0 = r.toFloat() / rings
      val v1 = (r + 1).toFloat() / rings
      val phi0 = (v0 * PI * 0.52).toFloat()
      val phi1 = (v1 * PI * 0.52).toFloat()
      for (s in 0 until sectors) {
        val theta0 = (s.toFloat() / sectors * PI * 2.0).toFloat()
        val theta1 = ((s + 1).toFloat() / sectors * PI * 2.0).toFloat()

        val p00 = spherePoint(radius, phi0, theta0)
        val p01 = spherePoint(radius, phi0, theta1)
        val p10 = spherePoint(radius, phi1, theta0)
        val p11 = spherePoint(radius, phi1, theta1)

        val c0 = skyColor(v0)
        val c1 = skyColor(v1)

        pushUnlit(data, p00, c0)
        pushUnlit(data, p10, c1)
        pushUnlit(data, p11, c1)

        pushUnlit(data, p00, c0)
        pushUnlit(data, p11, c1)
        pushUnlit(data, p01, c0)
      }
    }
    return uploadVbo(data.toArray(), data.size / FLOATS_PER_UNLIT_VERTEX, UNLIT_STRIDE_BYTES)
  }

  /** Open cylinder wall of unit radius & unit height (y: 0..1) for the Safe Zone storm curtain. */
  fun buildCylinderWall(segments: Int = 32): GlMesh {
    val data = FloatArrayList(segments * 6 * FLOATS_PER_UNLIT_VERTEX)
    val cBot = floatArrayOf(0.05f, 0.85f, 1.0f, 0.48f)
    val cTop = floatArrayOf(0.08f, 0.42f, 0.98f, 0.08f)
    for (i in 0 until segments) {
      val a0 = (i.toFloat() / segments * PI * 2.0).toFloat()
      val a1 = ((i + 1).toFloat() / segments * PI * 2.0).toFloat()
      val x0 = cos(a0); val z0 = sin(a0)
      val x1 = cos(a1); val z1 = sin(a1)

      pushUnlit(data, floatArrayOf(x0, 0f, z0), cBot)
      pushUnlit(data, floatArrayOf(x1, 0f, z1), cBot)
      pushUnlit(data, floatArrayOf(x1, 1f, z1), cTop)

      pushUnlit(data, floatArrayOf(x0, 0f, z0), cBot)
      pushUnlit(data, floatArrayOf(x1, 1f, z1), cTop)
      pushUnlit(data, floatArrayOf(x0, 1f, z0), cTop)
    }
    return uploadVbo(data.toArray(), data.size / FLOATS_PER_UNLIT_VERTEX, UNLIT_STRIDE_BYTES)
  }

  /** Flat filled circle disc on XZ plane (unit radius) for contact shadows & loot ground halos. */
  fun buildDisc(segments: Int = 14): GlMesh {
    val data = FloatArrayList(segments * 3 * FLOATS_PER_UNLIT_VERTEX)
    val c = floatArrayOf(1f, 1f, 1f, 1f)
    for (i in 0 until segments) {
      val a0 = (i.toFloat() / segments * PI * 2.0).toFloat()
      val a1 = ((i + 1).toFloat() / segments * PI * 2.0).toFloat()
      pushUnlit(data, floatArrayOf(0f, 0f, 0f), c)
      pushUnlit(data, floatArrayOf(cos(a1), 0f, sin(a1)), c)
      pushUnlit(data, floatArrayOf(cos(a0), 0f, sin(a0)), c)
    }
    return uploadVbo(data.toArray(), data.size / FLOATS_PER_UNLIT_VERTEX, UNLIT_STRIDE_BYTES)
  }

  private fun spherePoint(r: Float, phi: Float, theta: Float): FloatArray {
    val y = sin(phi) * r
    val ringR = cos(phi) * r
    return floatArrayOf(cos(theta) * ringR, y, sin(theta) * ringR)
  }

  private fun skyColor(v: Float): FloatArray {
    return if (v < 0.25f) {
      val t = v / 0.25f
      floatArrayOf(
        lerp(0.96f, 0.56f, t),
        lerp(0.76f, 0.80f, t),
        lerp(0.58f, 0.94f, t),
        1f,
      )
    } else {
      val t = ((v - 0.25f) / 0.75f).coerceIn(0f, 1f)
      floatArrayOf(
        lerp(0.56f, 0.14f, t),
        lerp(0.80f, 0.42f, t),
        lerp(0.94f, 0.82f, t),
        1f,
      )
    }
  }

  private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

  private fun pushUnlit(data: FloatArrayList, p: FloatArray, c: FloatArray) {
    data.add(p[0]); data.add(p[1]); data.add(p[2])
    data.add(c[0]); data.add(c[1]); data.add(c[2]); data.add(c[3])
  }

  private fun appendBox(
    data: FloatArrayList,
    cx: Float,
    cy: Float,
    cz: Float,
    w: Float,
    h: Float,
    d: Float,
    color: FloatArray,
  ) {
    val hw = w * 0.5f
    val hh = h * 0.5f
    val hd = d * 0.5f
    val x0 = cx - hw; val x1 = cx + hw
    val y0 = cy - hh; val y1 = cy + hh
    val z0 = cz - hd; val z1 = cz + hd

    fun quad(
      ax: Float, ay: Float, az: Float,
      bx: Float, by: Float, bz: Float,
      cxp: Float, cyp: Float, czp: Float,
      dx: Float, dy: Float, dz: Float,
      nx: Float, ny: Float, nz: Float,
    ) {
      fun v(px: Float, py: Float, pz: Float) {
        data.add(px); data.add(py); data.add(pz)
        data.add(nx); data.add(ny); data.add(nz)
        data.add(color[0]); data.add(color[1]); data.add(color[2]); data.add(color[3])
      }
      v(ax, ay, az); v(bx, by, bz); v(cxp, cyp, czp)
      v(ax, ay, az); v(cxp, cyp, czp); v(dx, dy, dz)
    }

    quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f)
    quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f)
    quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f)
    quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f)
    quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f)
    quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f)
  }

  private fun uploadVbo(arr: FloatArray, vertexCount: Int, strideBytes: Int): GlMesh {
    val byteCount = arr.size * 4
    val fb = ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fb.put(arr, 0, arr.size)
    fb.position(0)

    val ids = IntArray(1)
    GLES20.glGenBuffers(1, ids, 0)
    val vboId = ids[0]
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, byteCount, fb, GLES20.GL_STATIC_DRAW)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

    return GlMesh(vboId, vertexCount, strideBytes)
  }

  private class FloatArrayList(initialCapacity: Int) {
    private var buf = FloatArray(initialCapacity)
    var size = 0
      private set

    fun add(v: Float) {
      if (size >= buf.size) {
        buf = buf.copyOf(buf.size * 2)
      }
      buf[size++] = v
    }

    fun toArray(): FloatArray = buf.copyOf(size)
  }
}
