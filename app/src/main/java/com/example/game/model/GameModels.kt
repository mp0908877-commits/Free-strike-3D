package com.example.game.model

import kotlin.math.abs

enum class GamePhase {
  LOBBY,
  PARACHUTE,
  PLAYING,
  PAUSED,
  VICTORY,
  ELIMINATED,
}

enum class OperatorSkin(
  val id: String,
  val primaryColor: FloatArray,
  val accentColor: FloatArray,
  val hexColor: Long,
  val accentHex: Long,
) {
  BLAZE(
    id = "blaze",
    primaryColor = floatArrayOf(0.95f, 0.38f, 0.10f, 1f),
    accentColor = floatArrayOf(0.14f, 0.16f, 0.22f, 1f),
    hexColor = 0xFFFF6B1A,
    accentHex = 0xFFFFD166,
  ),
  COBALT(
    id = "cobalt",
    primaryColor = floatArrayOf(0.10f, 0.56f, 0.92f, 1f),
    accentColor = floatArrayOf(0.85f, 0.92f, 1.0f, 1f),
    hexColor = 0xFF0EA5E9,
    accentHex = 0xFF7DD3FC,
  ),
  VIPER(
    id = "viper",
    primaryColor = floatArrayOf(0.16f, 0.68f, 0.34f, 1f),
    accentColor = floatArrayOf(0.92f, 0.80f, 0.18f, 1f),
    hexColor = 0xFF22C55E,
    accentHex = 0xFFFACC15,
  ),
  GHOST(
    id = "ghost",
    primaryColor = floatArrayOf(0.88f, 0.90f, 0.94f, 1f),
    accentColor = floatArrayOf(0.92f, 0.22f, 0.26f, 1f),
    hexColor = 0xFFE2E8F0,
    accentHex = 0xFFFF3B30,
  );

  companion object {
    fun fromId(id: String): OperatorSkin = entries.firstOrNull { it.id == id } ?: BLAZE
  }
}

enum class WeaponType(
  val code: String,
  val displayName: String,
  val damage: Float,
  val headshotMult: Float,
  val fireInterval: Float,
  val magSize: Int,
  val reloadTime: Float,
  val range: Float,
  val spreadDeg: Float,
  val adsSpreadDeg: Float,
  val pellets: Int,
  val recoilPitchDeg: Float,
  val isAuto: Boolean,
  val hasScope: Boolean,
  val bodyColor: FloatArray,
  val accentColor: FloatArray,
  val defaultReserve: Int,
) {
  AR(
    code = "AK-47X",
    displayName = "AK-47X",
    damage = 28f,
    headshotMult = 2.15f,
    fireInterval = 0.135f,
    magSize = 30,
    reloadTime = 1.65f,
    range = 150f,
    spreadDeg = 2.1f,
    adsSpreadDeg = 0.65f,
    pellets = 1,
    recoilPitchDeg = 0.52f,
    isAuto = true,
    hasScope = false,
    bodyColor = floatArrayOf(0.20f, 0.21f, 0.24f, 1f),
    accentColor = floatArrayOf(0.62f, 0.36f, 0.16f, 1f),
    defaultReserve = 120,
  ),
  SMG(
    code = "MP-90",
    displayName = "MP-90",
    damage = 19f,
    headshotMult = 1.9f,
    fireInterval = 0.082f,
    magSize = 36,
    reloadTime = 1.35f,
    range = 85f,
    spreadDeg = 3.0f,
    adsSpreadDeg = 1.15f,
    pellets = 1,
    recoilPitchDeg = 0.34f,
    isAuto = true,
    hasScope = false,
    bodyColor = floatArrayOf(0.16f, 0.19f, 0.24f, 1f),
    accentColor = floatArrayOf(0.05f, 0.72f, 0.88f, 1f),
    defaultReserve = 150,
  ),
  SHOTGUN(
    code = "M1887X",
    displayName = "M1887X",
    damage = 18f,
    headshotMult = 1.65f,
    fireInterval = 0.68f,
    magSize = 6,
    reloadTime = 1.85f,
    range = 34f,
    spreadDeg = 6.4f,
    adsSpreadDeg = 4.2f,
    pellets = 6,
    recoilPitchDeg = 2.4f,
    isAuto = false,
    hasScope = false,
    bodyColor = floatArrayOf(0.26f, 0.24f, 0.22f, 1f),
    accentColor = floatArrayOf(0.95f, 0.45f, 0.12f, 1f),
    defaultReserve = 30,
  ),
  SNIPER(
    code = "AWM-Z",
    displayName = "AWM-Z",
    damage = 88f,
    headshotMult = 2.6f,
    fireInterval = 1.15f,
    magSize = 5,
    reloadTime = 2.1f,
    range = 220f,
    spreadDeg = 2.8f,
    adsSpreadDeg = 0.08f,
    pellets = 1,
    recoilPitchDeg = 2.8f,
    isAuto = false,
    hasScope = true,
    bodyColor = floatArrayOf(0.18f, 0.30f, 0.22f, 1f),
    accentColor = floatArrayOf(0.92f, 0.76f, 0.18f, 1f),
    defaultReserve = 25,
  ),
}

