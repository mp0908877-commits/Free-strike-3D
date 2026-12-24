package com.example.game.engine

import com.example.game.audio.SoundEngine
import com.example.game.data.StatsStore
import com.example.game.model.CareerStats
import com.example.game.model.Combatant
import com.example.game.model.DamagePopup
import com.example.game.model.GamePhase
import com.example.game.model.GlooWall
import com.example.game.model.GunfirePing
import com.example.game.model.HudSnapshot
import com.example.game.model.HudWeaponSnapshot
import com.example.game.model.KillFeedEntry
import com.example.game.model.LootItem
import com.example.game.model.LootKind
import com.example.game.model.MatchResultStats
import com.example.game.model.MinimapSnapshot
import com.example.game.model.MuzzleFlash
import com.example.game.model.OperatorSkin
import com.example.game.model.Particle
import com.example.game.model.SafeZoneState
import com.example.game.model.Tracer
import com.example.game.model.WeaponSlot
import com.example.game.model.WeaponType
import com.example.game.world.IslandMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Core real-time 3D Battle Royale simulation engine.
 * Synchronized safely with [lock] between OpenGL render thread ticks and Compose touch inputs.
 */
class GameEngine(
  private val statsStore: StatsStore,
  private val soundEngine: SoundEngine,
  private val onHapticLight: () -> Unit,
  private val onHapticHeavy: () -> Unit,
) {
  val map = IslandMap()
  val lock = Any()

  private val _hudState = MutableStateFlow(HudSnapshot(careerStats = statsStore.load(), isMuted = soundEngine.isMuted))
  val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

  private val botNames = listOf(
    "ViperX", "NovaZero", "Kairo", "Raze99", "ShadowFox", "Blitz", "Aegis", "Specter",
    "FrostByte", "Orion", "Cobra", "Kestrel", "GhostOne", "Pulse", "Talon", "Zenith",
    "Drift", "Striker", "Raven",
  )

  private val botOutfits = listOf(
    floatArrayOf(0.84f, 0.22f, 0.24f, 1f),
    floatArrayOf(0.18f, 0.42f, 0.78f, 1f),
    floatArrayOf(0.28f, 0.56f, 0.26f, 1f),
    floatArrayOf(0.76f, 0.56f, 0.14f, 1f),
    floatArrayOf(0.46f, 0.24f, 0.64f, 1f),
    floatArrayOf(0.20f, 0.58f, 0.62f, 1f),
  )

  @Volatile
  var phase: GamePhase = GamePhase.LOBBY
    private set

  var careerStats: CareerStats = statsStore.load()
    private set

  lateinit var player: Combatant
    private set
  val combatants = mutableListOf<Combatant>()
  val lootItems = mutableListOf<LootItem>()
  val glooWalls = mutableListOf<GlooWall>()
  val tracers = mutableListOf<Tracer>()
  val particles = mutableListOf<Particle>()
  val muzzleFlashes = mutableListOf<MuzzleFlash>()
  val pings = mutableListOf<GunfirePing>()
  val killFeed = mutableListOf<KillFeedEntry>()
  val damagePopups = mutableListOf<DamagePopup>()
  val zone = SafeZoneState()

  // Live input state (written from UI thread)
  @Volatile var moveInputX: Float = 0f
  @Volatile var moveInputY: Float = 0f
  @Volatile var isFiringInput: Boolean = false
  @Volatile var isAds: Boolean = false

  // Camera world state (read by renderer)
  @Volatile var camX: Float = 0f
  @Volatile var camY: Float = 18f
  @Volatile var camZ: Float = 36f
  @Volatile var camLookX: Float = 0f
  @Volatile var camLookY: Float = 3f
  @Volatile var camLookZ: Float = 0f
  @Volatile var worldTime: Float = 0f

  // Player inventory & combat telemetry
  private val weaponSlots = mutableListOf<WeaponSlot>()
  private var activeSlotIdx = 0
  private var glooCount = 3
  private var medkitCount = 2
  private var isReloading = false
  private var reloadTimer = 0f
  private var isHealing = false
  private var healTimer = 0f
  private var semiAutoLocked = false

  private var hitMarkerTimer = 0f
  private var hitMarkerHeadshot = false
  private var damageFlashTimer = 0f
  private var hurtAngleRad: Float? = null
  private var hurtAngleTimer = 0f
  private var pickupBanner: String? = null
  private var pickupBannerTimer = 0f
  private var matchElapsedSec = 0f
  private var shotsFired = 0
  private var shotsHit = 0
  private var headshotKills = 0
  private var stormTickAccum = 0f
  private var enemyAimAlert = false

  private var nextGlooId = 1
  private var nextKillId = 1
  private var nextPopupId = 1
  private var hudEmitAccum = 0f
  private var matchResult: MatchResultStats? = null
  private val rng = Random(System.currentTimeMillis())

  // Smooth camera projection output updated by GameRenderer
  private val screenProjections = mutableMapOf<Int, Pair<Float, Float>>()

  init {
    resetMatch(startInLobby = true)
  }

  fun selectSkin(skin: OperatorSkin) {
    synchronized(lock) {
      careerStats = statsStore.setSkin(skin)
      if (::player.isInitialized) {
        val c = player.shirtColor
        c[0] = skin.primaryColor[0]
        c[1] = skin.primaryColor[1]
        c[2] = skin.primaryColor[2]
        c[3] = 1f
      }
      emitHudSnapshot()
    }
  }

  fun toggleMute() {
    synchronized(lock) {
      val nextMuted = !soundEngine.isMuted
      soundEngine.isMuted = nextMuted
      careerStats = statsStore.setMuted(nextMuted)
      emitHudSnapshot()
    }
  }

  fun startMatch() {
    synchronized(lock) {
      resetMatch(startInLobby = false)
      phase = GamePhase.PARACHUTE
      emitHudSnapshot()
    }
  }

  fun returnToLobby() {
    synchronized(lock) {
      isFiringInput = false
      isAds = false
      moveInputX = 0f
      moveInputY = 0f
      resetMatch(startInLobby = true)
      phase = GamePhase.LOBBY
      emitHudSnapshot()
    }
  }

  fun togglePause() {
    synchronized(lock) {
      when (phase) {
        GamePhase.PLAYING, GamePhase.PARACHUTE -> {
          phase = GamePhase.PAUSED
          isFiringInput = false
          emitHudSnapshot()
        }
        GamePhase.PAUSED -> {
          phase = if (player.parachuting) GamePhase.PARACHUTE else GamePhase.PLAYING
          emitHudSnapshot()
        }
        else -> Unit
      }
    }
  }

  fun applyLookDelta(dxPx: Float, dyPx: Float) {
    synchronized(lock) {
      if (phase != GamePhase.PLAYING && phase != GamePhase.PARACHUTE) return
      val sens = if (isAds && currentWeapon().hasScope) 0.0018f else if (isAds) 0.0032f else 0.0046f
      player.yawRad += dxPx * sens
      player.pitchRad = (player.pitchRad - dyPx * sens * 0.85f).coerceIn(-0.88f, 0.72f)
    }
  }

  fun setFiring(active: Boolean) {
    synchronized(lock) {
      isFiringInput = active
      if (!active) semiAutoLocked = false
    }
  }

  fun toggleAds() {
    synchronized(lock) {
      if (phase != GamePhase.PLAYING) return
      isAds = !isAds
      if (isAds) {
        isHealing = false
        healTimer = 0f
      }
      emitHudSnapshot()
    }
  }

  fun triggerJump() {
    synchronized(lock) {
      if (phase != GamePhase.PLAYING) return
      if (player.onGround) {
        player.vy = 7.4f
        player.onGround = false
        player.crouching = false
      }
    }
  }

  fun toggleCrouch() {
    synchronized(lock) {
      if (phase != GamePhase.PLAYING) return
      player.crouching = !player.crouching
      emitHudSnapshot()
    }
  }

  fun triggerReload() {
    synchronized(lock) {
      if (phase != GamePhase.PLAYING) return
      val slot = weaponSlots.getOrNull(activeSlotIdx) ?: return
      if (isReloading || slot.magAmmo >= slot.type.magSize || slot.reserveAmmo <= 0) return
      isReloading = true
      reloadTimer = slot.type.reloadTime
      isHealing = false
      healTimer = 0f
      soundEngine.playReload()
      emitHudSnapshot()
    }
  }

  fun switchWeapon(slotIndex: Int) {
    synchronized(lock) {
      if (slotIndex !in weaponSlots.indices || slotIndex == activeSlotIdx) return
      activeSlotIdx = slotIndex
      player.equippedWeapon = weaponSlots[slotIndex].type
      isReloading = false
      reloadTimer = 0f
      isAds = false
      soundEngine.playReload()
      emitHudSnapshot()
    }
  }

  fun deployGlooWall() {
    synchronized(lock) {
      if (phase != GamePhase.PLAYING || glooCount <= 0) return
      glooCount--
      val dist = 3.4f
      val gx = player.x + sin(player.yawRad) * dist
      val gz = player.z - cos(player.yawRad) * dist
      val gy = map.heightAt(gx, gz) - 0.1f
      glooWalls.add(
        GlooWall(
          id = nextGlooId++,
          cx = gx,
          cz = gz,
          yBase = gy,
          yawRad = player.yawRad,
        )
      )
      soundEngine.playGloo()
      onHapticLight()
      spawnBurst(gx, gy + 1.3f, gz, floatArrayOf(0.18f, 0.85f, 1f, 1f), 10)
      showPickup("GLOO WALL DEPLOYED")
      emitHudSnapshot()
    }
  }

  fun useMedkit() {
    synchronized(lock) {
      if (phase != GamePhase.PLAYING || medkitCount <= 0 || isHealing || player.hp >= player.maxHp) return
      isHealing = true
      healTimer = 2.4f
      isAds = false
      isReloading = false
      reloadTimer = 0f
      soundEngine.playHeal()
      emitHudSnapshot()
    }
  }

  fun updatePopupScreenProjection(id: Int, sx: Float, sy: Float) {
    synchronized(lock) {
      screenProjections[id] = Pair(sx, sy)
    }
  }

  private fun currentWeapon(): WeaponType = weaponSlots.getOrNull(activeSlotIdx)?.type ?: WeaponType.AR

  private fun resetMatch(startInLobby: Boolean) {
    combatants.clear()
    lootItems.clear()
    glooWalls.clear()
    tracers.clear()
    particles.clear()
    muzzleFlashes.clear()
    pings.clear()
    killFeed.clear()
    damagePopups.clear()
    screenProjections.clear()

    weaponSlots.clear()
    weaponSlots.add(WeaponSlot(WeaponType.AR))
    weaponSlots.add(WeaponSlot(WeaponType.SHOTGUN))
    activeSlotIdx = 0
    glooCount = 3
    medkitCount = 2
    isReloading = false
    reloadTimer = 0f
    isHealing = false
    healTimer = 0f
    isAds = false
    isFiringInput = false
    semiAutoLocked = false
    hitMarkerTimer = 0f
    damageFlashTimer = 0f
    hurtAngleTimer = 0f
    pickupBanner = null
    pickupBannerTimer = 0f
    matchElapsedSec = 0f
    shotsFired = 0
    shotsHit = 0
    headshotKills = 0
    stormTickAccum = 0f
    matchResult = null

    val skin = careerStats.selectedSkin
    val spawnX = 0f
    val spawnZ = 22f
    val groundY = map.heightAt(spawnX, spawnZ)
    player = Combatant(
      id = 0,
      name = "YOU",
      isPlayer = true,
      x = spawnX,
      y = if (startInLobby) groundY else groundY + 42f,
      z = spawnZ,
      yawRad = 0f,
      pitchRad = if (startInLobby) 0f else -0.42f,
      shirtColor = skin.primaryColor.copyOf(),
      pantsColor = floatArrayOf(0.14f, 0.16f, 0.22f, 1f),
      helmetColor = floatArrayOf(0.18f, 0.20f, 0.26f, 1f),
      hp = 100f,
      maxHp = 100f,
      armor = 50f,
      maxArmor = 100f,
      parachuting = !startInLobby,
      onGround = startInLobby,
      equippedWeapon = WeaponType.AR,
    )
    combatants.add(player)

    // Spawn 19 tactical AI opponents evenly around the island
    val botWeapons = listOf(WeaponType.AR, WeaponType.SMG, WeaponType.SHOTGUN, WeaponType.SNIPER)
    for (i in 0 until 19) {
      val angle = (i.toFloat() / 19f) * PI.toFloat() * 2f + rng.nextFloat() * 0.25f
      val dist = 34f + rng.nextFloat() * 58f
      var bx = cos(angle) * dist
      var bz = sin(angle) * dist
      if (map.isInsideAnyObstacle(bx, bz, 1.5f)) {
        val fixed = map.resolvePosition(bx, bz, map.heightAt(bx, bz), 1.8f, emptyList())
        bx = fixed.first; bz = fixed.second
      }
      val by = map.heightAt(bx, bz)
      val outfit = botOutfits[i % botOutfits.size]
      val startHigh = !startInLobby && i % 2 == 0
      combatants.add(
        Combatant(
          id = i + 1,
          name = botNames[i],
          isPlayer = false,
          x = bx,
          y = if (startHigh) by + 26f + rng.nextFloat() * 18f else by,
          z = bz,
          yawRad = rng.nextFloat() * PI.toFloat() * 2f,
          shirtColor = outfit.copyOf(),
          pantsColor = floatArrayOf(0.18f, 0.20f, 0.22f, 1f),
          helmetColor = floatArrayOf(0.22f, 0.24f, 0.28f, 1f),
          hp = 88f + rng.nextFloat() * 24f,
          maxHp = 110f,
          armor = if (rng.nextFloat() > 0.5f) 35f else 0f,
          parachuting = startHigh,
          onGround = !startHigh,
          equippedWeapon = botWeapons[i % botWeapons.size],
          aiTargetX = (rng.nextFloat() - 0.5f) * 60f,
          aiTargetZ = (rng.nextFloat() - 0.5f) * 60f,
          aiTimer = 1f + rng.nextFloat() * 3f,
          aiSkill = 0.34f + rng.nextFloat() * 0.42f,
        )
      )
    }

    // Clone island loot spawns
    for (item in map.initialLootSpawns) {
      lootItems.add(item.copy(collected = false))
    }

    // Initialize shrinking Safe Zone with randomized inner ring
    val tAngle = rng.nextFloat() * PI.toFloat() * 2f
    val tDist = 10f + rng.nextFloat() * 24f
    zone.centerX = 0f
    zone.centerZ = 0f
    zone.radius = 112f
    zone.targetCenterX = cos(tAngle) * tDist
    zone.targetCenterZ = sin(tAngle) * tDist
    zone.targetRadius = 66f
    zone.phase = 1
    zone.isShrinking = false
    zone.timer = 16f
    zone.damagePerSec = 2.5f
  }

  /** Called once per GL frame with clamped elapsed seconds. */
  fun step(rawDt: Float) {
    val dt = rawDt.coerceIn(0.001f, 0.05f)
    synchronized(lock) {
      worldTime += dt

      if (phase == GamePhase.LOBBY) {
        updateLobbyCamera()
        return
      }
      if (phase == GamePhase.PAUSED || phase == GamePhase.VICTORY || phase == GamePhase.ELIMINATED) {
        updateVisualEffects(dt)
        return
      }

      matchElapsedSec += dt
      updateSafeZone(dt)
      updatePlayer(dt)
      updateBots(dt)
      updateLoot(dt)
      updateGlooWalls(dt)
      updateVisualEffects(dt)
      updateThirdPersonCamera()

      // Check victory / defeat conditions
      val aliveList = combatants.filter { it.alive }
      if (!player.alive) {
        finishMatch(isVictory = false, rank = aliveList.size + 1)
      } else if (aliveList.size == 1 && aliveList[0].isPlayer) {
        finishMatch(isVictory = true, rank = 1)
      }

      hudEmitAccum += dt
      if (hudEmitAccum >= 0.05f) {
        hudEmitAccum = 0f
        emitHudSnapshot()
      }
    }
  }

  private fun updateLobbyCamera() {
    val orbit = worldTime * 0.14f
    camX = sin(orbit) * 44f
    camZ = cos(orbit) * 44f
    camY = 22f + sin(orbit * 1.4f) * 2.5f
    camLookX = 0f
    camLookY = 5.5f
    camLookZ = -4f
  }

  private fun updatePlayer(dt: Float) {
    val mx = moveInputX
    val my = moveInputY
    val inputMag = hypot(mx, my).coerceAtMost(1f)
    val fwdX = sin(player.yawRad)
    val fwdZ = -cos(player.yawRad)
    val rightX = cos(player.yawRad)
    val rightZ = sin(player.yawRad)

    if (player.parachuting) {
      val glideSpeed = 13.5f
      val wx = fwdX * (-my) + rightX * mx
      val wz = fwdZ * (-my) + rightZ * mx
      player.x += (wx * glideSpeed + fwdX * 3.8f) * dt
      player.z += (wz * glideSpeed + fwdZ * 3.8f) * dt
      player.y -= 9.5f * dt
      val ground = map.heightAt(player.x, player.z)
      if (player.y <= ground) {
        player.y = ground
        player.parachuting = false
        player.onGround = true
        player.pitchRad = -0.05f
        phase = GamePhase.PLAYING
        showPickup("TOUCHDOWN! LOOT & SURVIVE")
        onHapticLight()
        emitHudSnapshot()
      }
      // Keep inside island coast
      val dist = hypot(player.x, player.z)
      if (dist > map.playableRadius - 6f) {
        val s = (map.playableRadius - 6f) / dist
        player.x *= s; player.z *= s
      }
      return
    }

    // Ground combat movement
    val isSprinting = inputMag > 0.78f && !isAds && !player.crouching && !isHealing
    val speed = when {
      isHealing -> 2.1f
      player.crouching -> 4.1f
      isAds -> 4.6f
      isSprinting -> 8.6f
      else -> 6.6f
    }

    var dx = (fwdX * (-my) + rightX * mx) * speed * dt
    var dz = (fwdZ * (-my) + rightZ * mx) * speed * dt
    val resolved = map.resolvePosition(player.x + dx, player.z + dz, player.y, player.bodyRadius(), glooWalls)
    player.x = resolved.first
    player.z = resolved.second
    player.moveSpeedNorm = inputMag
    if (inputMag > 0.08f) {
      player.movePhase += dt * (if (isSprinting) 14f else 10f)
    }

    // Vertical gravity & ground snap
    val groundY = map.heightAt(player.x, player.z)
    if (!player.onGround || player.y > groundY + 0.05f) {
      player.vy -= 19.5f * dt
      player.y += player.vy * dt
      if (player.y <= groundY) {
        player.y = groundY
        player.vy = 0f
        player.onGround = true
      }
    } else {
      player.y = groundY
    }

    // Reload progress
    if (isReloading) {
      reloadTimer -= dt
      if (reloadTimer <= 0f) {
        isReloading = false
        val slot = weaponSlots.getOrNull(activeSlotIdx)
        if (slot != null) {
          val needed = slot.type.magSize - slot.magAmmo
          val load = minOf(needed, slot.reserveAmmo)
          slot.magAmmo += load
          slot.reserveAmmo -= load
        }
      }
    }

    // Medkit healing progress
    if (isHealing) {
      healTimer -= dt
      if (healTimer <= 0f) {
        isHealing = false
        if (medkitCount > 0) {
          medkitCount--
          player.hp = (player.hp + 62f).coerceAtMost(player.maxHp)
          showPickup("+62 HP RESTORED")
          onHapticLight()
        }
      }
    }

    // Subtle mobile aim-assist magnetism when crosshair sweeps near an enemy
    if (isFiringInput || isAds) {
      applySubtleAimAssist(dt)
    }

    // Firing cooldown & trigger
    if (player.shootCooldown > 0f) player.shootCooldown -= dt
    if (isFiringInput && !isReloading && player.shootCooldown <= 0f) {
      val slot = weaponSlots.getOrNull(activeSlotIdx)
      if (slot != null) {
        if (slot.magAmmo <= 0) {
          triggerReload()
        } else if (slot.type.isAuto || !semiAutoLocked) {
          fireWeapon(player, slot)
          if (!slot.type.isAuto) semiAutoLocked = true
        }
      }
    }

    // Decay feedback timers
    if (hitMarkerTimer > 0f) hitMarkerTimer -= dt
    if (damageFlashTimer > 0f) damageFlashTimer -= dt
    if (hurtAngleTimer > 0f) hurtAngleTimer -= dt
    if (pickupBannerTimer > 0f) {
      pickupBannerTimer -= dt
      if (pickupBannerTimer <= 0f) pickupBanner = null
    }
    if (player.hitFlashTimer > 0f) player.hitFlashTimer -= dt

    // Storm damage outside safe zone
    stormTickAccum += dt
    if (stormTickAccum >= 0.5f) {
      stormTickAccum = 0f
      for (c in combatants) {
        if (!c.alive || c.parachuting) continue
        val d = hypot(c.x - zone.centerX, c.z - zone.centerZ)
        if (d > zone.radius) {
          applyDamage(c, zone.damagePerSec * 0.5f, attacker = null, weaponCode = "STORM", isHeadshot = false)
        }
      }
    }
  }

  private fun applySubtleAimAssist(dt: Float) {
    val lookX = sin(player.yawRad) * cos(player.pitchRad)
    val lookY = sin(player.pitchRad)
    val lookZ = -cos(player.yawRad) * cos(player.pitchRad)
    val ox = player.x
    val oy = player.y + player.eyeHeight()
    val oz = player.z

    var bestDot = 0.985f // ~10 degree cone
    var bestTarget: Combatant? = null
    for (bot in combatants) {
      if (!bot.alive || bot.isPlayer) continue
      val tx = bot.x - ox
      val ty = (bot.y + 1.25f) - oy
      val tz = bot.z - oz
      val dist = sqrt(tx * tx + ty * ty + tz * tz)
      if (dist > 95f || dist < 1.5f) continue
      val dot = (tx * lookX + ty * lookY + tz * lookZ) / dist
      if (dot > bestDot) {
        bestDot = dot
        bestTarget = bot
      }
    }
    val target = bestTarget ?: return
    val desiredYaw = atan2(target.x - ox, -(target.z - oz))
    val yawDiff = normalizeAngle(desiredYaw - player.yawRad)
    player.yawRad += yawDiff * (3.2f * dt).coerceAtMost(0.35f)
  }

  private fun fireWeapon(shooter: Combatant, slot: WeaponSlot) {
    val w = slot.type
    slot.magAmmo--
    shooter.shootCooldown = w.fireInterval
    isHealing = false
    healTimer = 0f
    shotsFired++

    val yaw = shooter.yawRad
    val pitch = shooter.pitchRad
    val muzzleX = shooter.x + sin(yaw) * 0.85f + cos(yaw) * 0.24f
    val muzzleY = shooter.y + shooter.eyeHeight() - 0.12f
    val muzzleZ = shooter.z - cos(yaw) * 0.85f + sin(yaw) * 0.24f

    muzzleFlashes.add(MuzzleFlash(muzzleX, muzzleY, muzzleZ, yaw, life = 0.065f, size = if (w == WeaponType.SHOTGUN) 0.55f else 0.36f))
    pings.add(GunfirePing(shooter.x, shooter.z, life = 2.6f))
    soundEngine.playShot(w, 1f)
    onHapticLight()

    val spreadRad = Math.toRadians((if (isAds) w.adsSpreadDeg else w.spreadDeg).toDouble()).toFloat()
    var hitAny = false
    var hitHeadAny = false

    repeat(w.pellets) {
      val sYaw = yaw + (rng.nextFloat() * 2f - 1f) * spreadRad
      val sPitch = pitch + (rng.nextFloat() * 2f - 1f) * spreadRad * 0.8f
      val dx = sin(sYaw) * cos(sPitch)
      val dy = sin(sPitch)
      val dz = -cos(sYaw) * cos(sPitch)

      val rayOriginX = camX
      val rayOriginY = camY
      val rayOriginZ = camZ
      val worldHit = map.raycastWorld(rayOriginX, rayOriginY, rayOriginZ, dx, dy, dz, w.range, glooWalls)
      var hitDist = worldHit.distance
      var hitBot: Combatant? = null
      var isHead = false

      for (bot in combatants) {
        if (!bot.alive || bot.id == shooter.id) continue
        val test = rayHitCombatant(rayOriginX, rayOriginY, rayOriginZ, dx, dy, dz, bot, hitDist)
        if (test != null) {
          hitDist = test.first
          hitBot = bot
          isHead = test.second
        }
      }

      val endX = rayOriginX + dx * hitDist
      val endY = rayOriginY + dy * hitDist
      val endZ = rayOriginZ + dz * hitDist
      val tracerColor = if (isHead) floatArrayOf(1f, 0.85f, 0.25f, 0.95f) else floatArrayOf(1f, 0.94f, 0.65f, 0.9f)
      tracers.add(Tracer(muzzleX, muzzleY, muzzleZ, endX, endY, endZ, life = 0.085f, maxLife = 0.085f, color = tracerColor))

      if (hitBot != null) {
        hitAny = true
        if (isHead) hitHeadAny = true
        val dmg = w.damage * (if (isHead) w.headshotMult else 1f)
        applyDamage(hitBot, dmg, shooter, w.code, isHead)
        damagePopups.add(
          DamagePopup(
            id = nextPopupId++,
            worldX = hitBot.x,
            worldY = hitBot.y + (if (isHead) 2.1f else 1.35f),
            worldZ = hitBot.z,
            amount = dmg.toInt(),
            isHeadshot = isHead,
          )
        )
        spawnBurst(endX, endY, endZ, if (isHead) floatArrayOf(1f, 0.82f, 0.16f, 1f) else floatArrayOf(1f, 0.35f, 0.22f, 1f), 6)
      } else if (worldHit.glooWallId != -1) {
        damageGlooWall(worldHit.glooWallId, w.damage * 1.1f)
        spawnBurst(endX, endY, endZ, floatArrayOf(0.28f, 0.88f, 1f, 1f), 5)
      } else if (hitDist < w.range) {
        spawnBurst(endX, endY, endZ, floatArrayOf(0.95f, 0.85f, 0.62f, 1f), 4)
      }
    }

    if (hitAny) {
      shotsHit++
      hitMarkerTimer = 0.20f
      hitMarkerHeadshot = hitHeadAny
      soundEngine.playHit(hitHeadAny)
    }

    // Crisp upward recoil kick
    shooter.pitchRad = (shooter.pitchRad + Math.toRadians(w.recoilPitchDeg.toDouble()).toFloat()).coerceIn(-0.88f, 0.72f)
    if (slot.magAmmo <= 0) {
      triggerReload()
    }
  }

  private fun updateBots(dt: Float) {
    enemyAimAlert = false
    val aliveBots = combatants.filter { it.alive && !it.isPlayer }
    for (bot in aliveBots) {
      if (bot.hitFlashTimer > 0f) bot.hitFlashTimer -= dt
      if (bot.healthBarTimer > 0f) bot.healthBarTimer -= dt
      if (bot.shootCooldown > 0f) bot.shootCooldown -= dt

      if (bot.parachuting) {
        bot.y -= 8.8f * dt
        val ground = map.heightAt(bot.x, bot.z)
        if (bot.y <= ground) {
          bot.y = ground
          bot.parachuting = false
          bot.onGround = true
        }
        continue
      }

      // Find nearest visible enemy (player or another bot)
      var nearestEnemy: Combatant? = null
      var bestDist = 56f
      for (other in combatants) {
        if (!other.alive || other.id == bot.id || other.parachuting) continue
        val d = hypot(other.x - bot.x, other.z - bot.z)
        if (d < bestDist) {
          val los = hasLineOfSight(bot, other)
          if (los) {
            bestDist = d
            nearestEnemy = other
          }
        }
      }

      bot.aiTimer -= dt
      val distToZone = hypot(bot.x - zone.centerX, bot.z - zone.centerZ)
      val outsideSafe = distToZone > zone.radius * 0.86f

      if (outsideSafe) {
        bot.aiTargetX = zone.targetCenterX + (rng.nextFloat() - 0.5f) * 18f
        bot.aiTargetZ = zone.targetCenterZ + (rng.nextFloat() - 0.5f) * 18f
      } else if (nearestEnemy != null) {
        val toEnemyYaw = atan2(nearestEnemy.x - bot.x, -(nearestEnemy.z - bot.z))
        bot.yawRad = toEnemyYaw
        if (nearestEnemy.isPlayer && bestDist < 48f) {
          enemyAimAlert = true
        }

        // Strafe left/right while fighting
        if (bot.aiTimer <= 0f) {
          bot.aiStrafeDir = if (rng.nextBoolean()) 1f else -1f
          bot.aiTimer = 1.2f + rng.nextFloat() * 1.6f
        }
        val moveSpeed = 3.9f
        val strafeX = cos(bot.yawRad) * bot.aiStrafeDir
        val strafeZ = sin(bot.yawRad) * bot.aiStrafeDir
        val approach = if (bestDist > 24f) 0.55f else if (bestDist < 10f) -0.4f else 0f
        val stepX = (strafeX + sin(bot.yawRad) * approach) * moveSpeed * dt
        val stepZ = (strafeZ - cos(bot.yawRad) * approach) * moveSpeed * dt
        val resolved = map.resolvePosition(bot.x + stepX, bot.z + stepZ, bot.y, bot.bodyRadius(), glooWalls)
        bot.x = resolved.first; bot.z = resolved.second
        bot.y = map.heightAt(bot.x, bot.z)
        bot.movePhase += dt * 9f
        bot.moveSpeedNorm = 0.7f

        // Bot shoots with realistic burst pacing and fair accuracy
        if (bot.shootCooldown <= 0f && bestDist < 52f) {
          botFire(bot, nearestEnemy, bestDist)
        }
        continue
      } else if (bot.aiTimer <= 0f) {
        val r = rng.nextFloat() * zone.radius * 0.78f
        val a = rng.nextFloat() * PI.toFloat() * 2f
        bot.aiTargetX = zone.centerX + cos(a) * r
        bot.aiTargetZ = zone.centerZ + sin(a) * r
        bot.aiTimer = 3.5f + rng.nextFloat() * 4.5f
      }

      // Roam toward aiTarget
      val vx = bot.aiTargetX - bot.x
      val vz = bot.aiTargetZ - bot.z
      val d = hypot(vx, vz)
      if (d > 2f) {
        val moveSpeed = if (outsideSafe) 5.8f else 4.3f
        bot.yawRad = atan2(vx, -vz)
        val nx = bot.x + (vx / d) * moveSpeed * dt
        val nz = bot.z + (vz / d) * moveSpeed * dt
        val resolved = map.resolvePosition(nx, nz, bot.y, bot.bodyRadius(), glooWalls)
        bot.x = resolved.first; bot.z = resolved.second
        bot.y = map.heightAt(bot.x, bot.z)
        bot.movePhase += dt * 8.5f
        bot.moveSpeedNorm = 0.75f
      } else {
        bot.moveSpeedNorm = 0f
      }
    }
  }

  private fun botFire(bot: Combatant, target: Combatant, dist: Float) {
    val w = bot.equippedWeapon
    bot.shootCooldown = (w.fireInterval * (if (target.isPlayer) 2.4f else 1.7f)).coerceAtLeast(0.32f)
    val mx = bot.x + sin(bot.yawRad) * 0.8f
    val my = bot.y + 1.45f
    val mz = bot.z - cos(bot.yawRad) * 0.8f

    muzzleFlashes.add(MuzzleFlash(mx, my, mz, bot.yawRad, life = 0.06f, size = 0.34f))
    pings.add(GunfirePing(bot.x, bot.z, life = 2.4f))

    val distToPlayer = hypot(bot.x - player.x, bot.z - player.z)
    if (distToPlayer < 75f) {
      soundEngine.playShot(w, (1f - distToPlayer / 78f).coerceIn(0.14f, 0.72f))
    }

    val tx = target.x + (rng.nextFloat() - 0.5f) * (1.8f + dist * 0.06f)
    val ty = target.y + 1.15f + (rng.nextFloat() - 0.5f) * 0.7f
    val tz = target.z + (rng.nextFloat() - 0.5f) * (1.8f + dist * 0.06f)
    val dx = tx - mx; val dy = ty - my; val dz = tz - mz
    val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
    val ndx = dx / len; val ndy = dy / len; val ndz = dz / len

    val worldHit = map.raycastWorld(mx, my, mz, ndx, ndy, ndz, dist + 2f, glooWalls)
    val endX = mx + ndx * worldHit.distance
    val endY = my + ndy * worldHit.distance
    val endZ = mz + ndz * worldHit.distance
    tracers.add(Tracer(mx, my, mz, endX, endY, endZ, life = 0.09f, maxLife = 0.09f, color = floatArrayOf(1f, 0.52f, 0.25f, 0.88f)))

    if (worldHit.glooWallId != -1) {
      damageGlooWall(worldHit.glooWallId, w.damage * 0.65f)
      spawnBurst(endX, endY, endZ, floatArrayOf(0.28f, 0.88f, 1f, 1f), 4)
      return
    }

    if (worldHit.distance >= dist - 0.85f) {
      val accuracyRoll = rng.nextFloat()
      val hitChance = (bot.aiSkill * (if (target.isPlayer) 0.52f else 0.74f) * (1f - dist / 80f)).coerceIn(0.18f, 0.68f)
      if (accuracyRoll < hitChance) {
        val dmg = w.damage * (if (target.isPlayer) 0.34f else 0.72f)
        applyDamage(target, dmg, bot, w.code, isHeadshot = false)
      }
    }
  }

  private fun applyDamage(
    victim: Combatant,
    rawAmount: Float,
    attacker: Combatant?,
    weaponCode: String,
    isHeadshot: Boolean,
  ) {
    if (!victim.alive) return
    var remaining = rawAmount
    if (victim.armor > 0f && !isHeadshot && weaponCode != "STORM") {
      val absorbed = minOf(victim.armor, remaining * 0.52f)
      victim.armor -= absorbed
      remaining -= absorbed
    }
    victim.hp = (victim.hp - remaining).coerceAtLeast(0f)
    victim.hitFlashTimer = 0.14f
    victim.healthBarTimer = 3.2f
    attacker?.let { it.damageDealt += rawAmount }

    if (victim.isPlayer) {
      damageFlashTimer = 0.38f
      soundEngine.playHurt()
      onHapticHeavy()
      if (attacker != null) {
        val angleToAttacker = atan2(attacker.x - player.x, -(attacker.z - player.z))
        hurtAngleRad = normalizeAngle(angleToAttacker - player.yawRad)
        hurtAngleTimer = 0.85f
      }
    }

    if (victim.hp <= 0f) {
      victim.alive = false
      spawnBurst(victim.x, victim.y + 1.1f, victim.z, victim.shirtColor, 14)
      attacker?.let { it.kills++ }
      if (attacker?.isPlayer == true) {
        if (isHeadshot) headshotKills++
        soundEngine.playKill()
        onHapticHeavy()
      }
      killFeed.add(
        0,
        KillFeedEntry(
          id = nextKillId++,
          killer = attacker?.name ?: "SAFE ZONE",
          victim = victim.name,
          weaponCode = weaponCode,
          isPlayerInvolved = victim.isPlayer || attacker?.isPlayer == true,
          isHeadshot = isHeadshot,
        )
      )
      if (killFeed.size > 4) killFeed.removeAt(killFeed.lastIndex)
    }
  }

  private fun damageGlooWall(id: Int, amount: Float) {
    val g = glooWalls.firstOrNull { it.id == id } ?: return
    g.hp -= amount
    if (g.hp <= 0f) {
      spawnBurst(g.cx, g.yBase + 1.3f, g.cz, floatArrayOf(0.4f, 0.9f, 1f, 1f), 14)
      glooWalls.remove(g)
    }
  }

  private fun updateLoot(dt: Float) {
    for (item in lootItems) {
      if (item.collected) continue
      item.bobPhase += dt * 3.1f
      if (!player.parachuting && hypot(item.x - player.x, item.z - player.z) < 2.25f) {
        collectLoot(item)
      }
    }
  }

  private fun collectLoot(item: LootItem) {
    item.collected = true
    soundEngine.playLoot()
    onHapticLight()
    when (item.kind) {
      LootKind.AR -> equipOrRefillWeapon(WeaponType.AR)
      LootKind.SMG -> equipOrRefillWeapon(WeaponType.SMG)
      LootKind.SHOTGUN -> equipOrRefillWeapon(WeaponType.SHOTGUN)
      LootKind.SNIPER -> equipOrRefillWeapon(WeaponType.SNIPER)
      LootKind.MEDKIT -> {
        medkitCount = (medkitCount + 1).coerceAtMost(6)
        showPickup("+1 MEDKIT")
      }
      LootKind.GLOO_WALL -> {
        glooCount = (glooCount + 2).coerceAtMost(8)
        showPickup("+2 GLOO WALLS")
      }
      LootKind.ARMOR -> {
        player.armor = player.maxArmor
        showPickup("VEST REPAIRED 100%")
      }
      LootKind.AMMO -> {
        weaponSlots.forEach { it.reserveAmmo += (it.type.magSize * 2) }
        showPickup("+AMMO PACK")
      }
    }
    emitHudSnapshot()
  }

  private fun equipOrRefillWeapon(type: WeaponType) {
    val existing = weaponSlots.firstOrNull { it.type == type }
    if (existing != null) {
      existing.reserveAmmo += type.magSize * 2
      showPickup("${type.displayName} AMMO +${type.magSize * 2}")
    } else {
      val replaceIdx = if (weaponSlots.size < 2) {
        weaponSlots.add(WeaponSlot(type))
        weaponSlots.lastIndex
      } else {
        if (activeSlotIdx == 0) 1 else 0
      }
      weaponSlots[replaceIdx] = WeaponSlot(type)
      activeSlotIdx = replaceIdx
      player.equippedWeapon = type
      showPickup("EQUIPPED ${type.displayName}")
    }
  }

  private fun updateSafeZone(dt: Float) {
    zone.timer -= dt
    if (!zone.isShrinking) {
      if (zone.timer <= 0f) {
        zone.isShrinking = true
        zone.timer = 18f
      }
    } else {
      val shrinkSpeed = 1f / (zone.timer.coerceAtLeast(1f) + 0.01f)
      val alpha = (shrinkSpeed * dt).coerceIn(0f, 1f)
      zone.centerX += (zone.targetCenterX - zone.centerX) * alpha
      zone.centerZ += (zone.targetCenterZ - zone.centerZ) * alpha
      zone.radius += (zone.targetRadius - zone.radius) * alpha
      if (zone.timer <= 0f) {
        zone.phase++
        zone.isShrinking = false
        zone.timer = 14f
        zone.damagePerSec = 2.5f + zone.phase * 2.2f
        val nextR = (zone.targetRadius * 0.56f).coerceAtLeast(8f)
        val shiftAngle = rng.nextFloat() * PI.toFloat() * 2f
        val shiftDist = (zone.radius - nextR).coerceAtLeast(0f) * 0.35f
        zone.targetCenterX = zone.centerX + cos(shiftAngle) * shiftDist
        zone.targetCenterZ = zone.centerZ + sin(shiftAngle) * shiftDist
        zone.targetRadius = nextR
      }
    }
  }

  private fun updateGlooWalls(dt: Float) {
    val iter = glooWalls.iterator()
    while (iter.hasNext()) {
      val g = iter.next()
      g.lifeRemaining -= dt
      if (g.lifeRemaining <= 0f || g.hp <= 0f) iter.remove()
    }
  }

  private fun updateVisualEffects(dt: Float) {
    tracers.removeAll { it.life -= dt; it.life <= 0f }
    muzzleFlashes.removeAll { it.life -= dt; it.life <= 0f }
    pings.removeAll { it.life -= dt; it.life <= 0f }

    val pIter = particles.iterator()
    while (pIter.hasNext()) {
      val p = pIter.next()
      p.life -= dt
      if (p.life <= 0f) {
        pIter.remove()
        continue
      }
      p.vy -= 12f * dt
      p.x += p.vx * dt
      p.y += p.vy * dt
      p.z += p.vz * dt
    }

    val kfIter = killFeed.iterator()
    var kIdx = 0
    while (kfIter.hasNext()) {
      val entry = kfIter.next()
      val updated = entry.copy(age = entry.age + dt)
      if (updated.age > 5.5f) {
        kfIter.remove()
      } else {
        killFeed[kIdx] = updated
        kIdx++
      }
    }

    val dpIter = damagePopups.iterator()
    while (dpIter.hasNext()) {
      val pop = dpIter.next()
      pop.age += dt
      val proj = screenProjections[pop.id]
      if (proj != null) {
        pop.screenX = proj.first
        pop.screenY = proj.second - (pop.age / pop.maxAge) * 0.09f
      }
      if (pop.age >= pop.maxAge) {
        screenProjections.remove(pop.id)
        dpIter.remove()
      }
    }
  }

  private fun updateThirdPersonCamera() {
    val yaw = player.yawRad
    val pitch = player.pitchRad
    val lookDirX = sin(yaw) * cos(pitch)
    val lookDirY = sin(pitch)
    val lookDirZ = -cos(yaw) * cos(pitch)
    val rightX = cos(yaw)
    val rightZ = sin(yaw)

    val pivotX = player.x
    val pivotY = player.y + player.eyeHeight()
    val pivotZ = player.z

    if (player.parachuting) {
      camX = pivotX - lookDirX * 7.8f
      camY = pivotY + 3.2f - lookDirY * 4.5f
      camZ = pivotZ - lookDirZ * 7.8f
      camLookX = pivotX + lookDirX * 20f
      camLookY = pivotY + lookDirY * 20f - 2f
      camLookZ = pivotZ + lookDirZ * 20f
      return
    }

    val sniperScoped = isAds && currentWeapon().hasScope
    val desiredBack = when {
      sniperScoped -> 0.12f
      isAds -> 1.85f
      else -> 4.35f
    }
    val shoulderRight = when {
      sniperScoped -> 0f
      isAds -> 0.56f
      else -> 0.78f
    }

    val desiredX = pivotX - lookDirX * desiredBack + rightX * shoulderRight
    val desiredY = pivotY - lookDirY * desiredBack + (if (sniperScoped) 0f else 0.36f)
    val desiredZ = pivotZ - lookDirZ * desiredBack + rightZ * shoulderRight

    // Wall collision pull-in so the third-person camera never clips inside buildings
    val toCamX = desiredX - pivotX
    val toCamY = desiredY - pivotY
    val toCamZ = desiredZ - pivotZ
    val toCamDist = sqrt(toCamX * toCamX + toCamY * toCamY + toCamZ * toCamZ).coerceAtLeast(0.01f)
    val ray = map.raycastWorld(pivotX, pivotY, pivotZ, toCamX / toCamDist, toCamY / toCamDist, toCamZ / toCamDist, toCamDist, emptyList())
    val safeDist = (ray.distance - 0.35f).coerceAtLeast(0.25f)
    val fraction = (safeDist / toCamDist).coerceIn(0f, 1f)

    camX = pivotX + toCamX * fraction
    camY = (pivotY + toCamY * fraction).coerceAtLeast(map.heightAt(pivotX + toCamX * fraction, pivotZ + toCamZ * fraction) + 0.5f)
    camZ = pivotZ + toCamZ * fraction

    camLookX = camX + lookDirX * 30f
    camLookY = camY + lookDirY * 30f
    camLookZ = camZ + lookDirZ * 30f
  }

  private fun rayHitCombatant(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    c: Combatant,
    maxDist: Float,
  ): Pair<Float, Boolean>? {
    val tx = c.x - ox
    val ty = (c.y + 0.95f) - oy
    val tz = c.z - oz
    val proj = tx * dx + ty * dy + tz * dz
    if (proj < 0.5f || proj > maxDist) return null
    val hx = ox + dx * proj
    val hy = oy + dy * proj
    val hz = oz + dz * proj
    val radial = hypot(hx - c.x, hz - c.z)
    val bodyTop = c.y + (if (c.crouching) 1.55f else 1.98f)
    if (hy < c.y - 0.1f || hy > bodyTop) return null
    val hitRadius = c.bodyRadius() * 1.25f
    if (radial > hitRadius) return null
    val isHead = hy >= c.y + (if (c.crouching) 1.15f else 1.48f)
    return Pair(proj, isHead)
  }

  private fun hasLineOfSight(a: Combatant, b: Combatant): Boolean {
    val dx = b.x - a.x
    val dy = (b.y + 1.35f) - (a.y + 1.35f)
    val dz = b.z - a.z
    val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
    val hit = map.raycastWorld(a.x, a.y + 1.35f, a.z, dx / dist, dy / dist, dz / dist, dist, glooWalls)
    return hit.distance >= dist - 1.1f
  }

  private fun spawnBurst(x: Float, y: Float, z: Float, color: FloatArray, count: Int) {
    repeat(count) {
      particles.add(
        Particle(
          x = x,
          y = y,
          z = z,
          vx = (rng.nextFloat() - 0.5f) * 6.5f,
          vy = 1.8f + rng.nextFloat() * 4.2f,
          vz = (rng.nextFloat() - 0.5f) * 6.5f,
          life = 0.25f + rng.nextFloat() * 0.25f,
          maxLife = 0.5f,
          size = 0.14f + rng.nextFloat() * 0.12f,
          color = color.copyOf(),
        )
      )
    }
  }

  private fun showPickup(text: String) {
    pickupBanner = text
    pickupBannerTimer = 2.1f
  }

  private fun finishMatch(isVictory: Boolean, rank: Int) {
    isFiringInput = false
    isAds = false
    phase = if (isVictory) GamePhase.VICTORY else GamePhase.ELIMINATED
    val acc = if (shotsFired > 0) ((shotsHit * 100f) / shotsFired).toInt().coerceIn(0, 100) else 0
    val res = MatchResultStats(
      isVictory = isVictory,
      rank = rank,
      totalPlayers = combatants.size,
      kills = player.kills,
      damageDealt = player.damageDealt.toInt(),
      headshots = headshotKills,
      accuracyPct = acc,
      survivalSeconds = matchElapsedSec.toInt(),
    )
    matchResult = res
    careerStats = statsStore.recordMatch(res)
    if (isVictory) soundEngine.playVictory()
    emitHudSnapshot()
  }

  private fun normalizeAngle(a: Float): Float {
    var r = a
    while (r > PI) r -= (2 * PI).toFloat()
    while (r < -PI) r += (2 * PI).toFloat()
    return r
  }

  private fun emitHudSnapshot() {
    val activeType = currentWeapon()
    val inStorm = hypot(player.x - zone.centerX, player.z - zone.centerZ) > zone.radius
    val alt = (player.y - map.heightAt(player.x, player.z)).coerceAtLeast(0f).toInt()
    val reloadDuration = activeType.reloadTime.coerceAtLeast(0.1f)
    val reloadProg = if (isReloading) (1f - (reloadTimer / reloadDuration)).coerceIn(0f, 1f) else 0f
    val healProg = if (isHealing) (1f - (healTimer / 2.4f)).coerceIn(0f, 1f) else 0f

    _hudState.value = HudSnapshot(
      phase = phase,
      hp = player.hp.toInt().coerceIn(0, player.maxHp.toInt()),
      maxHp = player.maxHp.toInt(),
      armor = player.armor.toInt().coerceIn(0, player.maxArmor.toInt()),
      aliveCount = combatants.count { it.alive },
      totalCount = combatants.size,
      kills = player.kills,
      glooWalls = glooCount,
      medkits = medkitCount,
      activeSlotIndex = activeSlotIdx,
      weapons = weaponSlots.mapIndexed { idx, slot ->
        HudWeaponSnapshot(slot.type, slot.magAmmo, slot.reserveAmmo, idx == activeSlotIdx)
      },
      isReloading = isReloading,
      reloadProgress = reloadProg,
      isHealing = isHealing,
      healProgress = healProg,
      isAds = isAds,
      isSniperScoped = isAds && activeType.hasScope,
      isCrouching = player.crouching,
      isSprinting = hypot(moveInputX, moveInputY) > 0.78f && !isAds && !player.crouching && !isHealing,
      inStorm = inStorm,
      zoneIsShrinking = zone.isShrinking,
      zoneTimerSec = zone.timer.toInt().coerceAtLeast(0),
      hitMarkerAlpha = (hitMarkerTimer / 0.20f).coerceIn(0f, 1f),
      hitMarkerHeadshot = hitMarkerHeadshot,
      damageFlashAlpha = (damageFlashTimer / 0.38f).coerceIn(0f, 1f),
      hurtAngleRad = hurtAngleRad,
      hurtAngleAlpha = (hurtAngleTimer / 0.85f).coerceIn(0f, 1f),
      pickupBanner = pickupBanner,
      parachuteAltitude = alt,
      killFeed = killFeed.toList(),
      damagePopups = damagePopups.map { it.copy() },
      minimap = MinimapSnapshot(
        playerX = player.x,
        playerZ = player.z,
        playerYawRad = player.yawRad,
        zoneX = zone.centerX,
        zoneZ = zone.centerZ,
        zoneRadius = zone.radius,
        targetZoneX = zone.targetCenterX,
        targetZoneZ = zone.targetCenterZ,
        targetZoneRadius = zone.targetRadius,
        pings = pings.map { Pair(it.x, it.z) },
        lootDots = lootItems.filter { !it.collected }.take(24).map { Pair(it.x, it.z) },
      ),
      matchResult = matchResult,
      careerStats = careerStats,
      isMuted = soundEngine.isMuted,
      enemyAimAlert = enemyAimAlert,
    )
  }
}
