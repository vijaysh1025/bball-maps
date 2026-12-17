package dev.bballmaps.domain.model

enum class TargetKind { TEAM, PLAYER }

/** What a season shot chart is about: a team or a player. */
data class ChartTarget(
    val kind: TargetKind,
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
    val colorHex: String?,
)

fun Team.toChartTarget() = ChartTarget(TargetKind.TEAM, id, displayName, "Team shot chart", logoUrl, colorHex)

fun Player.toChartTarget() = ChartTarget(
    TargetKind.PLAYER, id, fullName,
    listOfNotNull(team?.abbreviation, position, jersey?.let { "#$it" }).joinToString(" · "),
    headshotUrl, team?.colorHex,
)

enum class ShotZone(val label: String) {
    RESTRICTED_AREA("Restricted area"),
    PAINT("Paint (non-RA)"),
    MIDRANGE("Midrange"),
    LEFT_CORNER_3("Left corner 3"),
    RIGHT_CORNER_3("Right corner 3"),
    ABOVE_BREAK_3("Above the break 3"),
    BACKCOURT("Backcourt"),
    /** A zone the server added after this app was built. */
    UNKNOWN("Other"),
}

enum class ChartView { DOTS, ZONES }

/**
 * The filters on a season chart. [period] 5 means any overtime. On a team chart, [playerId] narrows
 * it to one of the team's players ([playerName] is the chip's label). [assisted] true keeps assisted
 * shots, false unassisted ones.
 */
data class ChartFilter(
    val made: Boolean? = null,
    val period: Int? = null,
    val lastNGames: Int? = null,
    val playerId: String? = null,
    val playerName: String? = null,
    val zones: Set<ShotZone> = emptySet(),
    val assisted: Boolean? = null,
) {
    /** The periods to ask the server for: one quarter, or every overtime for 5. */
    val periods: List<Int>? get() = period?.let { if (it >= 5) listOf(5, 6, 7, 8) else listOf(it) }
}

/** One field-goal attempt on a season chart, in court feet. */
data class Shot(
    val id: String,
    val x: Double,
    val y: Double,
    val made: Boolean,
    val pointsAttempted: Int,
    val zone: ShotZone,
    val period: Int,
    val clock: String,
    val shotType: String,
    val distanceFt: Int?,
    val gameDate: String,
    val opponent: String,
    val shooterName: String,
    val assisterName: String? = null,
)

data class ShotTotals(
    val attempts: Int,
    val makes: Int,
    val fgPct: Double,
    val threeAttempts: Int,
    val fg3Pct: Double,
    val efgPct: Double,
    val points: Int,
)

data class ZoneSplit(val zone: ShotZone, val attempts: Int, val makes: Int, val fgPct: Double)

data class ShotChart(
    val games: Int,
    val totals: ShotTotals,
    val zones: List<ZoneSplit>,
    /** League FG% in each zone, to compare against. */
    val leagueFgPct: Map<ShotZone, Double>,
    val shots: List<Shot>,
)