enum class LootKind {
  AR,
  SMG,
  SHOTGUN,
  SNIPER,
  MEDKIT,
  GLOO_WALL,
  ARMOR,
  AMMO,
}

data class WeaponSlot(
  val type: WeaponType,
  var magAmmo: Int = type.magSize,
  var reserveAmmo: Int = type.defaultReserve,
)

enum class ObstacleKind {
  BUILDING,
  CONTAINER,
  WALL,
  CRATE,
  ROCK,
  TREE_TRUNK,
  WATCHTOWER_POST,
}

/**
 * Axis-aligned 3D obstacle box used for both physics collision, raycasting, and rendering.
 * Base rests at [yMin], top at [yMax].
 */
data class Obstacle(
  val id: Int,
  val kind: ObstacleKind,
  val cx: Float,
  val cz: Float,
  val halfW: Float,
  val halfD: Float,
  val yMin: Float,
  val yMax: Float,
  val color: FloatArray,
  val accentColor: FloatArray = floatArrayOf(0.3f, 0.32f, 0.36f, 1f),
  val blocksBullets: Boolean = true,
  val showOnMinimap: Boolean = true,
) {
  fun containsXZ(x: Float, z: Float, margin: Float = 0f): Boolean {
    return abs(x - cx) < halfW + margin && abs(z - cz) < halfD + margin
  }
}

data class TreeProp(
  val x: Float,
  val y: Float,
  val z: Float,
  val height: Float,
  val isPalm: Boolean,
  val rotationDeg: Float,
)

data class GlooWall(
  val id: Int,
  val cx: Float,
  val cz: Float,
  val yBase: Float,
  val yawRad: Float,
  var hp: Float = 260f,
  val maxHp: Float = 260f,
  val width: Float = 4.2f,
  val height: Float = 2.65f,
  val thickness: Float = 0.45f,
  var lifeRemaining: Float = 24f,
)

data class LootItem(
  val id: Int,
  val kind: LootKind,
  val x: Float,
  val y: Float,
  val z: Float,
  var collected: Boolean = false,
  var bobPhase: Float = 0f,
)

data class Tracer(
  val x1: Float,
  val y1: Float,
  val z1: Float,
  val x2: Float,
  val y2: Float,
  val z2: Float,
  var life: Float,
  val maxLife: Float,
  val color: FloatArray,
)

data class Particle(
  var x: Float,
  var y: Float,
  var z: Float,
  var vx: Float,
  var vy: Float,
  var vz: Float,
  var life: Float,
  val maxLife: Float,
  val size: Float,
  val color: FloatArray,
)

data class MuzzleFlash(
  val x: Float,
  val y: Float,
  val z: Float,
  val yawRad: Float,
  var life: Float,
  val size: Float,
)

data class GunfirePing(
  val x: Float,
  val z: Float,
  var life: Float,
)

class Combatant(
  val id: Int,
  val name: String,
  val isPlayer: Boolean,
  var x: Float,
  var y: Float,
  var z: Float,
  var yawRad: Float,
  var pitchRad: Float = 0f,
  val shirtColor: FloatArray,
  val pantsColor: FloatArray,
  val helmetColor: FloatArray,
  var hp: Float = 100f,
  var maxHp: Float = 100f,
  var armor: Float = 0f,
  var maxArmor: Float = 100f,
  var alive: Boolean = true,
  var parachuting: Boolean = false,
  var crouching: Boolean = false,
  var onGround: Boolean = true,
  var vy: Float = 0f,
  var movePhase: Float = 0f,
  var moveSpeedNorm: Float = 0f,
  var equippedWeapon: WeaponType = WeaponType.AR,
  var hitFlashTimer: Float = 0f,
  var healthBarTimer: Float = 0f,
  var shootCooldown: Float = 0f,
  // AI fields
  var aiTargetX: Float = 0f,
  var aiTargetZ: Float = 0f,
  var aiStrafeDir: Float = 1f,
  var aiTimer: Float = 0f,
  var aiTargetId: Int = -1,
  var aiEngageTimer: Float = 0f,
  var aiSkill: Float = 0.5f,
  var aiBurstRemaining: Int = 0,
  var kills: Int = 0,
  var damageDealt: Float = 0f,
) {
  fun eyeHeight(): Float = if (crouching) 1.25f else 1.62f
  fun headHeight(): Float = if (crouching) 1.42f else 1.78f
  fun bodyRadius(): Float = 0.44f
}

