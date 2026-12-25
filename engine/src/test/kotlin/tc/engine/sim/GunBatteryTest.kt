package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.data.Stat
import tc.engine.dice.SeededRng
import tc.engine.play.QuickMatch
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity

/** SIM-25: the Grand Cannon gun battery of the Defenders of the Iron Wall (Sultanate p.21; bought p.19). */
class GunBatteryTest {
    private val data = TestShared.data
    private fun wall(batteries: Int, vararg models: Pair<String, Int>, variant: String? = "ironwall") =
        Roster("wall", linkedMapOf("silahdar" to 1) + models, 1000, variant, 0, if (batteries == 0) emptyMap() else mapOf("grand-cannon" to batteries))
    private fun errs(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }

    // ---------- the roster (Sultanate p.19, p.21) ----------
    @Test fun theProfileAddsToTheInjuryRollInsteadOfDice() {
        // p.21: 48", +2 INJURY MODIFIER, HEAVY, IGNORE ARMOUR; the Glory item (Rulebook p.73) has +2 INJURY DICE instead
        val w = data.weapon("grand-cannon")
        assertEquals(48, w.range); assertTrue("HEAVY" in w.tags)
        assertEquals(listOf(Stat.INJ_MOD to 2), w.effects.filter { it.stat == Stat.INJ_MOD || it.stat == Stat.INJ_DICE }.map { it.stat to it.amount })
        assertTrue(w.effects.any { it.stat == Stat.IGNORE_ARMOUR })
        assertEquals(listOf(Stat.INJ_DICE to 2), data.weapon("mobile-grand-cannon").effects.filter { it.stat == Stat.INJ_MOD || it.stat == Stat.INJ_DICE }.map { it.stat to it.amount })
    }

    @Test fun onlyTheIronWallKeepsGunBatteriesUpToTwoWithTheCarriedOne() {
        assertEquals(emptyList(), errs(wall(2)))
        assertEquals(emptyList(), errs(wall(1, "brazen-bull+grand-cannon" to 1)))
        assertTrue(errs(wall(3)).any { "limit 2" in it }, "Limit 2 (p.21)")
        assertTrue(errs(wall(2, "brazen-bull+grand-cannon" to 1)).any { "limit 2" in it }, "\"cannot have more than 2 Grand Cannons in total\" (p.19)")
        assertTrue(errs(wall(0, "brazen-bull+grand-cannon+dup:grand-cannon" to 1)).isNotEmpty(), "\"No more than 1 Grand Cannon can be given to a Brazen Bull\" (p.19)")
        assertTrue(errs(Roster("std", mapOf("yuzbasi" to 1), 1000, null, 0, mapOf("grand-cannon" to 1))).any { "Armoury" in it })
        assertTrue(errs(Roster("odd", mapOf("silahdar" to 1), 1000, "ironwall", 0, mapOf("jezzail" to 1))).any { "Armoury" in it }, "only Grand Cannons")
    }

    @Test fun aBatteryCostsSixtyDucats() {
        assertEquals(Rosters.cost(data, wall(0)) + 120, Rosters.cost(data, wall(2)))
        assertEquals(Rosters.modelCosts(data, wall(0)), Rosters.modelCosts(data, wall(2)), "the models' own costs do not change")
        assertTrue("120" in Rosters.describe(data, wall(2)).lines().single { "gun battery" in it })
        val tight = wall(2).let { it.copy(budget = Rosters.cost(data, it) - 1) }
        assertTrue(Rosters.validate(data, tight).any { it.budget && it.severity == Severity.ERROR })
    }

    @Test fun theBuilderIsOfferedWhatValidateAccepts() {
        assertTrue(Rosters.armouryOptions(data, wall(0)).single().let { it.id == "grand-cannon" && it.allowed && !it.has })
        assertTrue(Rosters.armouryOptions(data, wall(1)).single().let { it.allowed && it.has })
        assertFalse(Rosters.armouryOptions(data, wall(2)).single().allowed)
        assertFalse(Rosters.armouryOptions(data, wall(1, "brazen-bull+grand-cannon" to 1)).single().allowed)
        assertTrue(Rosters.armouryOptions(data, Roster("std", mapOf("yuzbasi" to 1))).isEmpty())
        assertTrue(Rosters.armouryOptions(data, Roster("w", mapOf("jabirean-alchemist" to 1), variant = "wisdom")).isEmpty())
    }

