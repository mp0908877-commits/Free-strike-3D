package com.example.game.render

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.engine.GameEngine
import com.example.game.model.Combatant
import com.example.game.model.GamePhase
import com.example.game.model.LootKind
import com.example.game.model.WeaponType
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-speed OpenGL ES 2.0 third-person battle royale renderer.
 */
class GameRenderer(private val engine: GameEngine) : GLSurfaceView.Renderer {
  private var litProgram = 0
  private var unlitProgram = 0

  // Lit shader handles
  private var lMvp = 0
  private var lModel = 0
  private var lLightDir = 0
  private var lTint = 0
  private var lUseTint = 0
  private var lEmission = 0
  private var lFogColor = 0
  private var lFogDensity = 0
  private var lAlpha = 0
  private var lPos = 0
  private var lNorm = 0
  private var lCol = 0

  // Unlit shader handles
  private var uMvp = 0
  private var uColor = 0
  private var uUseVertCol = 0
  private var uPos = 0
  private var uCol = 0

  private lateinit var terrainMesh: GlMesh
  private lateinit var obstaclesMesh: GlMesh
  private lateinit var oceanMesh: GlMesh
  private lateinit var skyDomeMesh: GlMesh
  private lateinit var cylinderMesh: GlMesh
  private lateinit var cubeMesh: GlMesh
  private lateinit var discMesh: GlMesh

