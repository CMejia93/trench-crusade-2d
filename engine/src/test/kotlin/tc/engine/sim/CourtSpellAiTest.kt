package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** BUILDER-21: the AI casts the Court's Goetic Spells where they help and keeps its Sin Markers where they do not (Court of the Seven-Headed Serpent Compendium). */
class CourtSpellAiTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun open(w: Int = 40, h: Int = 12, vararg cover: Pos) = Board(w, h, List(w * h) { i -> if (Pos(i % w, i / w) in cover) Terrain.COVER else Terrain.OPEN })

    /** The first model is the active caster of side 0, with 4 Sin Markers; both sides are played by the balanced AI. */
    private fun game(vararg ms: Triple<Int, String, Pos>, board: Board = open(), sin: Int = 4, scenario: Scenario = Scenario.SKIRMISH, setUp: (GameState) -> Unit = {}): GameState {
        val slots = IntArray(2)
        val g = GameState(data, board, ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }, 5, cache, ArrayList(), scenario = scenario)
        for (s in 0..1) g.choosers[s] = HeuristicAi(Personality.BALANCED)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }
        g.models[0].sin = sin
        setUp(g)
        return g
    }

    /** Plays the caster's Activation as the AI would and returns the ACTIONS it took. */
    private fun activate(g: GameState): List<Action> {
        val ai = HeuristicAi(Personality.BALANCED); val rng = SeededRng(3); val out = ArrayList<Action>()
        while (!g.act.ended && !g.over && out.size < 30) { val a = ai.pickAction(g, g.legalActions(), rng); out += a; g.apply(a, rng) }
        return out
    }
    private fun List<Action>.cast(spell: String) = filterIsInstance<Action.Cast>().filter { it.spell == spell }

    @Test fun `Raining Blood marks enemies within 18 and the markers stay on them (p 9)`() {
        val g = game(Triple(0, "praetor+raining-blood", p(2, 5)), Triple(1, "yeoman", p(18, 3)), Triple(1, "yeoman", p(18, 5)), Triple(1, "yeoman", p(18, 7)))
        val did = activate(g).cast("raining-blood")
        assertEquals(listOf(3), did.map { it.cost })
        assertEquals(3, g.models.filter { it.side == 1 }.sumOf { it.blood }, "Blood Markers, not Sin Markers taken back (Mortal Suffering, p.6)")
    }
    @Test fun `Raining Blood is kept when no enemy can take another marker`() {
        val g = game(Triple(0, "praetor+raining-blood", p(2, 5)), Triple(1, "yeoman", p(18, 5))) { it.models[1].blood = 6 }
        assertTrue(activate(g).cast("raining-blood").isEmpty())
    }

    @Test fun `Greedy Hearts takes an enemy's Blessing Markers (p 21)`() {
        val g = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(1, "lieutenant", p(8, 5))) { it.turn = 4; it.models[1].blessing = 3 }
        assertEquals(1, activate(g).cast("greedy-hearts").size)
        assertEquals(0, g.models[1].blessing)
    }
    @Test fun `Greedy Hearts is not cast to move Sin Markers between friends`() {
        val g = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(0, "hell-knight", p(7, 5)), Triple(1, "yeoman", p(35, 5))) { it.turn = 4; it.models[1].sin = 3 }
        assertTrue(g.castOptions(g.models[0]).cast("greedy-hearts").isNotEmpty(), "it is offered")
        assertTrue(activate(g).cast("greedy-hearts").isEmpty())
    }

    @Test fun `What is Yours is Mine takes Blood Markers off a dearer friend, not off an enemy (p 29)`() {
        val caster = "hell-knight+what-is-yours-is-mine"
        val g = game(Triple(0, caster, p(5, 5)), Triple(0, "praetor+reinforced-armour", p(5, 8)), Triple(1, "yeoman", p(35, 5))) { it.models[1].blood = 3 }
        assertTrue(activate(g).cast("what-is-yours-is-mine").isNotEmpty())
        assertTrue(g.models[1].blood < 3)
        val foe = game(Triple(0, caster, p(5, 5)), Triple(1, "lieutenant", p(20, 5))) { it.models[1].blood = 3 }
        assertTrue(foe.castOptions(foe.models[0]).cast("what-is-yours-is-mine").isNotEmpty(), "it is offered")
        assertTrue(activate(foe).cast("what-is-yours-is-mine").isEmpty())
    }

    @Test fun `Charm of Acedia is cast right before an attack it makes certain (p 40)`() {
        val g = game(Triple(0, "praetor+charm-of-acedia", p(5, 5)), Triple(1, "lieutenant", p(6, 5)))
        val did = activate(g); val i = did.indexOfFirst { it is Action.Cast && it.spell == "charm-of-acedia" }
        assertTrue(i >= 0, "cast: $did")
        assertTrue(did[i + 1] is Action.Fight || did[i + 1] is Action.Shoot, "then attacks: $did")
        val far = game(Triple(0, "praetor+charm-of-acedia", p(1, 5)), Triple(1, "lieutenant", p(38, 5)))
        assertTrue(activate(far).cast("charm-of-acedia").isEmpty())
    }
    @Test fun `Charm of Acedia waits for the next Success Roll of the Activation (p 40)`() {
        val g = game(Triple(0, "praetor+charm-of-acedia", p(5, 5)), Triple(1, "lieutenant", p(30, 5)))
        g.apply(g.castOptions(g.models[0]).cast("charm-of-acedia").first(), SeededRng(1))
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first(), SeededRng(1))
        assertTrue(g.models[0].acedia, "a Move rolls no dice, so the charm is still there")
        g.apply(Action.End, SeededRng(1))
        assertFalse(g.models[0].acedia, "it lasts only for this Activation")
    }

    @Test fun `Coveted Position swaps a fighter with a friend nearer the enemy (p 29)`() {
        val g = game(Triple(0, "hell-knight+coveted-position", p(2, 5)), Triple(0, "wretched", p(13, 5)), Triple(1, "yeoman", p(24, 5)), Triple(1, "yeoman", p(24, 7)))
        assertEquals(1, activate(g).cast("coveted-position").size)
    }
    @Test fun `Coveted Position is kept when the other place is no better`() {
        val g = game(Triple(0, "hell-knight+coveted-position", p(14, 5)), Triple(0, "hell-knight", p(4, 5)), Triple(1, "yeoman", p(26, 5)))
        val ai = HeuristicAi(Personality.BALANCED)
        assertTrue(g.castOptions(g.models[0]).cast("coveted-position").isNotEmpty(), "it is offered")
        val before = g.models.map { it.at }
        assertFalse(ai.pickAction(g, g.legalActions(), SeededRng(3)).let { it is Action.Cast && it.spell == "coveted-position" })
        assertEquals(before, g.models.map { it.at }, "weighing the swap moves nobody")
    }

    @Test fun `Coveted Position takes an objective from an enemy that cannot be forced to move, a swap is no move (p 29, Rulebook p 15)`() {
        val prize = Scenario("t", "t", 5, false, objectives = listOf(p(13, 5)), vpPerObjectiveEachTurn = 2)
        for (enemy in listOf("yeoman", "yeoman+cloak-of-the-morningstar", "witchburner-antioch")) {
            val g = game(Triple(0, "hell-knight+coveted-position", p(2, 5)), Triple(1, enemy, p(13, 5)), scenario = prize) { it.act.movedOrCharged = true; it.act.dashed = true }
            val (caster, holder) = g.models
            assertEquals(1, activate(g).cast("coveted-position").size, enemy)
            assertEquals(listOf(p(13, 5), p(2, 5)), listOf(caster.pos, holder.pos), enemy)
        }
    }
    @Test fun `Coveted Position puts a friend that cannot be forced to move to use too (p 29, Rulebook p 15)`() {
        val g = game(Triple(0, "hell-knight+coveted-position", p(2, 5)), Triple(0, "wretched+cloak-of-the-morningstar", p(13, 5)), Triple(1, "yeoman", p(24, 5)), Triple(1, "yeoman", p(24, 7)))
        assertEquals(listOf(1), activate(g).cast("coveted-position").map { it.targetId }, "the friend")
    }

    @Test fun `Uncaring Gluttony eats dear Equipment, not a trifle (p 33)`() {
        val dear = game(Triple(0, "praetor+uncaring-gluttony", p(2, 5)), Triple(1, "lieutenant+medi-kit+musical-instrument", p(30, 5))) { it.act.movedOrCharged = true; it.act.dashed = true }
        assertEquals(listOf("musical-instrument"), activate(dear).cast("uncaring-gluttony").map { it.cmd })
        val trifle = game(Triple(0, "praetor+uncaring-gluttony", p(2, 5)), Triple(1, "yeoman+medi-kit", p(30, 5))) { it.act.movedOrCharged = true; it.act.dashed = true }
        assertTrue(trifle.castOptions(trifle.models[0]).cast("uncaring-gluttony").isNotEmpty(), "it is offered")
        assertTrue(activate(trifle).cast("uncaring-gluttony").isEmpty())
    }

    @Test fun `a friend that lies Down is Tortured for its Sin Marker, a standing one never (p 9)`() {
        fun tortures(down: Boolean) = activate(game(Triple(0, "yoke-fiend+torture-instrument", p(5, 5)), Triple(0, "wretched", p(6, 5)), Triple(1, "yeoman", p(38, 5))) { if (down) it.models[1].status = Status.DOWN }).cast("torture").size
        assertEquals(1, tortures(true))
        assertEquals(0, tortures(false))
    }
    @Test fun `Call of the Flesh is the last ACTION, against enemies that threaten the caster (p 25)`() {
        // RULES-15: 6 Sin Markers, so a Burning Inferno cast first leaves the 2 for the lure whatever its dice (Mortal Suffering no longer has to refill them)
        val g = game(Triple(0, "sorcerer+call-of-the-flesh", p(4, 5)), Triple(1, "mech-infantry+machine-gun", p(24, 5)), sin = 6)
        val did = activate(g)
        assertEquals("call-of-the-flesh", (did.last() as? Action.Cast)?.spell, "$did")
        val done = game(Triple(0, "sorcerer+call-of-the-flesh", p(4, 5)), Triple(1, "mech-infantry+machine-gun", p(24, 5))) { it.models[1].activated = true }
        assertTrue(activate(done).cast("call-of-the-flesh").isEmpty(), "nobody is left to lure this Turn")
    }

    @Test fun `Left-Hand Path takes the Hunter to the enemy (p 13)`() {
        val g = game(Triple(0, "hunter-left-hand-path", p(2, 5)), Triple(1, "yeoman", p(28, 5)), board = open(40, 12, p(22, 4), p(22, 5)))
        assertEquals(1, activate(g).cast("left-hand-path").size)
        assertTrue(cheb(g.models[0].pos, p(28, 5)) <= 12, "${g.models[0].pos}")
    }
    @Test fun `Left-Hand Path is not cast to go backwards`() {
        val g = game(Triple(0, "hunter-left-hand-path", p(18, 5)), Triple(1, "yeoman", p(30, 5)), board = open(40, 12, p(1, 4), p(1, 5)))
        assertTrue(activate(g).cast("left-hand-path").isEmpty())
    }

    @Test fun `Goetic Portal brings the Warlock to the enemy, and is kept when every place is alike (Mercenaries p 9)`() {
        val g = game(Triple(0, "goetic-warlock", p(4, 5)), Triple(1, "lieutenant", p(22, 5))) { it.act.dashed = true }   // no Risky Dash that could end the Activation first
        val did = activate(g)
        assertEquals(1, did.cast("goetic-portal").size, "$did")
        assertTrue(cheb(g.models[0].pos, p(22, 5)) < 13, "nearer than a Move alone: ${g.models[0].pos}")
        val idle = game(Triple(0, "goetic-warlock", p(3, 5)), Triple(1, "yeoman", p(38, 5))) { it.act.dashed = true; it.act.movedOrCharged = true }
        assertTrue(activate(idle).cast("goetic-portal").isEmpty())
    }

    @Test fun `Uncaring Gluttony takes a working Altar or Anqa Guard off the table, not one still carried (p 33)`() {
        fun altar(setUp: Boolean) = game(Triple(0, "praetor+uncaring-gluttony", p(2, 5)), Triple(1, "hell-knight+altar-of-torment", p(30, 5))) {
            it.act.movedOrCharged = true; it.act.dashed = true
            if (setUp) { val al = it.setUpPainEngine(it.models[1], false); al.cells = it.altarCells(p(32, 5)); it.board = it.board.withPieces(al.cells); al.sin = 2 }
        }
        val g = altar(true)
        assertEquals(listOf("altar-of-torment"), activate(g).cast("uncaring-gluttony").map { it.cmd })
        assertTrue(g.altars.isEmpty())
        assertTrue(activate(altar(false)).cast("uncaring-gluttony").none { it.cmd == "altar-of-torment" })
        val h = game(Triple(0, "praetor+uncaring-gluttony", p(2, 5)), Triple(1, "sultanate-sapper+anqa-guard", p(30, 5))) {
            it.act.movedOrCharged = true; it.act.dashed = true
            val c = it.altarCells(p(28, 5)); it.board = it.board.withPieces(c); it.anqaGuards[1] = c
        }
        assertEquals(listOf("anqa-guard"), activate(h).cast("uncaring-gluttony").map { it.cmd })
    }

    // ---- the AI's and the previews' branches no test ran (TEST-22) -----------------------------------------------------------------------------

    private fun offered(g: GameState, spell: String) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == spell }
    /** What the AI takes when its only choice besides ending the Activation is one of these casts. */
    private fun takes(g: GameState, spell: String): Action.Cast? =
        (HeuristicAi(Personality.BALANCED).pickAction(g, offered(g, spell) + Action.End, SeededRng(1)) as? Action.Cast)?.also { assertEquals(spell, it.spell, "$it") }

    @Test fun `Light of Samael is cast at an enemy in sight, with its odds to show (p17)`() {
        val g = game(Triple(0, "praetor+light-of-samael", p(5, 5)), Triple(1, "lieutenant", p(20, 5)))
        val cast = takes(g, "light-of-samael")
        assertEquals(1, cast?.targetId)
        assertTrue(g.samaelOdds(g.models[1]).pDownOrWorse.toDouble() > 0.0)
    }

    @Test fun `Exquisite Pain is aimed at an enemy, never at a friend (Lust p25)`() {
        val g = game(Triple(0, "praetor+exquisite-pain", p(5, 5)), Triple(1, "lieutenant", p(12, 5)), Triple(0, "wretched", p(8, 8)))
        assertEquals(1, takes(g, "exquisite-pain")?.targetId)
        val alone = game(Triple(0, "praetor+exquisite-pain", p(5, 5)), Triple(0, "wretched", p(8, 8)), Triple(1, "lieutenant", p(38, 0)), board = open(cover = arrayOf()))
        alone.models[2].status = Status.OUT
        assertTrue(offered(alone, "exquisite-pain").isNotEmpty(), "it is offered on the friend")
        assertEquals(null, takes(alone, "exquisite-pain"))
    }

    @Test fun `Dispassionate Gaze places 1 Blood Marker, 2 on a model that has Activated (p40)`() {
        for ((activated, markers) in listOf(false to 1, true to 2)) {
            val g = game(Triple(0, "hell-knight+dispassionate-gaze", p(5, 5)), Triple(1, "lieutenant", p(12, 5)))
            g.models[1].activated = activated
            val cast = assertNotNull(takes(g, "dispassionate-gaze"))
            val blood = object : BloodChooser by NoChoice { override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String) = false }
            for (side in 0..1) g.choosers[side] = blood
            g.apply(cast, ScriptedRng(List(12) { 6 }))
            assertEquals(markers, g.models[1].blood, "activated $activated")
        }
    }

    @Test fun `Fool's Reward - the AI shoots it, with its flamethrower attack to show (p21)`() {
        // friends beside the target keep the AI's Burning Inferno (which catches them) from being the better cast
        val g = game(Triple(0, "sorcerer+fools-reward", p(5, 5)), Triple(1, "yeoman", p(10, 5)), Triple(0, "praetor", p(11, 4)), Triple(0, "praetor", p(11, 6)))
        val cast = assertNotNull(takes(g, "fools-reward"))
        assertEquals("fools-reward-attack", g.castAttack(g.models[0], cast)?.weapon?.id)
    }

    @Test fun `Hellfire Spit - a Pit Locust with 2 Sin Markers spits at an enemy within 4 inches (p36)`() {
        val g = game(Triple(0, "pit-locust+hellfire-spit", p(5, 5)), Triple(1, "yeoman", p(8, 5)), sin = 2)
        val cast = assertNotNull(takes(g, "hellfire-spit"))
        assertTrue("FIRE" in g.castAttack(g.models[0], cast)!!.weapon.tags)
        assertTrue(offered(game(Triple(0, "pit-locust+hellfire-spit", p(5, 5)), Triple(1, "yeoman", p(8, 5)), sin = 1), "hellfire-spit").isEmpty())
    }

    @Test fun `Greedy Hearts - the preview lists the models above the Weregild Threshold (p21)`() {
        val g = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(1, "lieutenant", p(7, 5))) { it.turn = 4; it.models[1].blessing = 3 }
        val area = g.castArea(g.models[0], offered(g, "greedy-hearts").first())!!
        assertTrue(area.affected.any { it.model === g.models[1] && it.role == AreaRole.MARKERS })
    }

    @Test fun `Infanticide - a Wretched is given up only when a spell it pays for is worth casting (p31)`() {
        val g = game(Triple(0, "praetor+brand-of-moloch+raining-blood", p(5, 5)), Triple(0, "wretched", p(6, 5)), Triple(1, "yeoman", p(20, 5)), sin = 0)
        assertEquals(1, takes(g, "infanticide")?.targetId)
        val nothing = game(Triple(0, "praetor+brand-of-moloch", p(5, 5)), Triple(0, "wretched", p(6, 5)), Triple(1, "yeoman", p(20, 5)), sin = 0)
        assertEquals(null, takes(nothing, "infanticide"))
    }

    @Test fun `Mocking Reflection borrows an ACTION of an enemy within 1 inch (p31)`() {
        val g = game(Triple(0, "hell-knight+pyrite-mirror-pavise", p(5, 5)), Triple(1, "praetor+raining-blood", p(6, 5)))
        val cast = assertNotNull(takes(g, "mocking-reflection"))
        assertEquals(1, cast.targetId)
        assertTrue(offered(game(Triple(0, "hell-knight+pyrite-mirror-pavise", p(5, 5)), Triple(1, "praetor+raining-blood", p(16, 5))), "mocking-reflection").isEmpty())
    }

    @Test fun `Lotus Eater - cast only when the enemy can reach the caster with its Movement and the Charge Bonus (p42)`() {
        val g = game(Triple(0, "hell-knight+flower-of-lytos", p(5, 5)), Triple(1, "wretched", p(12, 5)))
        assertEquals(1, takes(g, "lotus-eater")?.targetId)
        val far = game(Triple(0, "hell-knight+flower-of-lytos", p(5, 5)), Triple(1, "wretched", p(17, 5)))
        assertTrue(offered(far, "lotus-eater").isNotEmpty())
        assertEquals(null, takes(far, "lotus-eater"))
    }

    @Test fun `Slavemaster - the Yoke Fiend is commanded to attack, with the Fiend as the attacker to show (p9)`() {
        val g = game(Triple(0, "praetor+slavemaster", p(3, 5)), Triple(0, "yoke-fiend", p(10, 5)), Triple(1, "lieutenant", p(11, 5)))
        val cast = assertNotNull(takes(g, "slavemaster"), "${offered(g, "slavemaster")}")
        assertTrue(cast.cmd.startsWith("fight:"), cast.cmd)
        assertEquals(g.models[1], g.castAttack(g.models[0], cast)?.attacker)
        assertEquals(null, g.castArea(g.models[0], cast), "a melee command has no area to draw")
    }

    @Test fun `Rend the World - taken against enemies on the line, the preview names the markers (p38)`() {
        val g = game(Triple(0, "hell-knight+spear-of-apollyon", p(5, 5)), Triple(1, "lieutenant", p(9, 5)), Triple(1, "lieutenant", p(13, 5)))
        val cast = assertNotNull(takes(g, "rend-the-world"))
        val area = g.castArea(g.models[0], cast)!!
        assertEquals(setOf(0, 1, 2), area.affected.filter { it.role == AreaRole.LINE }.map { it.model.id }.toSet())
        assertTrue(g.areaOdds(g.models[0], null, area, cast = cast).all { it.note.isNotEmpty() })
    }

    @Test fun `Too Proud to Fall - 2 Sin Markers keep the caster standing when taken Down (p17)`() {
        fun struck(sin: Int): ModelState {
            val g = game(Triple(0, "yeoman+sword-axe", p(5, 5)), Triple(1, "praetor+too-proud-to-fall", p(6, 5)), sin = 0) { it.models[1].sin = sin }
            g.resolveAttack(g.models[0], data.weapon("sword-axe"), g.models[1], ScriptedRng(listOf(6, 6, 6, 6) + List(20) { 6 }))
            return g.models[1]
        }
        val (kept, fell) = struck(6) to struck(0)
        assertEquals(Status.DOWN, fell.status, "the roll takes it Down")
        assertEquals(Status.ACTIVE, kept.status)
    }

    @Test fun `Goetic Portal weighs taking an adjacent model along (Mercenaries p 9)`() {
        val g = game(Triple(0, "goetic-warlock", p(4, 5)), Triple(1, "yeoman", p(4, 6)), Triple(1, "lieutenant", p(22, 5))) { it.act.dashed = true }
        assertTrue(offered(g, "goetic-portal").any { it.targetId == 1 }, "the adjacent enemy can be taken along")
        takes(g, "goetic-portal")
    }

    @Test fun `Undo Creation is cast on a piece that enemies stand by and not on one friends stand by`() {
        val woods = Board(40, 12, List(480) { i -> if (i % 40 in 14..16 && i / 40 in 4..6) Terrain.COVER else Terrain.OPEN })
        val g = game(Triple(0, "praetor+undo-creation", p(5, 5)), Triple(1, "lieutenant", p(17, 4)), Triple(1, "lieutenant", p(17, 6)), board = woods)
        assertNotNull(takes(g, "undo-creation"), "${offered(g, "undo-creation")}")
        val friends = game(Triple(0, "praetor+undo-creation", p(5, 5)), Triple(0, "wretched", p(17, 4)), Triple(0, "wretched", p(17, 6)), Triple(1, "lieutenant", p(38, 11)), board = woods)
        assertEquals(null, takes(friends, "undo-creation"))
    }

    @Test fun `Eater of the Flesh takes off a Blood Marker for each one the melee attack places (p 33)`() {
        fun marks(att: String, def: String): Int {
            val g = game(Triple(0, att, p(5, 5)), Triple(1, def, p(6, 5)), sin = 0)
            g.models[0].blood = 2
            g.choosers[0] = object : BloodChooser by NoChoice { override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String) = false }
            g.resolveAttack(g.models[0], g.fightWeapons(g.models[0]).first(), g.models[1], ScriptedRng(listOf(6, 6) + List(40) { 3 }))
            return g.models[0].blood
        }
        assertTrue(marks("pit-locust+eater-of-the-flesh", "yeoman") < 2)
        assertEquals(2, marks("pit-locust", "yeoman"))
    }

    @Test fun `Divine Judgement is weighed by the computer and shows its attack (Mercenaries p6)`() {
        val g = game(Triple(0, "witchburner-antioch", p(5, 5)), Triple(1, "lieutenant", p(17, 5)))
        val cast = assertNotNull(takes(g, "divine-judgement"), "${offered(g, "divine-judgement")}")
        assertEquals(cast.targetId, g.castAttack(g.models[0], cast)?.target?.id)
    }

    @Test fun `Devour the Guilty on a friend needs no Risky Success Roll (Mercenaries p14)`() {
        val g = game(Triple(0, "sin-eater", p(5, 5)), Triple(0, "wretched", p(6, 5)), Triple(1, "lieutenant", p(30, 5)))
        g.apply(offered(g, "devour-the-guilty").single { it.targetId == 1 }, ScriptedRng(List(20) { 1 }))
        assertFalse(g.act.ended, "a Failure on a friend does not end the Activation")
        assertEquals(Status.ACTIVE, g.models[1].status)
    }

    @Test fun `Slavemaster moves a Yoke Fiend toward the enemy (p9)`() {
        val g = game(Triple(0, "praetor+slavemaster", p(3, 5)), Triple(0, "yoke-fiend", p(10, 5)), Triple(1, "lieutenant", p(30, 5)))
        g.apply(offered(g, "slavemaster").first { it.cmd == "move" }, SeededRng(1))
        assertTrue(g.models[1].pos.x > 10, "${g.models[1].pos}")
    }

    /** A Slavemaster Move Command to the cell [pick] chooses; returns the cells its player was offered. */
    private fun commanded(g: GameState, pick: (List<Pos>) -> Pos): List<Pos> {
        var cells = emptyList<Pos>()
        g.choosers[0] = object : BloodChooser by NoChoice {
            override fun commandAction(g: GameState, by: ModelState, f: ModelState, command: Command, legal: List<Action>): Action {
                assertEquals("Slavemaster", g.act.commandRule); assertEquals(Command.MOVE, command); assertTrue(legal.all { it is Action.Move || it is Action.End }, "$legal")
                cells = legal.filterIsInstance<Action.Move>().map { it.to }; return Action.Move(pick(cells))
            }
        }
        g.apply(offered(g, "slavemaster").single { it.cmd == "move" }, SeededRng(1))
        return cells
    }

    @Test fun `Slavemaster - the Move Command is a Move ACTION to the cell its player picks, and the Yoke Fiend can still be Activated (p9) - RULES-36`() {
        val g = game(Triple(0, "praetor+slavemaster", p(3, 5)), Triple(0, "yoke-fiend", p(10, 5)), Triple(1, "lieutenant", p(30, 5)))
        val motions = ArrayList<Motion>(); g.motion = { motions += it }
        val cells = commanded(g) { it.first { c -> c == p(10, 8) } }
        assertEquals(p(10, 8), g.models[1].pos)
        assertTrue(cells.size > 20, "$cells")
        assertTrue(motions.any { it is Motion.Travel }, "it walks there: $motions")
        assertEquals(g.models[0], g.active); assertFalse(g.act.ended); assertFalse(g.models[1].activated)
    }

    @Test fun `Slavemaster - an engaged Yoke Fiend can be moved, as in a Move ACTION of its own (p9) - RULES-36`() {
        val g = game(Triple(0, "praetor+slavemaster", p(3, 5)), Triple(0, "yoke-fiend", p(10, 5)), Triple(1, "lieutenant", p(11, 5)))
        val cells = commanded(g) { it.first() }
        assertTrue(cells.isNotEmpty() && g.models[1].pos == cells.first())
        for (c in cells) { g.models[1].pos = c; assertTrue(g.near(g.models[1], g.models[2]), "$c leaves the enemy") }
    }

    @Test fun `Slavemaster - the commanded Move sets off a mine on its way (p9) - RULES-36`() {
        val g = game(Triple(0, "praetor+slavemaster", p(3, 5)), Triple(0, "yoke-fiend", p(10, 5)), Triple(1, "lieutenant", p(30, 5)))
        g.mines += GameState.Mine((0 until 12).map { p(13, it) }.toSet(), 2)
        commanded(g) { it.maxBy { c -> c.x } }
        assertTrue(g.mines.isEmpty(), "the mine went off")
        assertEquals(g.models[0], g.active)
    }

    @Test fun `Gift of the Sacrament and Day of His Wrath are weighed by the computer`() {
        val g = game(Triple(0, "lazarist-prophet", p(5, 5)), Triple(0, "leper-pilgrim", p(8, 5)), Triple(1, "lieutenant", p(30, 5)))
        g.models[1].blood = 3
        assertEquals(1, takes(g, "gift-of-the-sacrament")?.targetId)
        val day = game(Triple(0, "war-prophet+day-of-his-wrath", p(5, 5)), Triple(1, "lieutenant", p(7, 5)))
        assertNotNull(takes(day, "day-of-his-wrath"), "${offered(day, "day-of-his-wrath")}")
    }

    @Test fun `Enforced Orthodoxy - a Failure ends the Activation and nobody stands (p10)`() {
        val g = game(Triple(0, "castigator", p(3, 3)), Triple(0, "stigmatic-nun", p(6, 3)), Triple(1, "lieutenant", p(28, 6)))
        g.models[1].status = Status.DOWN
        g.apply(Action.Cast("enforced-orthodoxy"), ScriptedRng(listOf(1, 1, 1)))
        assertEquals(Status.DOWN, g.models[1].status)
        assertTrue(g.act.ended)
    }

    @Test fun `Cloud of Gas is weighed by the computer (p16)`() {
        val cloud = game(Triple(0, "anchorite-shrine+anchorite-armoury+gas-censer", p(5, 5)), Triple(1, "yeoman", p(9, 4)), Triple(1, "yeoman", p(9, 6)))
        assertNotNull(takes(cloud, "cloud-of-gas"), "${offered(cloud, "cloud-of-gas")}")
    }

    @Test fun `Grind to Dust strikes a Down enemy, and the computer weighs it (p17) - RULES-28`() {
        val g = game(Triple(0, "anchorite-shrine+anchorite-armoury+piston-legs", p(5, 5)), Triple(1, "yeoman", p(7, 5))) { it.models[1].status = Status.DOWN }
        val cast = assertNotNull(takes(g, "grind-to-dust"), "${offered(g, "grind-to-dust")}")
        g.apply(cast, ScriptedRng(List(40) { 6 }))
        assertEquals(Status.OUT, g.models[1].status)
    }
}
