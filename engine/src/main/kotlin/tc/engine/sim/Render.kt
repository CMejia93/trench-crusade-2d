package tc.engine.sim

import tc.engine.data.WeaponKind
import tc.engine.platform.formatted

/** Text rendering of the table and the legal actions, shared by the terminal player and (later) other front ends. */
object Render {
    /** Your models are digits 1..9, the opponent's are letters A.... A trailing 'v' means Down, a digit the ground height in inches. */
    fun glyph(m: ModelState, humanSide: Int): Char = if (m.side == humanSide) (if (m.slot < 9) '1' + m.slot else '\u2469' + (m.slot - 9)) else ('A' + m.slot)

    private fun heightChar(h: Int): Char = if (h < 10) '0' + h else 'a' + (h - 10)

    private fun terrainChar(t: Terrain) = when (t) {
        Terrain.OPEN -> '.'; Terrain.COVER -> '+'; Terrain.WALL -> '#'
        Terrain.DIFFICULT -> '~'; Terrain.DANGEROUS -> '^'; Terrain.TRENCH -> '='; Terrain.BLOCKER -> 'B'
    }

    fun board(g: GameState, humanSide: Int, highlight: Set<Pos> = emptySet()): String = buildString {
        val b = g.board
        append("    "); for (x in 0 until b.width) append("%-2d".formatted(x % 100)); append('\n')
        val byPos = g.models.filter { it.onTable }.groupBy { it.pos }
        for (y in 0 until b.height) {
            append("%2d  ".formatted(y))
            for (x in 0 until b.width) {
                val p = Pos(x, y)
                val m = g.baseAt(Pt.centreOf(p)) { it.pos == p } ?: byPos[p]?.first()   // two small bases may share a cell
                val primary = when {
                    m != null -> glyph(m, humanSide)
                    p in highlight -> '*'
                    p in g.scenario.objectives -> 'X'
                    else -> terrainChar(b.at(p))
                }
                val secondary = when {
                    m != null && m.status == Status.DOWN -> 'v'
                    b.heightAt(p) >= 1 -> heightChar(b.heightAt(p))
                    else -> ' '
                }
                append(primary).append(secondary)
            }
            append('\n')
        }
        append("    . open  + cover obstacle (up to 2\")  B sight-blocking obstacle (up to 3\")  # wall  ~ difficult  ^ wire (risky)  = trench  1-9, a-c ground height in inches")
        if (g.scenario.objectives.isNotEmpty()) append("  X objective (3x3)")
        append('\n')
    }

    fun roster(g: GameState, humanSide: Int): String = buildString {
        for (side in listOf(humanSide, 1 - humanSide)) {
            append(if (side == humanSide) "Your warband:\n" else "Opponent:\n")
            for (m in g.models.filter { it.side == side }) {
                val state = when (m.status) { Status.ACTIVE -> "ok"; Status.DOWN -> "DOWN"; Status.OUT -> "OUT" }
                append("  %c %-20s %-5s at %2d,%-2d  blood %d  move %d\"%s\n".formatted(glyph(m, humanSide), m.def.name, state, m.pos.x, m.pos.y, m.blood, m.def.move,
                    if (m.activated && m.alive) "  (activated)" else ""))
            }
        }
    }

    fun pct(p: Double) = "%.0f%%".formatted(p * 100)

    /** One-line odds for an attack against `t`, from the exact calculator. */
    fun odds(g: GameState, a: ModelState, w: tc.engine.data.WeaponDef, t: ModelState, charged: Boolean = a.chargedThisTurn, dive: Boolean = a.divingBonus && w.kind == WeaponKind.MELEE): String {
        val (r, o) = g.cache.get(g.attackContext(a, w, t, charged = charged, dive = dive))
        val tough = if (r.targetHasTough && !t.toughUsed) " (TOUGH: first out of action becomes Down)" else ""
        return "hit ${pct(o.pHit.toDouble())}  wound ${pct(o.pWound.toDouble())}  down+ ${pct(o.pDownOrWorse.toDouble())}  out ${pct(o.pOutOfAction.toDouble())}$tough"
    }
}