data class SafeZoneState(
  var centerX: Float = 0f,
  var centerZ: Float = 0f,
  var radius: Float = 112f,
  var targetCenterX: Float = 0f,
  var targetCenterZ: Float = 0f,
  var targetRadius: Float = 72f,
  var phase: Int = 1,
  var isShrinking: Boolean = false,
  var timer: Float = 18f,
  var damagePerSec: Float = 2.5f,
)

data class KillFeedEntry(
  val id: Int,
  val killer: String,
  val victim: String,
  val weaponCode: String,
  val isPlayerInvolved: Boolean,
  val isHeadshot: Boolean,
  val age: Float = 0f,
)

data class DamagePopup(
  val id: Int,
  val worldX: Float,
  val worldY: Float,
  val worldZ: Float,
  val amount: Int,
  val isHeadshot: Boolean,
  var screenX: Float = -1f,
  var screenY: Float = -1f,
  var age: Float = 0f,
  val maxAge: Float = 0.72f,
)

data class HudWeaponSnapshot(
  val type: WeaponType,
  val magAmmo: Int,
  val reserveAmmo: Int,
  val isSelected: Boolean,
)

data class MinimapSnapshot(
  val playerX: Float,
  val playerZ: Float,
  val playerYawRad: Float,
  val zoneX: Float,
  val zoneZ: Float,
  val zoneRadius: Float,
  val targetZoneX: Float,
  val targetZoneZ: Float,
  val targetZoneRadius: Float,
  val pings: List<Pair<Float, Float>>,
  val lootDots: List<Pair<Float, Float>>,
)

data class MatchResultStats(
  val isVictory: Boolean,
  val rank: Int,
  val totalPlayers: Int,
  val kills: Int,
  val damageDealt: Int,
  val headshots: Int,
  val accuracyPct: Int,
  val survivalSeconds: Int,
)

data class CareerStats(
  val matchesPlayed: Int = 0,
  val wins: Int = 0,
  val totalElims: Int = 0,
  val bestRank: Int = 0,
  val selectedSkin: OperatorSkin = OperatorSkin.BLAZE,
  val isMuted: Boolean = false,
)

data class HudSnapshot(
  val phase: GamePhase = GamePhase.LOBBY,
  val hp: Int = 100,
  val maxHp: Int = 100,
  val armor: Int = 50,
  val aliveCount: Int = 20,
  val totalCount: Int = 20,
  val kills: Int = 0,
  val glooWalls: Int = 3,
  val medkits: Int = 2,
  val activeSlotIndex: Int = 0,
  val weapons: List<HudWeaponSnapshot> = emptyList(),
  val isReloading: Boolean = false,
  val reloadProgress: Float = 0f,
  val isHealing: Boolean = false,
  val healProgress: Float = 0f,
  val isAds: Boolean = false,
  val isSniperScoped: Boolean = false,
  val isCrouching: Boolean = false,
  val isSprinting: Boolean = false,
  val inStorm: Boolean = false,
  val zoneIsShrinking: Boolean = false,
  val zoneTimerSec: Int = 18,
  val hitMarkerAlpha: Float = 0f,
  val hitMarkerHeadshot: Boolean = false,
  val damageFlashAlpha: Float = 0f,
  val hurtAngleRad: Float? = null,
  val hurtAngleAlpha: Float = 0f,
  val pickupBanner: String? = null,
  val parachuteAltitude: Int = 0,
  val killFeed: List<KillFeedEntry> = emptyList(),
  val damagePopups: List<DamagePopup> = emptyList(),
  val minimap: MinimapSnapshot = MinimapSnapshot(0f, 0f, 0f, 0f, 0f, 112f, 0f, 0f, 72f, emptyList(), emptyList()),
  val matchResult: MatchResultStats? = null,
  val careerStats: CareerStats = CareerStats(),
  val isMuted: Boolean = false,
  val enemyAimAlert: Boolean = false,
)