    @Test fun savedWarbandsKeepTheirBatteriesAndOldFilesStillLoad() {
        val r = wall(2)
        assertEquals(listOf(r), Rosters.fromJson(Rosters.toJson(r)))
        val old = """[{"name":"Old","models":{"silahdar":1},"budget":700,"variant":"ironwall"}]"""
        assertEquals(listOf(Roster("Old", mapOf("silahdar" to 1), 700, "ironwall")), Rosters.fromJson(old))
        assertFalse("armoury" in Rosters.toJson(wall(0)), "a warband without batteries is written as before")
        assertEquals(2, Rosters.warband(data, r, "A").batteries)
        assertTrue(QuickMatch.drawOpponent(data, listOf(r, wall(0)), tc.engine.roster.Format.entries.first(), "Nobody", r, kotlin.random.Random(1)) == null)
    }

    @Test fun leavingTheVariantDropsTheBatteries() {
        val rep = Rosters.repairForVariant(data, wall(2), null)
        assertEquals(mapOf("grand-cannon" to 2), rep.armouryDropped); assertTrue(rep.roster.armoury.isEmpty())
        assertNull(Rosters.repairForVariant(data, wall(2), "ironwall").armouryDropped["grand-cannon"])
        assertEquals(2, Rosters.repairForVariant(data, wall(2), "ironwall").roster.armoury["grand-cannon"])
    }

    // ---------- deployment (Sultanate p.21) ----------
    private fun side(batteries: Int, vararg ids: String) = Warband("w", ids.toList(), batteries = batteries)
    private fun undeployed(a: Warband, b: Warband, scenario: Scenario = Scenario.SKIRMISH) = Simulator.newGameUndeployed(data, TestShared.cache, a, b, true, scenario)

    @Test fun aBatteryIsDeployedInTurnLikeAUnitAndIsImpassableCover() {
        // "deployed in the same way as a unit when the Warband is deployed"; "It is Impassable terrain"
        val g = undeployed(side(2, "silahdar", "azeb-skirmisher"), side(0, "azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher"))
        val order = Deployment.run(g, SeededRng(5), null) { error("the AI deploys everything") }
        assertEquals(2, g.batteries.count { it.placed })
        assertEquals(2, order.count { "gun battery deployed" in it }, order.joinToString("\n"))
        for (b in g.batteries) {
            assertEquals(4, b.cells.size, "a 50mm base")
            assertTrue(b.cells.all { Deployment.inZone(g, 0, it) && it in g.board.pieces && !g.board.passable(it) })
            assertTrue(g.models.all { m -> b.cells.none { g.toCell(m, it) <= 0.0 } }, "under nobody's base")
        }
        assertTrue(g.batteries[0].cells.intersect(g.batteries[1].cells).isEmpty())
        // at least 1/2" high: Cover for whoever touches it
        assertTrue(Sight.PIECE_HEIGHT >= Sight.COVER_HEIGHT)
    }

    @Test fun aBatteryTakesItsSidesPlaceInTheOrder() {
        val g = undeployed(side(1, "silahdar"), side(0, "azeb-skirmisher", "azeb-skirmisher"))
        val asked = ArrayList<Int>()
        Deployment.run(g, SeededRng(5), 0) { rem ->
            asked += g.models.count { it.side == 1 && it in g.deployedModels }
            if (g.batteriesToDeploy(0).isNotEmpty()) DeployChoice.PlaceBattery(g.batteryAnchors(0).first())
            else DeployChoice.Place(rem.first(), Deployment.allowedCells(g, rem.first()).first())
        }
        assertEquals(2, asked.size, "the battery and the Silahdar")
        assertEquals(1, asked[1] - asked[0], "the enemy deployed a model in between")
        assertTrue(g.batteries.single().placed && g.models[0].pos.x >= 0)
    }

    @Test fun theLastBatteryIsStillAskedForWhenNoModelIsLeft() {
        val g = undeployed(side(1, "silahdar"), side(0, "azeb-skirmisher"))
        var empty = 0
        Deployment.run(g, SeededRng(5), 0) { rem ->
            if (rem.isEmpty()) { empty++; DeployChoice.PlaceBattery(g.batteryAnchors(0).last()) }
            else DeployChoice.Place(rem.first(), Deployment.allowedCells(g, rem.first()).first())
        }
        assertEquals(1, empty); assertTrue(g.batteries.single().placed)
    }

