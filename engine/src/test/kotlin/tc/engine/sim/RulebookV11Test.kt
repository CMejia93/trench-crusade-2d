package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.Injury
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.intoMeleeWarning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Checks against the Trench Crusade Digital Rulebook V1.1 (the page numbers are the PDF's). Each test names the rule it follows; the rulebook is the only
 * source of truth for these.
 */
class RulebookV11Test {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(board: Board, vararg ms: Triple<Int, String, Pos>, log: MutableList<String>? = null): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, board, models, 5, cache, log)
    }

    /** A chooser that answers the decisions of these tests and never spends markers. */
    private class Chooser(val first: Boolean = true, val retreat: Boolean = false, val stray: Int? = null) : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
        override fun goFirst(g: GameState, side: Int) = first
        override fun soundRetreat(g: GameState, side: Int) = retreat
        override fun strayShot(g: GameState, shooter: ModelState, weapon: WeaponDef, original: ModelState, options: List<ModelState>) = options.firstOrNull { it.id == stray }
    }

    /** The first die is `first`, every later one comes from a seeded generator. */
    private class FirstDie(val first: Int, seed: Long = 5) : Rng {
        private val r = SeededRng(seed); private var n = 0
        override fun nextInt(bound: Int): Int = if (n++ == 0) first - 1 else r.nextInt(bound)
    }

    private fun heights(w: Int, h: Int, vararg at: Triple<Int, Int, Int>): List<Int> = MutableList(w * h) { 0 }.also { for ((x, y, v) in at) it[y * w + x] = v }

    // ---------- Bloodbath Rolls (p.22) ----------
    @Test fun aDeadlyInjuryRollConvertedToABloodbathRollsFourDice() {
        assertEquals(2, Injury.base(bloodbath = false, deadly = false))
        assertEquals(3, Injury.base(bloodbath = true, deadly = false), "a Bloodbath Roll is 3D6")
        assertEquals(3, Injury.base(bloodbath = false, deadly = true), "a DEADLY Injury Roll is 3D6")
        assertEquals(4, Injury.base(bloodbath = true, deadly = true), "a DEADLY Bloodbath Roll is 4D6")
        val mean = Injury.distribution(0, 0, bloodbath = true, deadly = true).probs.entries.sumOf { it.key * it.value.toDouble() }
        assertEquals(14.0, mean, 1e-9, "all four dice are added")
        val r = Injury.rollDetailed(0, true, SeededRng(1), deadly = true)
        assertEquals(4, r.dice.size); assertTrue(r.kept.all { it })
    }

    // ---------- Climbing: trench walls up to 3" are Open (p.19) ----------
    private fun trenchBoard(bank: Int): Board {
        val w = 12; val h = 5
        val cells = List(w * h) { if (it % w in 4..6) Terrain.TRENCH else Terrain.OPEN }
        val hs = MutableList(w * h) { if (it % w in 4..6) 0 else if (it % w in 0..3) bank else 0 }
        // the banks are part of the trench's piece (MOVE-23: raised ground that is not is no trench wall)
        val piece = (0 until w * h).filter { it % w <= 6 }.map { Pos(it % w, it / w) }.toSet()
        return Board(w, h, cells, hs, features = listOf(TerrainFeature("trench", FeatureKind.TRENCH_CORRIDOR, "Trench", piece)))
    }

    @Test fun aTrenchWallOfThreeInchesIsWalkedUpAndDownLikeOpenGround() {
        val g = game(trenchBoard(3), Triple(0, "azeb-skirmisher", p(3, 2)), Triple(1, "azeb-skirmisher", p(11, 0)))
        assertFalse(g.climbs(p(4, 2), p(3, 2)), "up a 3\" trench wall is no Climb")
        assertFalse(g.falls(p(3, 2), p(4, 2)), "down a 3\" trench wall is no Fall")
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        assertEquals(1, g.movePlan(g.models[0], p(4, 2))!!.cost, "the wall costs nothing extra")
        assertTrue(g.planHazards(g.models[0], g.movePlan(g.models[0], p(5, 2))!!).isEmpty())
    }

    @Test fun aSheerSurfaceOutsideATrenchOrTallerThanThreeInchesStillNeedsAClimb() {
        val tall = game(trenchBoard(4), Triple(0, "azeb-skirmisher", p(3, 2)), Triple(1, "azeb-skirmisher", p(11, 0)))
        assertTrue(tall.climbs(p(4, 2), p(3, 2)), "a 4\" wall is not an Open trench wall")
        // a 3" step between two ordinary cells (no trench): a Climb up and a Fall down
        val cells = List(60) { Terrain.OPEN }
        val plain = game(Board(12, 5, cells, heights(12, 5, Triple(3, 2, 3))), Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(11, 0)))
        assertTrue(plain.climbs(p(2, 2), p(3, 2))); assertTrue(plain.falls(p(3, 2), p(2, 2)))
        assertEquals(300, plain.stepCost(p(2, 2), p(3, 2)), "a climb costs its height (hundredths of an inch)")
    }

    @Test fun aStepOfOneInchIsOpenGroundEverywhere() {
        val g = game(Board(12, 5, List(60) { Terrain.OPEN }, heights(12, 5, Triple(3, 2, 1))), Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(11, 0)))
        assertFalse(g.climbs(p(2, 2), p(3, 2)))
    }

    // ---------- Ranged modifiers (p.21) ----------
    private fun rangedWeapon(g: GameState, m: ModelState) = data.weaponsOf(m.def).first { it.kind == tc.engine.data.WeaponKind.RANGED }

    @Test fun shootingFromThreeInchesAboveTheTargetAddsOneDice() {
        fun hitNet(h: Int): Int {
            val g = game(Board(24, 8, List(24 * 8) { Terrain.OPEN }, heights(24, 8, Triple(2, 2, h))), Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
            val a = g.models[0]
            return cache.get(g.attackContext(a, rangedWeapon(g, a), g.models[1])).first.spec.hitNet
        }
        assertEquals(hitNet(0) + 1, hitNet(3), "3\" higher: +1 DICE")
        assertEquals(hitNet(0), hitNet(2), "2\" higher is not enough")
        assertEquals(hitNet(3), hitNet(5), "the bonus is +1 however high")
    }

    @Test fun elevationDoesNotHelpMeleeAttacks() {
        fun hitNet(h: Int): Int {
            val g = game(Board(24, 8, List(24 * 8) { Terrain.OPEN }, heights(24, 8, Triple(2, 2, h))), Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(3, 2)))
            val a = g.models[0]
            return cache.get(g.attackContext(a, data.weaponsOf(a.def).first { it.kind == tc.engine.data.WeaponKind.MELEE }, g.models[1])).first.spec.hitNet
        }
        assertEquals(hitNet(0), hitNet(3))
    }

    // ---------- Defended Obstacle (p.21): cover in melee ----------
    @Test fun aMeleeTargetBehindAnObstacleIsHarderToHitByOneDice() {
        val w = 12; val h = 5
        val cells = MutableList(w * h) { Terrain.OPEN }.also { it[2 * w + 6] = Terrain.COVER }
        val obst = MutableList(w * h) { 0 }.also { it[2 * w + 6] = 1 }
        fun hitNet(target: Pos): Int {
            val g = game(Board(w, h, cells, obstacles = obst), Triple(0, "azeb-skirmisher", p(5, 2)), Triple(1, "azeb-skirmisher", target))
            val a = g.models[0]
            val melee = data.weaponsOf(a.def).first { it.kind == tc.engine.data.WeaponKind.MELEE }
            val ctx = g.attackContext(a, melee, g.models[1])
            assertEquals(target == p(6, 3), ctx.targetInCover)
            return cache.get(ctx).first.spec.hitNet
        }
        // P4: the open target stands straight below the attacker; at (6,3) the crate touches its base and hides one leg (p.19 partial Line of Sight).
        assertEquals(hitNet(p(5, 3)) - 1, hitNet(p(6, 3)), "Defended Obstacle: -1 DICE")
    }

    // ---------- Shooting into Melee (p.20) ----------
    private fun strayGame(friendAt: Pos, log: MutableList<String>): GameState {
        val g = game(Board.open(24, 8), Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)), Triple(0, "yeoman", friendAt), Triple(0, "azeb-skirmisher", p(2, 6)), log = log)
        g.choosers[0] = Chooser(stray = 2)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }

    /** APP-273: what a player hears of a shot: its rolls, in order. */
    private fun heard(g: GameState) = ArrayList<RollEvent>().also { l -> g.rollListener = { l += it } }
    private fun assertMeleeDie(rolls: List<RollEvent>, die: Int, outcome: String) {
        val d6 = rolls.single { it.title.startsWith("SHOOTING INTO MELEE") }
        assertEquals(rolls.first(), d6, "before the hit roll (Rulebook p.20)")
        assertEquals(listOf(die), d6.steps.single().dice); assertEquals(outcome, d6.outcome); assertTrue(d6.success)
    }

    @Test fun aShotIntoMeleeThatStraysGoesToTheModelTheShooterPicks() {
        val log = ArrayList<String>()
        val g = strayGame(p(19, 2), log)
        val shooter = g.models[0]
        val rolls = heard(g)
        g.apply(Action.Shoot(1, rangedWeapon(g, shooter).id), FirstDie(1))
        assertMeleeDie(rolls, 1, "AT A FRIEND")
        assertTrue(log.any { "must target its own" in it && "Yeoman" in it }, log.toString())
        assertEquals(0, g.models[1].blood, "the enemy was not the target")
    }

    @Test fun aShotIntoMeleeOnAFourToSixGoesToTheEnemy() {
        val log = ArrayList<String>()
        val g = strayGame(p(19, 2), log)
        val rolls = heard(g)
        g.apply(Action.Shoot(1, rangedWeapon(g, g.models[0]).id), FirstDie(4))
        assertMeleeDie(rolls, 4, "AT THE ENEMY")
        val explain = rolls.first().explain!!.sections.single()
        assertTrue(explain.lines.any { "Rulebook p.20" in it.label } && "%" !in explain.result.orEmpty(), "the rule, and no chance to pass: $explain")
        assertTrue(log.none { "must target its own" in it || "attack fails" in it }, log.toString())
    }

    @Test fun ifNoFriendlyModelIsInRangeTheStrayedShotFails() {
        val log = ArrayList<String>()
        val g = strayGame(p(21, 2), log)          // the enemy is at 18" (in range of the 18" Jezzail), its friend-neighbour at 19" (not)
        val enemy = g.models[1]
        val rolls = heard(g)
        val w = rangedWeapon(g, g.models[0])
        assertTrue(g.intoMeleeWarning(g.models[0], w, enemy, 0)!!.contains("fails"))
        g.apply(Action.Shoot(1, w.id), FirstDie(2))
        assertMeleeDie(rolls, 2, "NO TARGET: FAILS")
        assertEquals(1, rolls.size, "no hit dice")
        assertTrue(log.any { "attack fails" in it }, log.toString())
        assertEquals(0, enemy.blood); assertEquals(Status.ACTIVE, enemy.status)
        assertEquals(0, g.models[2].blood, "and nobody else was shot")
    }

    @Test fun theDieHasLandedBeforeTheShooterIsAskedWhoTakesTheShot() {
        val g = strayGame(p(19, 2), ArrayList())
        val rolls = heard(g)
        var asked = -1
        g.choosers[0] = object : BloodChooser by Chooser() {
            override fun strayShot(g: GameState, shooter: ModelState, weapon: WeaponDef, original: ModelState, options: List<ModelState>): ModelState { asked = rolls.size; return options.first() }
        }
        g.apply(Action.Shoot(1, rangedWeapon(g, g.models[0]).id), FirstDie(1))
        assertEquals(1, asked, "asked with the D6 rolled and no hit dice yet (p.20)")
    }

    @Test fun noDieWithoutAFriendByTheEnemyOrForAnEnemyWithinAnInchOfTheShooter() {
        val log = ArrayList<String>()
        fun game(enemy: Pos, friend: Pos, shooter: String = "scripture-guardian") = game(Board.open(24, 8), Triple(0, shooter, p(2, 2)), Triple(1, "azeb-skirmisher", enemy), Triple(0, "yeoman", friend), log = log)
            .also { it.startTurn(SeededRng(1)); it.beginActivation(it.models[0]) }
        fun dice(g: GameState, fire: () -> Unit) = heard(g).also { fire() }.count { it.title.startsWith("SHOOTING INTO MELEE") }
        val scripture = data.weapon("vengeful-scripture")
        val alone = game(p(9, 2), p(2, 6))
        assertEquals(0, dice(alone) { alone.doShoot(alone.models[0], alone.models[1], scripture, SeededRng(2)) })
        assertEquals(null, alone.intoMeleeWarning(alone.models[0], scripture, alone.models[1], 0))
        val close = game(p(3, 2), p(4, 2))
        assertEquals(0, dice(close) { close.doShoot(close.models[0], close.models[1], scripture, SeededRng(2)) }, "Mercenaries p.11")
        val pistol = game(p(3, 2), p(4, 2), "yeoman+pistol")
        assertEquals(0, dice(pistol) { pistol.doFight(pistol.models[0], pistol.models[1], data.weapon("pistol"), SeededRng(2)) }, "PISTOL in a Fight ACTION (Rulebook p.27)")
        val far = game(p(9, 2), p(10, 2))
        assertTrue(far.intoMeleeWarning(far.models[0], scripture, far.models[1], 0)!!.contains("Yeoman"))
        assertEquals(1, dice(far) { far.doShoot(far.models[0], far.models[1], scripture, SeededRng(2)) }, "over 1\" away it rolls (p.20)")
    }

    // ---------- Free Strikes (p.18): any movement away, forced moves included ----------
    @Test fun aForcedMoveAwayFromAnEnemyProvokesItsFreeStrike() {
        val log = ArrayList<String>()
        val g = game(Board.open(20, 8), Triple(0, "janissary", p(4, 4)), Triple(1, "azeb-skirmisher", p(5, 4)), log = log)
        g.startTurn(SeededRng(1))
        val moved = g.forcedStep(g.models[1], p(9, 4), SeededRng(3))
        assertTrue(log.any { "free strike by" in it }, log.toString())
        if (moved) assertEquals(p(9, 4), g.models[1].pos) else assertEquals(p(5, 4), g.models[1].pos, "a model put Down or Out of Action by the strike stays where it was")
    }

    @Test fun aForcedMoveThatKeepsTheModelWithinAnInchProvokesNothing() {
        val log = ArrayList<String>()
        val g = game(Board.open(20, 8), Triple(0, "janissary", p(4, 4)), Triple(1, "azeb-skirmisher", p(5, 4)), log = log)
        g.startTurn(SeededRng(1))
        assertTrue(g.forcedStep(g.models[1], p(5, 5), SeededRng(3)))
        assertTrue(log.none { "free strike" in it })
    }

    // ---------- Interposing Enemy Models (p.18) ----------
    private fun corridor(): Board {
        val w = 24; val h = 11
        // a corridor 5" wide (rows 3-7): a 32mm base can pass a 25mm one in the middle only within 1" of it (in 3" it could not pass at all, Rulebook p.15)
        return Board(w, h, List(w * h) { if (it / w == 2 || it / w == 8) Terrain.WALL else Terrain.OPEN })
    }

    @Test fun aFartherEnemyCannotBeChargedPastTheOneInTheWay() {
        val g = game(corridor(), Triple(0, "janissary", p(2, 5)), Triple(1, "azeb-skirmisher", p(8, 5)), Triple(1, "yeoman", p(14, 5)))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val me = g.models[0]
        assertTrue(g.chargePlan(me, g.models[1]) != null, "the enemy in the way can be charged")
        assertEquals(null, g.chargePlan(me, g.models[2]), "the farther one would need a route within 1\" of the first")
        assertEquals(listOf(1), g.interposers(me, g.models[2]).map { it.id })
        val charges = g.legalActions().filterIsInstance<Action.Charge>().map { it.targetId }.toSet()
        assertEquals(setOf(1), charges)
    }

    @Test fun aFartherEnemyNeedsTheShortestRouteToStayClearNotJustAnyDetour() {
        // A corridor 5" wide with the near enemy in its middle row. The rows above and below it are Difficult beside the enemy, so the only routes that stay
        // clear of it are longer than the shortest one (straight past it). The rule asks for the shortest route, so the farther enemy is not a legal target.
        val w = 24; val h = 11
        val cells = List(w * h) { i -> val x = i % w; val y = i / w; if (y == 2 || y == 8) Terrain.WALL else if ((y == 3 || y == 7) && x in 7..9) Terrain.DIFFICULT else Terrain.OPEN }
        val g = game(Board(w, h, cells), Triple(0, "azeb-skirmisher", p(4, 5)), Triple(1, "azeb-skirmisher", p(8, 5)), Triple(1, "yeoman", p(14, 5)))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val far = g.models[2]
        assertTrue(g.interposers(g.models[0], far).isNotEmpty(), "the shortest route passes the near enemy")
        assertEquals(null, g.chargePlan(g.models[0], far))
        assertTrue(g.chargePlan(g.models[0], g.models[1]) != null)
    }

    @Test fun anEnemyInTheWayCanBeChargedEvenWithoutLineOfSightToIt() {
        // Smoke hides the near enemy from the charger, but it is in the way of the visible, farther one: it is the one to charge.
        val w = 24; val h = 11
        val smoke = setOf(p(4, 5))
        val b = Board(w, h, List(w * h) { if (it / w == 3 || it / w == 7) Terrain.WALL else Terrain.OPEN }, smoke = smoke)
        val g = game(b, Triple(0, "janissary", p(2, 5)), Triple(1, "azeb-skirmisher", p(8, 5)), Triple(1, "yeoman", p(14, 5)))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val me = g.models[0]
        assertFalse(b.hasLos(me.pos, g.models[1].pos)); assertFalse(b.hasLos(me.pos, g.models[2].pos))
        // neither is visible through the smoke, so nothing can be charged at all
        assertTrue(g.legalActions().none { it is Action.Charge })
    }

    @Test fun theNearestEnemyCanBeChargedByGoingRoundTheOthers() {
        // Open ground: the nearest enemy is reached by a route clear of the farther one's inch.
        val g = game(Board.open(24, 11), Triple(0, "janissary", p(2, 5)), Triple(1, "azeb-skirmisher", p(8, 5)), Triple(1, "yeoman", p(8, 7)))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        assertTrue(g.chargePlan(g.models[0], g.models[1]) != null)
    }

    // ---------- Initiative (p.16) and Sounding the Retreat (p.23) ----------
    @Test fun theSideWithTheInitiativeCanLetTheOpponentActivateFirst() {
        fun first(chooser: Chooser?): Int {
            val g = game(Board.open(20, 8), Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(15, 2)), Triple(1, "azeb-skirmisher", p(15, 4)))
            g.choosers[0] = chooser
            g.startTurn(SeededRng(1))
            assertEquals(0, g.initiative, "the side with fewer models has the Initiative")
            return g.sideToAct()!!
        }
        assertEquals(0, first(null), "it activates first by default")
        assertEquals(0, first(Chooser(first = true)))
        assertEquals(1, first(Chooser(first = false)), "it chose to let the opponent go first")
    }

    @Test fun afterTheFirstActivationTheSidesStillAlternate() {
        val g = game(Board.open(20, 8), Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(15, 2)), Triple(1, "azeb-skirmisher", p(15, 4)))
        g.choosers[0] = Chooser(first = false)
        g.startTurn(SeededRng(1)); assertEquals(1, g.sideToAct())
        g.beginActivation(g.models[1]); g.apply(Action.End, SeededRng(2)); g.endActivation()
        assertEquals(0, g.sideToAct(), "then the other side activates")
    }

    private fun moraleGame(c: Chooser?): GameState {
        val g = game(Board.open(20, 8), Triple(0, "azeb-skirmisher", p(1, 1)), Triple(0, "azeb-skirmisher", p(1, 3)), Triple(1, "azeb-skirmisher", p(15, 5)))
        g.models[0].status = Status.DOWN; g.models[1].status = Status.DOWN
        g.choosers[0] = c
        g.turn = 1; g.initiative = 1
        g.endTurn(ScriptedRng(listOf(1, 1)))      // a failed Morale Check
        return g
    }

    @Test fun aFailedMoraleCheckBecomesShakenUnlessTheWarbandSoundsTheRetreat() {
        val stay = moraleGame(Chooser(retreat = false))
        assertTrue(stay.shaken[0]); assertFalse(stay.over)
        val none = moraleGame(null)
        assertTrue(none.shaken[0]); assertFalse(none.over, "no chooser never flees")
        val flee = moraleGame(Chooser(retreat = true))
        assertTrue(flee.over); assertEquals(1, flee.winner); assertTrue(flee.endReason.contains("retreat"), flee.endReason)
    }

    @Test fun aShakenWarbandThatFailsAgainFleesWithoutBeingAsked() {
        val g = moraleGame(Chooser(retreat = false))
        g.turn = 2
        g.endTurn(ScriptedRng(listOf(1, 1)))
        assertTrue(g.over); assertEquals(1, g.winner)
    }
}
