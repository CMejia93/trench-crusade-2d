package tc.engine.sim

import tc.engine.dice.Rng
import tc.engine.rules.ResolvedAttack
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import java.io.PrintStream

/** Source of input lines; null means the input ended (the player quit). */
fun interface LineSource { fun read(): String? }

class QuitGame : RuntimeException("player quit")

/**
 * A human at a terminal. Every choice is made from the engine's own legal-action list, so a human can never do
 * anything the AI could not. Commands are typed as short words; `help` lists them.
 */
class TerminalPlayer(
    private val side: Int,
    private val input: LineSource,
    private val out: PrintStream,
    showOdds: Boolean = true,
) : Player {
    private var showOdds = showOdds
    private var printedLog = 0

    private fun ask(prompt: String): String {
        out.print(prompt); out.flush()
        return input.read()?.trim() ?: throw QuitGame()
    }

    /** Prints what happened since the last prompt (the AI's moves and all dice results). */
    fun flushLog(g: GameState) {
        val log = g.log ?: return
        while (printedLog < log.size) out.println("  " + log[printedLog++])
    }

    override fun pickModel(g: GameState, cands: List<ModelState>, rng: Rng): ModelState {
        flushLog(g)
        if (cands.size == 1) { out.println("Only ${cands[0].def.name} is left to activate."); return cands[0] }
        out.println()
        out.println(Render.board(g, side))
        out.print(Render.roster(g, side))
        out.println("Turn ${g.turn} of ${g.maxTurns}. Choose a model to activate:")
        cands.forEach { out.println("  ${Render.glyph(it, side)}  ${it.def.name}${if (it.status == Status.DOWN) " (Down: stands up, half move)" else ""}") }
        while (true) {
            val s = ask("model> ")
            if (s.equals("quit", true)) throw QuitGame()
            if (s.equals("help", true)) { help(); continue }
            val c = cands.firstOrNull { Render.glyph(it, side).toString().equals(s, true) }
            if (c != null) return c
            out.println("Type the digit of a model from the list, or help.")
        }
    }

    private fun help() = out.println(
        """
        Commands while a model is active:
          m X Y     move to column X row Y        r X Y   retreat to X Y (enemies get free strikes)
          s N       shoot option N                f N     fight option N
          c N       charge option N               e       end this model's activation
          where     show every cell it can move to    odds on/off   toggle hit percentages
          map       redraw the table              quit    leave the game
        """.trimIndent()
    )

    override fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action {
        val m = g.active!!
        flushLog(g)
        if (legal.size == 1) return Action.End          // nothing left to do
        val shoots = legal.filterIsInstance<Action.Shoot>()
        val fights = legal.filterIsInstance<Action.Fight>()
        val charges = legal.filterIsInstance<Action.Charge>()
        out.println()
        out.println("${Render.glyph(m, side)} ${m.def.name} at ${m.pos.x},${m.pos.y}  (${m.status.name.lowercase()}, blood ${m.blood})")
        fun line(prefix: String, i: Int, text: String, odds: String?) = out.println("  $prefix$i  $text" + (if (odds != null && showOdds) "\n       $odds" else ""))
        shoots.forEachIndexed { i, a ->
            val w = g.data.weapon(a.weaponId); val t = g.model(a.targetId)
            line("s", i + 1, "shoot ${Render.glyph(t, side)} ${t.def.name} with ${if (g.batteryOf(w) != null) "the gun battery" else w.name} (${g.inch(g.shotGap(m, w, t))}\")", Render.odds(g, m, w, t))
        }
        fights.forEachIndexed { i, a ->
            val w = g.data.weapon(a.weaponId); val t = g.model(a.targetId)
            line("f", i + 1, "fight ${Render.glyph(t, side)} ${t.def.name} with ${w.name}", Render.odds(g, m, w, t))
        }
        charges.forEachIndexed { i, a ->
            val t = g.model(a.targetId)
            val best = g.meleeWeapons(m).maxByOrNull { g.cache.get(g.attackContext(m, it, t, charged = true, dive = a.dive || m.divingBonus)).second.pDownOrWorse }
            val plan = g.chargePlan(m, t, a.dive)
            line("c", i + 1, "${if (a.dive) "DIVING charge" else "charge"} ${Render.glyph(t, side)} ${t.def.name} (needs ${plan?.cost}\", you roll d6 + move ${m.def.move})" + (if (a.dive) " - risky roll, fall if it fails" else ""),
                best?.let { Render.odds(g, m, it, t, charged = true, dive = a.dive || m.divingBonus) })
        }
        if (legal.any { it is Action.Move }) out.println("  m X Y  move (${legal.count { it is Action.Move }} cells; type where to see them)")
        if (legal.any { it is Action.Dash }) out.println("  d X Y  dash (risky roll first - fail and your activation ends; then move up to ${m.def.move}\"; once per activation, before or after a move or charge)")
        if (legal.any { it is Action.Retreat }) out.println("  r X Y  retreat (engaged; enemies strike as you leave)")
        out.println("  e      end activation")
        while (true) {
            val parts = ask("${Render.glyph(m, side)}> ").lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (parts.isEmpty()) continue
            val n = parts.getOrNull(1)?.toIntOrNull()
            when (parts[0]) {
                "e", "end" -> return Action.End
                "quit" -> throw QuitGame()
                "help", "?" -> help()
                "map" -> out.println(Render.board(g, side))
                "odds" -> { showOdds = parts.getOrNull(1) != "off"; out.println("Odds ${if (showOdds) "on" else "off"} from the next prompt.") }
                "where" -> out.println(Render.board(g, side, legal.filterIsInstance<Action.Move>().map { it.to }.toSet()))
                "s" -> shoots.getOrNull((n ?: 0) - 1)?.let { return it } ?: out.println("No such shoot option.")
                "f" -> fights.getOrNull((n ?: 0) - 1)?.let { return it } ?: out.println("No such fight option.")
                "c" -> charges.getOrNull((n ?: 0) - 1)?.let { return it } ?: out.println("No such charge option.")
                "m", "r", "d" -> {
                    val x = parts.getOrNull(1)?.toIntOrNull(); val y = parts.getOrNull(2)?.toIntOrNull()
                    if (x == null || y == null) { out.println("Give a column and a row, e.g. ${parts[0]} 5 7"); continue }
                    val to = Pos(x, y)
                    val act: Action = when (parts[0]) { "m" -> Action.Move(to); "d" -> Action.Dash(to); else -> Action.Retreat(to) }
                    if (act !in legal) { out.println("You cannot ${when (parts[0]) { "m" -> "move"; "d" -> "dash"; else -> "retreat" }} there (use where to see legal cells)."); continue }
                    val plan = g.movePlan(m, to, retreat = parts[0] == "r")
                    val hazards = plan?.let { g.planHazards(m, it) }.orEmpty()
                    if (hazards.isNotEmpty()) {
                        out.println("  This route has ${hazards.size} hazard(s): " + hazards.joinToString { (f, t) ->
                            when {
                                g.climbsOver(f, t, m) || g.climbsAcross(f, t, m) -> "climb over to ${t.x},${t.y} (risky roll)"
                                g.climbs(f, t, m) -> "climb at ${t.x},${t.y} (risky roll)"
                                g.falls(f, t, m) -> "fall ${g.fallOf(f, t, m)}\" at ${t.x},${t.y}"
                                else -> "wire at ${t.x},${t.y} (risky roll, injury on a fail)"
                            }
                        })
                        if (!ask("  Go anyway? (y/n) ").startsWith("y", true)) continue
                    }
                    return act
                }
                else -> out.println("Unknown command. Type help.")
            }
        }
    }

    // ---------- deployment ----------
    /** Asks where to put the next model. Placing is `d N X Y`; `auto` lets the AI place the rest of your warband. */
    fun pickDeployment(g: GameState, remaining: List<ModelState>): DeployChoice {
        flushLog(g)
        if (remaining.isEmpty()) return DeployChoice.Auto   // only gun batteries are left (SIM-25): set up near their crew
        val zone = Deployment.zoneCells(g, side).toSet()
        out.println()
        out.println(Render.board(g, side, zone))
        out.println("Deployment: place your models inside the * cells. Still to place:")
        remaining.forEach { out.println("  ${Render.glyph(it, side)}  ${it.def.name}  (move ${it.def.move}\"${if ((it.def.ranged ?: -9) > (it.def.melee ?: -9)) ", shooter" else ""})") }
        while (true) {
            val parts = ask("deploy> ").lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (parts.isEmpty()) continue
            when (parts[0]) {
                "quit" -> throw QuitGame()
                "auto" -> return DeployChoice.Auto
                "map" -> out.println(Render.board(g, side, zone))
                "help", "?" -> out.println("  d N X Y   put model N at column X row Y (a * cell)\n  auto      let the AI place your remaining models\n  map       redraw   quit   leave")
                "d" -> {
                    val m = remaining.firstOrNull { Render.glyph(it, side).toString() == parts.getOrNull(1) }
                    val x = parts.getOrNull(2)?.toIntOrNull(); val y = parts.getOrNull(3)?.toIntOrNull()
                    when {
                        m == null -> out.println("Pick one of the models still to place, e.g. d 1 2 5")
                        x == null || y == null -> out.println("Give a column and a row, e.g. d ${parts[1]} 2 5")
                        Pos(x, y) !in zone -> out.println("That cell is not free in your deployment zone (the * cells).")
                        else -> return DeployChoice.Place(m, Pos(x, y))
                    }
                }
                else -> out.println("Unknown command. Type help.")
            }
        }
    }

    // ---------- Blood Markers ----------
    private fun number(prompt: String, max: Int): Int {
        while (true) {
            val v = ask(prompt).ifEmpty { "0" }.toIntOrNull()
            if (v != null && v in 0..max) return v
            out.println("Enter a number from 0 to $max.")
        }
    }

    override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int {
        flushLog(g)
        out.println("${attacker.def.name} (${attacker.blood} Blood Markers) is about to attack ${target.def.name}.")
        return number("Spend some of its markers for -1 to-hit die each? (0-${attacker.blood}, Enter = 0) ", attacker.blood)
    }

    override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend {
        flushLog(g)
        val bb = g.bloodbathCost(target, attacker)
        out.println("Hit${if (critical) " (critical)" else ""} on ${target.def.name}, which has ${target.blood} Blood Markers.")
        val canBb = target.blood >= bb
        val prompt = "Spend how many for +1 injury die each? (0-${target.blood}${if (canBb) "; B = Bloodbath Roll for $bb markers, B N adds N more dice" else ""}) "
        while (true) {
            val line = ask(prompt).lowercase().ifEmpty { "0" }
            val parts = line.split(Regex("\\s+"))
            if (parts[0] == "b") {
                val extra = parts.getOrNull(1)?.toIntOrNull() ?: 0
                if (canBb && extra >= 0 && bb + extra <= target.blood) return InjurySpend(extra, true)
                out.println("A Bloodbath needs $bb markers (you can add up to ${target.blood - bb} more dice).")
                continue
            }
            val k = line.toIntOrNull()
            if (k != null && k in 0..target.blood) return InjurySpend(k, false)
            out.println("Enter a number from 0 to ${target.blood}.")
        }
    }
}