    @Test fun gamesDeployedAtRandomHaveTheirBatteriesNearTheCrew() {
        for (seed in 1L..10L) {
            val g = Simulator.newGame(data, TestShared.cache, side(1, "silahdar", "azeb-skirmisher+jezzail", "azeb-skirmisher+jezzail"), side(1, "silahdar"), seed % 2 == 0L, SeededRng(seed))
            assertTrue(g.batteries.all { it.placed })
            for (b in g.batteries) assertTrue(b.cells.all { Deployment.inZone(g, b.owner, it) })
        }
    }

    @Test fun thePlayerDeploysABatteryOnTheTable() {
        val s = tc.engine.play.InteractiveSession(data, side(1, "silahdar"), side(0, "azeb-skirmisher"), seed = 3L)
        s.pace = 0.0; s.start()
        fun prompt(): tc.engine.play.Prompt { val end = System.currentTimeMillis() + 8000; while (s.prompt !is tc.engine.play.Prompt.Deploy && System.currentTimeMillis() < end) Thread.sleep(5); return s.prompt }
        val p = prompt() as tc.engine.play.Prompt.Deploy
        assertEquals(1, p.batteries); assertTrue(p.placesBattery(true)); assertFalse(p.placesBattery(false))
        val a = p.batteryAnchors.first()
        val snap = s.batterySnap(a.x + 1.1f, a.y + 0.9f)!!
        assertEquals(a, snap.to)
        s.deployBattery(a)
        val end = System.currentTimeMillis() + 8000
        while (s.view.batteries.isEmpty() && System.currentTimeMillis() < end) Thread.sleep(5)
        assertEquals(listOf(true), s.view.batteries.map { it.mine })
        assertTrue(a in s.view.batteries.single().cells)
        s.stopAndWait()
    }