  private val viewMatrix = FloatArray(16)
  private val projMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val modelMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)
  private val projTemp = FloatArray(4)
  private val projOut = FloatArray(4)

  private val sunDir = floatArrayOf(0.55f, 0.72f, 0.42f)
  private val fogColor = floatArrayOf(0.76f, 0.80f, 0.84f)
  private val shadowColor = floatArrayOf(0.05f, 0.08f, 0.12f, 0.38f)
  private val whiteColor = floatArrayOf(1f, 1f, 1f, 1f)
  private val glooColor = floatArrayOf(0.16f, 0.82f, 0.98f, 0.84f)
  private val glooTrimColor = floatArrayOf(0.72f, 0.96f, 1f, 1f)

  private var aspect = 16f / 9f
  private var lastTimeNs = 0L

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glClearColor(0.56f, 0.78f, 0.92f, 1f)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    GLES20.glDisable(GLES20.GL_CULL_FACE)

    litProgram = Shaders.createProgram(Shaders.LIT_VERTEX_SHADER, Shaders.LIT_FRAGMENT_SHADER)
    unlitProgram = Shaders.createProgram(Shaders.UNLIT_VERTEX_SHADER, Shaders.UNLIT_FRAGMENT_SHADER)

    lMvp = GLES20.glGetUniformLocation(litProgram, "uMVPMatrix")
    lModel = GLES20.glGetUniformLocation(litProgram, "uModelMatrix")
    lLightDir = GLES20.glGetUniformLocation(litProgram, "uLightDir")
    lTint = GLES20.glGetUniformLocation(litProgram, "uTint")
    lUseTint = GLES20.glGetUniformLocation(litProgram, "uUseTint")
    lEmission = GLES20.glGetUniformLocation(litProgram, "uEmission")
    lFogColor = GLES20.glGetUniformLocation(litProgram, "uFogColor")
    lFogDensity = GLES20.glGetUniformLocation(litProgram, "uFogDensity")
    lAlpha = GLES20.glGetUniformLocation(litProgram, "uAlpha")
    lPos = GLES20.glGetAttribLocation(litProgram, "aPosition")
    lNorm = GLES20.glGetAttribLocation(litProgram, "aNormal")
    lCol = GLES20.glGetAttribLocation(litProgram, "aColor")

    uMvp = GLES20.glGetUniformLocation(unlitProgram, "uMVPMatrix")
    uColor = GLES20.glGetUniformLocation(unlitProgram, "uColor")
    uUseVertCol = GLES20.glGetUniformLocation(unlitProgram, "uUseVertexColor")
    uPos = GLES20.glGetAttribLocation(unlitProgram, "aPosition")
    uCol = GLES20.glGetAttribLocation(unlitProgram, "aColor")

    terrainMesh = MeshBuilder.buildIslandTerrain(engine.map)
    obstaclesMesh = MeshBuilder.buildStaticObstacles(engine.map)
    oceanMesh = MeshBuilder.buildOcean()
    skyDomeMesh = MeshBuilder.buildSkyDome()
    cylinderMesh = MeshBuilder.buildCylinderWall()
    cubeMesh = MeshBuilder.buildUnitCube()
    discMesh = MeshBuilder.buildDisc()
    lastTimeNs = System.nanoTime()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES20.glViewport(0, 0, width, height)
    aspect = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 3.0f)
  }

  override fun onDrawFrame(gl: GL10?) {
    val nowNs = System.nanoTime()
    val dt = if (lastTimeNs == 0L) 0.016f else (nowNs - lastTimeNs) / 1_000_000_000f
    lastTimeNs = nowNs

    engine.step(dt)

    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    // Dynamic FOV for crisp ADS / Sniper Scope zoom
    val fov = when {
      engine.phase == GamePhase.LOBBY -> 54f
      engine.isAds && engine.player.equippedWeapon.hasScope -> 19f
      engine.isAds -> 44f
      else -> 64f
    }
    Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.25f, 420f)
    Matrix.setLookAtM(
      viewMatrix, 0,
      engine.camX, engine.camY, engine.camZ,
      engine.camLookX, engine.camLookY, engine.camLookZ,
      0f, 1f, 0f,
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    // 1. Sky dome (no depth write)
    GLES20.glDepthMask(false)
    GLES20.glUseProgram(unlitProgram)
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, engine.camX, engine.camY - 24f, engine.camZ)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
    GLES20.glUniform1f(uUseVertCol, 1f)
    drawUnlitMesh(skyDomeMesh)
    GLES20.glDepthMask(true)

    // 2. Lit opaque island terrain & static landmarks
    GLES20.glUseProgram(litProgram)
    GLES20.glUniform3fv(lLightDir, 1, sunDir, 0)
    GLES20.glUniform3fv(lFogColor, 1, fogColor, 0)
    GLES20.glUniform1f(lFogDensity, 0.0046f)
    GLES20.glUniform1f(lAlpha, 1f)
    GLES20.glUniform1f(lUseTint, 0f)
    GLES20.glUniform1f(lEmission, 0f)

    Matrix.setIdentityM(modelMatrix, 0)
    GLES20.glUniformMatrix4fv(lModel, 1, false, modelMatrix, 0)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    GLES20.glUniformMatrix4fv(lMvp, 1, false, mvpMatrix, 0)
    drawLitMesh(terrainMesh)
    drawLitMesh(obstaclesMesh)

    // Sparkling ocean plane
    GLES20.glUniform1f(lAlpha, 0.88f)
    drawLitMesh(oceanMesh)
    GLES20.glUniform1f(lAlpha, 1f)

    synchronized(engine.lock) {
      // 3. Draw dynamic loot crates with pulsing gold beacons
      GLES20.glUniform1f(lUseTint, 1f)
      for (item in engine.lootItems) {
        if (item.collected) continue
        val bob = sin(item.bobPhase) * 0.18f
        val lootColor = when (item.kind) {
          LootKind.AR -> floatArrayOf(0.95f, 0.48f, 0.14f, 1f)
          LootKind.SMG -> floatArrayOf(0.10f, 0.78f, 0.96f, 1f)
          LootKind.SHOTGUN -> floatArrayOf(0.92f, 0.28f, 0.22f, 1f)
          LootKind.SNIPER -> floatArrayOf(0.96f, 0.80f, 0.18f, 1f)
          LootKind.MEDKIT -> floatArrayOf(0.18f, 0.86f, 0.40f, 1f)
          LootKind.GLOO_WALL -> floatArrayOf(0.22f, 0.88f, 1.0f, 1f)
          LootKind.ARMOR -> floatArrayOf(0.32f, 0.62f, 0.98f, 1f)
          LootKind.AMMO -> floatArrayOf(0.98f, 0.78f, 0.26f, 1f)
        }
        drawCube(item.x, item.y + bob, item.z, 0.85f, 0.56f, 0.85f, engine.worldTime * 55f, lootColor, emission = 0.28f)
        drawCube(item.x, item.y + bob + 0.34f, item.z, 0.45f, 0.14f, 0.45f, engine.worldTime * 55f, whiteColor, emission = 0.4f)
      }

      // 4. Draw deployed Gloo Walls (iconic Free Fire icy energy shield cover)
      for (g in engine.glooWalls) {
        if (g.hp <= 0f) continue
        val yawDeg = -Math.toDegrees(g.yawRad.toDouble()).toFloat()
        drawCube(g.cx, g.yBase + g.height * 0.5f, g.cz, g.width, g.height, g.thickness, yawDeg, glooColor, emission = 0.25f)
        drawCube(g.cx, g.yBase + g.height + 0.08f, g.cz, g.width + 0.15f, 0.16f, g.thickness + 0.15f, yawDeg, glooTrimColor, emission = 0.45f)
      }

      // 5. Draw articulated 3D Combatants (Player + 19 AI Bots)
      val hidePlayerForScope = engine.isAds && engine.player.equippedWeapon.hasScope && engine.phase == GamePhase.PLAYING
      for (c in engine.combatants) {
        if (!c.alive) continue
        if (c.isPlayer && hidePlayerForScope) continue
        drawCombatant(c)
      }

      // 6. Particles (hit sparks / gloo shards / elimination puffs)
      for (p in engine.particles) {
        val scale = p.size * (p.life / p.maxLife).coerceIn(0.2f, 1f)
        drawCube(p.x, p.y, p.z, scale, scale, scale, engine.worldTime * 180f, p.color, emission = 0.35f)
      }

      // 7. Translucent Unlit Pass: Contact Shadows, Bullet Tracers, Muzzle Flashes, Safe Zone Wall
      GLES20.glUseProgram(unlitProgram)
      GLES20.glDepthMask(false)
      GLES20.glUniform1f(uUseVertCol, 0f)

      // Ground contact shadows under combatants
      for (c in engine.combatants) {
        if (!c.alive) continue
        val gy = engine.map.heightAt(c.x, c.z) + 0.06f
        val altFade = (1f - (c.y - gy) * 0.05f).coerceIn(0.15f, 1f)
        val sc = floatArrayOf(shadowColor[0], shadowColor[1], shadowColor[2], shadowColor[3] * altFade)
        drawDisc(c.x, gy, c.z, 0.62f * altFade, sc)
      }

      // Glowing loot beacons on ground
      for (item in engine.lootItems) {
        if (item.collected) continue
        val gy = engine.map.heightAt(item.x, item.z) + 0.08f
        val pulse = 0.9f + sin(item.bobPhase * 1.4f) * 0.25f
        drawDisc(item.x, gy, item.z, 0.72f * pulse, floatArrayOf(1f, 0.85f, 0.3f, 0.32f))
      }

      // Bullet tracers (thin glowing oriented beams)
      for (t in engine.tracers) {
        val alpha = (t.life / t.maxLife).coerceIn(0f, 1f)
        val dx = t.x2 - t.x1; val dy = t.y2 - t.y1; val dz = t.z2 - t.z1
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
        val yaw = -Math.toDegrees(atan2(dx.toDouble(), (-dz).toDouble())).toFloat()
        val horiz = hypot(dx, dz).coerceAtLeast(0.001f)
        val pitch = Math.toDegrees(atan2(dy.toDouble(), horiz.toDouble())).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, (t.x1 + t.x2) * 0.5f, (t.y1 + t.y2) * 0.5f, (t.z1 + t.z2) * 0.5f)
        Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitch, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.08f, 0.08f, len)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(uColor, t.color[0], t.color[1], t.color[2], t.color[3] * alpha)
        drawUnlitFromLitCube()
      }

      // Muzzle flashes
      for (mf in engine.muzzleFlashes) {
        val yawDeg = -Math.toDegrees(mf.yawRad.toDouble()).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, mf.x, mf.y, mf.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg + 45f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, mf.size, mf.size, mf.size)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(uColor, 1f, 0.88f, 0.36f, 0.92f)
        drawUnlitFromLitCube()
      }

      // Towering Electric Safe Zone Storm Curtain
      GLES20.glUniform1f(uUseVertCol, 1f)
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, engine.zone.centerX, -2f, engine.zone.centerZ)
      Matrix.scaleM(modelMatrix, 0, engine.zone.radius, 52f, engine.zone.radius)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
      drawUnlitMesh(cylinderMesh)

      // Overhead mini HP bar on recently damaged enemies
      GLES20.glUniform1f(uUseVertCol, 0f)
      for (c in engine.combatants) {
        if (!c.alive || c.isPlayer || c.healthBarTimer <= 0f) continue
        val ratio = (c.hp / c.maxHp).coerceIn(0f, 1f)
        val bx = c.x; val by = c.y + 2.25f; val bz = c.z
        val faceCam = -Math.toDegrees(atan2((engine.camX - bx).toDouble(), (-(engine.camZ - bz)).toDouble())).toFloat()
        // BG bar
        drawBillboardBar(bx, by, bz, faceCam, 1.05f, 0.14f, floatArrayOf(0.08f, 0.10f, 0.14f, 0.85f))
        // Fill bar
        drawBillboardBar(bx, by, bz, faceCam, 1.0f * ratio, 0.09f, floatArrayOf(0.98f, 0.25f, 0.22f, 0.95f))
      }

      GLES20.glDepthMask(true)

      // Project floating damage numbers from 3D world space into normalized screen space
      for (pop in engine.damagePopups) {
        projTemp[0] = pop.worldX
        projTemp[1] = pop.worldY
        projTemp[2] = pop.worldZ
        projTemp[3] = 1f
        Matrix.multiplyMV(projOut, 0, vpMatrix, 0, projTemp, 0)
        if (projOut[3] > 0.1f) {
          val ndcX = projOut[0] / projOut[3]
          val ndcY = projOut[1] / projOut[3]
          if (abs(ndcX) <= 1.05f && abs(ndcY) <= 1.05f) {
            val sx = (ndcX + 1f) * 0.5f
            val sy = (1f - ndcY) * 0.5f
            engine.updatePopupScreenProjection(pop.id, sx, sy)
          }
        }
      }
    }
  }

  private fun drawCombatant(c: Combatant) {
    val yawDeg = -Math.toDegrees(c.yawRad.toDouble()).toFloat()
    val hitWhite = c.hitFlashTimer > 0f
    val torsoCol = if (hitWhite) whiteColor else c.shirtColor
    val legCol = if (hitWhite) whiteColor else c.pantsColor
    val headCol = if (hitWhite) whiteColor else floatArrayOf(0.90f, 0.72f, 0.58f, 1f)
    val helmetCol = if (hitWhite) whiteColor else c.helmetColor
    val emission = if (hitWhite) 0.55f else 0f

    val crouchDrop = if (c.crouching) 0.28f else 0f
    val stride = sin(c.movePhase) * 0.22f * c.moveSpeedNorm

    // Compute rotated character root helper
    val rad = c.yawRad
    val sinY = kotlin.math.sin(rad)
    val cosY = kotlin.math.cos(rad)

    fun part(localX: Float, localY: Float, localZ: Float, w: Float, h: Float, d: Float, color: FloatArray, extraPitch: Float = 0f) {
      val wx = c.x + localX * cosY - localZ * sinY
      val wz = c.z + localX * sinY + localZ * cosY
      drawCube(wx, c.y + localY, wz, w, h, d, yawDeg, color, emission = emission, pitchDeg = extraPitch)
    }

    // Legs (with animated stride swing)
    part(-0.18f, 0.42f - crouchDrop * 0.4f, stride, 0.24f, 0.80f - crouchDrop * 0.4f, 0.26f, legCol)
    part(0.18f, 0.42f - crouchDrop * 0.4f, -stride, 0.24f, 0.80f - crouchDrop * 0.4f, 0.26f, legCol)
    // Boots
    part(-0.18f, 0.08f, stride, 0.26f, 0.16f, 0.34f, floatArrayOf(0.12f, 0.12f, 0.14f, 1f))
    part(0.18f, 0.08f, -stride, 0.26f, 0.16f, 0.34f, floatArrayOf(0.12f, 0.12f, 0.14f, 1f))

    // Torso / Tactical Vest
    part(0f, 1.12f - crouchDrop, 0f, 0.62f, 0.68f, 0.34f, torsoCol)
    // Backpack (classic battle royale silhouette!)
    part(0f, 1.12f - crouchDrop, 0.26f, 0.42f, 0.48f, 0.22f, floatArrayOf(0.24f, 0.26f, 0.22f, 1f))

    // Head + Tactical Helmet + Dark Visor
    part(0f, 1.66f - crouchDrop, 0f, 0.38f, 0.38f, 0.38f, headCol)
    part(0f, 1.76f - crouchDrop, 0.01f, 0.43f, 0.22f, 0.43f, helmetCol)
    part(0f, 1.68f - crouchDrop, -0.19f, 0.30f, 0.10f, 0.06f, floatArrayOf(0.08f, 0.10f, 0.14f, 1f))

    // Arms holding weapon
    part(-0.38f, 1.14f - crouchDrop, -0.14f, 0.18f, 0.50f, 0.18f, torsoCol)
    part(0.38f, 1.14f - crouchDrop, -0.20f, 0.18f, 0.50f, 0.18f, torsoCol)

    // Equipped 3D Weapon model with distinct silhouette
    val w = c.equippedWeapon
    val barrelLen = when (w) {
      WeaponType.SNIPER -> 1.18f
      WeaponType.AR -> 0.88f
      WeaponType.SHOTGUN -> 0.80f
      WeaponType.SMG -> 0.54f
    }
    part(0.34f, 1.12f - crouchDrop, -0.44f - barrelLen * 0.25f, 0.11f, 0.14f, barrelLen, w.bodyColor)
    part(0.34f, 1.04f - crouchDrop, -0.34f, 0.09f, 0.20f, 0.12f, w.accentColor)
    if (w == WeaponType.SNIPER) {
      part(0.34f, 1.24f - crouchDrop, -0.46f, 0.08f, 0.08f, 0.36f, w.accentColor)
    }

    // Parachute canopy during drop phase!
    if (c.parachuting) {
      val canopyCol = if (c.isPlayer) floatArrayOf(1f, 0.42f, 0.10f, 1f) else floatArrayOf(0.92f, 0.92f, 0.96f, 1f)
      val stripeCol = floatArrayOf(0.10f, 0.14f, 0.22f, 1f)
      part(0f, 4.1f, 0f, 3.8f, 0.42f, 2.2f, canopyCol)
      part(-1.55f, 3.85f, 0f, 1.2f, 0.38f, 2.0f, stripeCol)
      part(1.55f, 3.85f, 0f, 1.2f, 0.38f, 2.0f, stripeCol)
      // Suspension lines
      part(-0.75f, 2.75f, 0f, 0.05f, 2.6f, 0.05f, whiteColor)
      part(0.75f, 2.75f, 0f, 0.05f, 2.6f, 0.05f, whiteColor)
    }
  }

  private fun drawCube(
    cx: Float, cy: Float, cz: Float,
    sx: Float, sy: Float, sz: Float,
    yawDeg: Float,
    color: FloatArray,
    emission: Float = 0f,
    pitchDeg: Float = 0f,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, cx, cy, cz)
    if (yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
    if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
    Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

    GLES20.glUniformMatrix4fv(lModel, 1, false, modelMatrix, 0)
    GLES20.glUniformMatrix4fv(lMvp, 1, false, mvpMatrix, 0)
    GLES20.glUniform4fv(lTint, 1, color, 0)
    GLES20.glUniform1f(lUseTint, 1f)
    GLES20.glUniform1f(lEmission, emission)
    drawLitMesh(cubeMesh)
  }

  private fun drawBillboardBar(
    cx: Float, cy: Float, cz: Float,
    yawDeg: Float,
    sx: Float, sy: Float,
    color: FloatArray,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, cx, cy, cz)
    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
    Matrix.scaleM(modelMatrix, 0, sx, sy, 0.02f)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
    GLES20.glUniform4fv(uColor, 1, color, 0)
    drawUnlitFromLitCube()
  }

  private fun drawDisc(cx: Float, cy: Float, cz: Float, radius: Float, color: FloatArray) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, cx, cy, cz)
    Matrix.scaleM(modelMatrix, 0, radius, 1f, radius)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
    GLES20.glUniform4fv(uColor, 1, color, 0)
    drawUnlitMesh(discMesh)
  }

  private fun drawLitMesh(mesh: GlMesh) {
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vboId)
    GLES20.glEnableVertexAttribArray(lPos)
    GLES20.glVertexAttribPointer(lPos, 3, GLES20.GL_FLOAT, false, mesh.strideBytes, 0)

    GLES20.glEnableVertexAttribArray(lNorm)
    GLES20.glVertexAttribPointer(lNorm, 3, GLES20.GL_FLOAT, false, mesh.strideBytes, 12)

    GLES20.glEnableVertexAttribArray(lCol)
    GLES20.glVertexAttribPointer(lCol, 4, GLES20.GL_FLOAT, false, mesh.strideBytes, 24)

    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
  }

  private fun drawUnlitMesh(mesh: GlMesh) {
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vboId)
    GLES20.glEnableVertexAttribArray(uPos)
    GLES20.glVertexAttribPointer(uPos, 3, GLES20.GL_FLOAT, false, mesh.strideBytes, 0)

    GLES20.glEnableVertexAttribArray(uCol)
    GLES20.glVertexAttribPointer(uCol, 4, GLES20.GL_FLOAT, false, mesh.strideBytes, 12)

    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
  }

  private fun drawUnlitFromLitCube() {
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, cubeMesh.vboId)
    GLES20.glEnableVertexAttribArray(uPos)
    GLES20.glVertexAttribPointer(uPos, 3, GLES20.GL_FLOAT, false, cubeMesh.strideBytes, 0)

    GLES20.glEnableVertexAttribArray(uCol)
    GLES20.glVertexAttribPointer(uCol, 4, GLES20.GL_FLOAT, false, cubeMesh.strideBytes, 24)

    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, cubeMesh.vertexCount)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
  }
}