    // ---------- firing (Sultanate p.21) ----------
    private class Where(val cell: (CellCard) -> Pos) : BloodChooser by NoChoice { override fun chooseCell(g: GameState, card: CellCard) = cell(card) }
    private fun m(side: Int, key: String, x: Int, y: Int) = Triple(side, key, Pos(x, y))
    /** A 64 by 16 table with side A's battery on cells 10-11, 5-6 (its centre at 11", 6"); the first model is active. */
    private fun game(vararg ms: Triple<Int, String, Pos>, terrain: Map<Pos, Terrain> = emptyMap(), heights: Map<Pos, Int> = emptyMap(), chooser: BloodChooser = NoChoice): GameState {
        val w = 64; val h = 16
        val b = Board(w, h, List(w * h) { terrain[Pos(it % w, it / w)] ?: Terrain.OPEN }, List(w * h) { heights[Pos(it % w, it / w)] ?: 0 })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = chooser; g.choosers[1] = chooser
        g.batteries += GameState.Battery(0); g.placeBattery(g.batteries[0], Pos(10, 5))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun shots(g: GameState) = g.legalActions().filterIsInstance<Action.Shoot>().filter { g.batteryOf(data.weapon(it.weaponId)) != null }
    private fun rolls(hit: Int = 5) = tc.engine.dice.ScriptedRng(List(2) { hit } + List(60) { 2 })

    @Test fun aModelWithinOneInchFiresTheBatteryWithAShootAction() {
        // p.21: "used once per Turn by a friendly model that is within 1" of it"; "The friendly model must take a Shoot ACTION"
        val g = game(m(0, "azeb-skirmisher", 9, 5), m(0, "azeb-skirmisher", 9, 7), m(1, "brazen-bull", 40, 6))
        val a = shots(g).single()
        g.apply(a, rolls())
        assertTrue(g.log!!.any { "fires the gun battery" in it }, g.log.toString())
        assertTrue(g.act.shot); assertTrue(shots(g).isEmpty())
        assertTrue(g.legalActions().none { it is Action.Move || it is Action.Dash || it is Action.Charge }, "it may not move in the same Activation")
        g.endActivation(); g.beginActivation(g.models[1])
        assertTrue(shots(g).isEmpty(), "once per Turn, whoever fires")
        g.endActivation(); g.startTurn(SeededRng(2)); g.beginActivation(g.models[1])
        assertEquals(1, shots(g).size, "and again in the next Turn")
        assertTrue(shots(game(m(0, "azeb-skirmisher", 7, 5), m(1, "brazen-bull", 40, 6))).isEmpty(), "more than 1\" away")
        assertTrue(shots(game(m(1, "azeb-skirmisher", 9, 5), m(0, "brazen-bull", 40, 6))).isEmpty(), "not the enemy's battery")
    }

    @Test fun aStrongModelMayNotMoveAfterFiringEither() {
        // "as long as the friendly model does not move as part of the same Activation": STRONG only lifts HEAVY
        val g = game(m(0, "brazen-bull", 8, 6), m(1, "brazen-bull", 40, 6))
        g.apply(shots(g).first(), rolls())
        assertTrue(g.legalActions().none { it is Action.Move || it is Action.Dash || it is Action.Charge || (it is Action.Cast && it.spell == "reposition") })
    }

    @Test fun aModelThatHasMovedCannotFireIt() {
        val g = game(m(0, "azeb-skirmisher", 9, 8), m(1, "brazen-bull", 40, 6))
        g.apply(Action.Move(Pos(9, 6)), SeededRng(1))
        assertTrue(g.gapToBattery(g.models[0], g.batteries[0]) <= 1.0); assertTrue(shots(g).isEmpty())
    }

    @Test fun anEnemyWithinOneInchOfTheModelOrTheBatteryStopsTheShot() {
        // "both the friendly model and the Grand Cannon are not within 1" of an enemy model"
        assertTrue(shots(game(m(0, "azeb-skirmisher", 9, 5), m(1, "azeb-skirmisher", 13, 6), m(1, "brazen-bull", 40, 6))).isEmpty(), "an enemy at the gun")
        assertTrue(shots(game(m(0, "azeb-skirmisher", 9, 5), m(1, "azeb-skirmisher", 8, 4), m(1, "brazen-bull", 40, 6))).isEmpty(), "an enemy at the crew")
        assertEquals(2, shots(game(m(0, "azeb-skirmisher", 9, 5), m(1, "azeb-skirmisher", 15, 6), m(1, "brazen-bull", 40, 6))).size)
    }

    @Test fun rangeAndSightAreTakenFromTheBattery() {
        // "Measure the range and check the Line of Sight using the Grand Cannon instead of the attacking model"
        val g = game(m(0, "azeb-skirmisher", 9, 5), m(1, "brazen-bull", 36, 5))
        val gun = data.weapon(tc.engine.data.BATTERY_SHOT + 0)
        assertTrue(g.shotGap(g.models[0], gun, g.models[1]) < g.apart(g.models[0], g.models[1]))
        assertEquals(tc.engine.rules.RangeBand.SHORT, g.attackContext(g.models[0], gun, g.models[1]).range, "24\" from the gun, more from the model")
        assertTrue(g.apart(g.models[0], g.models[1]) > 24)
        // 48" from the gun reaches a target the model itself is further from
        val far = game(m(0, "azeb-skirmisher", 9, 5), m(1, "azeb-skirmisher", 59, 5))
        assertTrue(far.apart(far.models[0], far.models[1]) > 48); assertEquals(1, shots(far).size)
        assertTrue(shots(game(m(0, "azeb-skirmisher", 9, 5), m(1, "azeb-skirmisher", 62, 5))).isEmpty(), "50\" from the gun")
        // a wall in front of the model hides nothing from the gun; one in front of the gun does
        val blind = game(m(0, "azeb-skirmisher", 9, 8), m(1, "azeb-skirmisher", 30, 2), terrain = (7..9).associate { Pos(11, it) to Terrain.WALL })
        blind.models[0].pos = Pos(9, 7)
        assertFalse(blind.sees(blind.models[0], blind.models[1]), "the crew is behind the wall"); assertEquals(1, shots(blind).size)
        assertTrue(shots(game(m(0, "azeb-skirmisher", 9, 7), m(1, "azeb-skirmisher", 30, 5), terrain = (0..15).associate { Pos(14, it) to Terrain.WALL })).isEmpty())
    }

    @Test fun theShotUsesTheCannonsProfile() {
        // "can then use the Grand Cannon as the Ranged Weapon for the attack using the profile above"; Unstoppable Object, p.21
        val g = game(m(0, "azeb-skirmisher", 9, 5), m(1, "brazen-bull", 30, 6))
        val ctx = g.attackContext(g.models[0], data.weapon(tc.engine.data.BATTERY_SHOT + 0), g.models[1])
        assertEquals("grand-cannon", ctx.weaponId); assertFalse(ctx.enforceLoadout)
        val spec = g.cache.get(ctx).first.spec
        assertTrue(spec.injMod >= 2, spec.toString())
        g.apply(shots(g).single(), rolls())
        assertTrue(g.log!!.any { "Unstoppable Object" in it }, g.log.toString()); assertTrue(g.models[1].pos.x > 30)
    }

    @Test fun anAlchemistsElementAppliesToTheShot() {
        // "if the model is an Alchemist, then its Mastery of the Elements ability will apply to the attack"
        val g = game(m(0, "jabirean-alchemist", 9, 5), m(1, "janissary", 30, 6))
        g.models[0].element = "FIRE"
        g.apply(shots(g).single(), rolls())
        val plain = game(m(0, "azeb-skirmisher", 9, 5), m(1, "janissary", 30, 6)); plain.apply(shots(plain).single(), rolls())
        assertEquals(plain.models[1].blood + 1, g.models[1].blood, g.log.toString())
    }

    // ---------- Reposition! (Sultanate p.21) ----------
    private fun push(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "reposition" }
    private fun bull(vararg more: Triple<Int, String, Pos>, terrain: Map<Pos, Terrain> = emptyMap(), chooser: BloodChooser = NoChoice) =
        game(m(0, "brazen-bull", 8, 6), *more, terrain = terrain, chooser = chooser).also { it.models[0].at = Pt(1000 - 125, 600) }

    @Test fun aBullPushesTheBatteryUpToItsMovement() {
        // "move the Brazen Bull in a straight line up to its Movement Characteristic, directly towards the Grand Cannon Gun Battery it is in contact with"
        val g = bull(m(1, "janissary", 50, 14))
        val before = g.models[0].at; val gun = g.batteries[0].centre
        g.apply(push(g).single(), SeededRng(1))
        val move = g.moveStat(g.models[0]) * Geometry.UNIT
        assertEquals(Pt(before.x + move, before.y), g.models[0].at, g.log.toString())
        assertEquals(Pt(gun.x + move, gun.y), g.batteries[0].centre)
        assertEquals(g.batteries[0].cells, g.board.pieces, "the ground it left is open again")
        assertTrue(push(g).isEmpty(), "it was the Move ACTION"); assertTrue(shots(g).isEmpty(), "and a model that moved does not fire")
        assertTrue(g.legalActions().none { it is Action.Move || it is Action.Charge })
    }

    @Test fun thePlayerMayStopShort() {
        val g = bull(m(1, "janissary", 50, 14), chooser = Where { it.options[1] })
        g.apply(push(g).single(), SeededRng(1))
        assertEquals(1300, g.batteries[0].centre.x); assertEquals(1075, g.models[0].at.x)
    }

    @Test fun bothStopWithinTwoInchesOfAModelOrHighTerrain() {
        // "pushes the Grand Cannon Gun Battery within 2" of another model or a terrain piece more than 1/2" high, both ... must stop moving"
        val wall = bull(m(1, "janissary", 50, 14), terrain = mapOf(Pos(16, 5) to Terrain.WALL))
        wall.apply(push(wall).single(), SeededRng(1))
        assertEquals(1300, wall.batteries[0].centre.x, "the gun's edge at 14\", the wall at 16\"")
        val friend = bull(m(0, "azeb-skirmisher", 17, 6), m(1, "janissary", 50, 14))
        friend.apply(push(friend).single(), SeededRng(1))
        assertEquals(1400, friend.batteries[0].centre.x, "a friend stops it as well")
        val edge = game(m(0, "brazen-bull", 8, 6), m(1, "janissary", 50, 14))
        assertTrue(edge.repositionSteps(edge.models[0], edge.batteries[0]).size <= edge.moveStat(edge.models[0]))
    }

    @Test fun onlyABullInContactAndOutOfMeleeCanReposition() {
        assertTrue(push(game(m(0, "azeb-skirmisher", 9, 6), m(1, "janissary", 50, 14))).isEmpty())
        assertTrue(push(game(m(0, "brazen-bull", 6, 6), m(1, "janissary", 50, 14))).isEmpty(), "not in contact")
        assertTrue(push(bull(m(1, "janissary", 7, 8))).isEmpty(), "within 1\" of an enemy it has no Move to give up")
        assertEquals(1, push(bull(m(1, "janissary", 50, 14))).size)
    }

    // ---------- the AI (Sultanate p.21) ----------
    private val ai = HeuristicAi(Personality.BALANCED)
    private fun pick(g: GameState) = ai.pickAction(g, g.legalActions(), SeededRng(3))

    @Test fun theAiFiresTheGunInsteadOfWalkingAwayFromIt() {
        // "as long as the friendly model does not move as part of the same Activation": moving gives the shot up
        val g = game(m(0, "azeb-skirmisher", 9, 5), m(1, "brazen-bull", 50, 6))
        val a = pick(g)
        assertTrue(a is Action.Shoot && g.batteryOf(data.weapon(a.weaponId)) != null, "$a")
    }

    @Test fun theAiSendsTheNearestShooterToTheGun() {
        val g = game(m(0, "azeb-skirmisher", 3, 5), m(0, "azeb-skirmisher", 0, 12), m(1, "brazen-bull", 50, 6))
        val gap = g.gapToBattery(g.models[0], g.batteries[0])
        val a = pick(g); assertTrue(a is Action.Move || a is Action.Dash, "$a")
        g.apply(a, SeededRng(5))
        assertTrue(g.gapToBattery(g.models[0], g.batteries[0]) <= 1 + Geometry.EPS, "from $gap\" to within 1\" (p.21): ${g.models[0].pos}")
    }

    @Test fun theAiPushesAGunThatHasNothingToShoot() {
        // the gun's 48" end just short of the enemy; a push brings it in range
        val far = bull(m(0, "azeb-skirmisher", 8, 9), m(1, "janissary", 63, 6))
        assertTrue(far.batteryTargets(far.batteries[0]).isEmpty())
        val a = pick(far); assertTrue(a is Action.Cast && a.spell == "reposition", "$a")
        far.apply(a, SeededRng(1))
        assertEquals(1, far.batteryTargets(far.batteries[0]).size)
        val near = pick(bull(m(0, "azeb-skirmisher", 8, 9), m(1, "janissary", 50, 6)))
        assertFalse(near is Action.Cast && near.spell == "reposition", "the gun has a target where it stands")
    }

    // ---------- the pictures ----------
    @Test fun theShotLeavesTheGunAndItsCrewStandsStill() {
        val g = game(m(0, "azeb-skirmisher", 9, 5), m(1, "brazen-bull", 40, 6))
        val seen = ArrayList<Motion.Strike>(); g.motion = { if (it is Motion.Strike) seen += it }
        g.apply(shots(g).single(), rolls())
        assertEquals(listOf<Pt?>(g.batteries[0].centre), seen.map { it.origin })
        val own = game(m(0, "azeb-skirmisher", 20, 5), m(1, "brazen-bull", 28, 6))
        own.motion = { if (it is Motion.Strike) seen += it }
        own.apply(own.legalActions().filterIsInstance<Action.Shoot>().first(), rolls())
        assertNull(seen.last().origin, "a model's own shot leaves the model")
    }

    @Test fun `Unstoppable Object - a survivor of the Mobile Grand Cannon is pushed D6 inches away (Rulebook p72)`() {
        fun thrown(key: String, weapon: String): Int {
            val g = bench(at(0, key, 5), at(1, "yeoman", 20))
            g.resolveAttack(g.models[0], data.weapon(weapon), g.models[1], tc.engine.dice.ScriptedRng(listOf(6, 6, 1, 1, 1, 1) + List(20) { 3 }))
            assertEquals(Status.ACTIVE, g.models[1].status)
            return g.models[1].pos.x - 20
        }
        assertEquals(3, thrown("brazen-bull+mobile-grand-cannon", "mobile-grand-cannon"))
        assertEquals(0, thrown("lieutenant+bolt-action-rifle", "bolt-action-rifle"))
    }
}
