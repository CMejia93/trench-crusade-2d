package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.noPause
import tc.engine.sim.Deployment
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Heretic Naval Raiders Compendium V1.1 (pp.11-46): the faction, its Armoury and Battlekit, its seven entries, the HERETIC Mercenaries and the two
 * sample warbands (The Drowning of Innocence, 700 ducats each). Audit: docs/naval-raiders-audit-v1.1.md.
 */
class NavalRaidersV11Test {
    private val data = GameData.loadBundled()
    private val F = "Heretic Naval Raiders"
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private val captain = key("heretic-captain", "sword-axe", "pistol")
    private fun errs(vararg m: Pair<String, Int>, lead: String = captain) =
        Rosters.validate(data, Roster("t", mapOf(lead to 1, *m), 2000, null, 30)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(vararg m: Pair<String, Int>) = assertEquals(emptyList(), errs(*m))
    private fun bad(text: String, vararg m: Pair<String, Int>) { val e = errs(*m); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun price(k: String) = data.totalCost(data.model(k))
    private fun glory(k: String) = data.gloryCost(data.model(k))
    private fun allowed(k: String) = Rosters.options(data, Roster("t", mapOf(captain to 1, k to 1), 2000, null, 30), k).filter { it.allowed }.map { it.id }

    @Test fun `the faction is Fallen HERETIC with its entries at their printed prices (pp20-34)`() {
        assertTrue(WarbandRules.faction(F)!!.rules.isNotEmpty())
        val ids = listOf("heretic-captain", "abyssal-commando", "drowned-chorister", "heretic-raider", "naval-wretched", "anointed-heretic-raider", "sea-hag")
        assertEquals(listOf(80, 90, 65, 30, 25, 95, 100), ids.map { price(key(it)) })
        for (id in ids) { assertEquals(F, data.models.getValue(id).faction); assertTrue("HERETIC" in data.models.getValue(id).keywords, id) }
        assertEquals(listOf(1, 1, 1, null, null, 2, 1), ids.map { data.models.getValue(it).max })
        assertTrue(Rosters.validate(data, Roster("t", mapOf(key("heretic-raider", "sword-axe") to 1), 2000, null, 0)).any { "1 Heretic Captain" in it.text })
        assertEquals(-2, data.model(key("anointed-heretic-raider")).let { d -> -(d.gear.sumOf { g -> data.rules[g]?.effects?.filter { it.stat == tc.engine.data.Stat.ARMOUR }?.sumOf { it.amount } ?: 0 }) })
        assertTrue("infernal-bomb" in data.models.getValue("sea-hag").weapons)
    }

    @Test fun `sample list Beachhead Assault Doctrine - 700 ducats (pp41-43)`() {
        val list = listOf(
            key("heretic-captain", "submachine-gun", "sacrificial-blade", "trench-shield", "reinforced-armour", "combat-helmet", "infernal-brand") to 188,
            key("drowned-chorister", "sacrificial-blade", "sword-axe", "standard-armour", "combat-helmet") to 112,
            key("heretic-raider", "submachine-gun", "bayonet", "combat-helmet", "naval-legionnaire-ranged") to 72,
            key("heretic-raider", "bolt-action-rifle", "bayonet", "combat-helmet") to 47,
            key("anointed-heretic-raider", "machine-gun", "great-sword-axe", "combat-helmet") to 162,
        )
        for ((k, p) in list) assertEquals(p, price(k), k)
        val models = mapOf(list[0].first to 1, list[1].first to 1, list[2].first to 2, list[3].first to 2, list[4].first to 1)
        assertEquals(700, Rosters.cost(data, Roster("t", models, 700, null, 0)))
        assertEquals(emptyList(), Rosters.validate(data, Roster("t", models, 700, null, 0)).filter { it.severity == Severity.ERROR }.map { it.text })
    }

    @Test fun `sample list Assassination Force Doctrine - 700 ducats (pp44-46)`() {
        val list = listOf(
            key("heretic-captain", "pistol", "wreckers-torch", "reinforced-armour", "combat-helmet", "infernal-brand") to 151,
            key("drowned-chorister", "sacrificial-blade", "trench-shield", "standard-armour", "combat-helmet") to 118,
            key("heretic-raider", "submachine-gun", "sword-axe", "trench-club", "combat-helmet", "unseen-advance", "naval-legionnaire-melee") to 87,
            key("heretic-raider", "boarding-axe", "sword-axe", "gas-grenade", "combat-helmet", "unseen-advance", "naval-legionnaire-melee") to 79,
            key("heretic-raider", "semi-automatic-rifle", "bayonet", "combat-helmet") to 52,
            key("heretic-raider", "grenade-launcher", "trench-knife", "combat-helmet") to 66,
            key("anointed-heretic-raider", "automatic-shotgun", "great-sword-axe", "trench-shield", "combat-helmet", "unseen-advance") to 147,
        )
        for ((k, p) in list) assertEquals(p, price(k), k)
        val r = Roster("t", list.associate { it.first to 1 }, 700, null, 0)
        assertEquals(700, Rosters.cost(data, r))
        assertEquals(emptyList(), Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text })
        assertTrue("INFILTRATOR" in data.model(list[2].first).keywords)
    }

    @Test fun `Armoury prices that differ from the Heretic Legions (p12)`() {
        assertEquals(50, price(key("heretic-raider", "machine-gun")) - 30)
        assertEquals(40, data.itemCost("Heretic Legions", "machine-gun"))
        assertEquals(25, price(key("heretic-raider", "submachine-gun")) - 30); assertEquals(0, glory(key("heretic-raider", "submachine-gun")))
        assertEquals(2, glory(key("heretic-trooper", "submachine-gun")))
        assertEquals(5, price(key("heretic-raider", "shovel-kit")) - 30)
        assertEquals(3, glory(key("heretic-raider", "anti-materiel-rifle-hl")))
        bad("limit 1", key("heretic-raider", "machine-gun") to 2)
        bad("limit 3", key("heretic-raider", "hellbound-soul-contract") to 4)
        bad("limit 1", key("heretic-raider", "incendiary-ammunition", "pistol") to 2)
        bad("cannot take", key("drowned-chorister", "hellbound-soul-contract") to 1)
        bad("cannot take", key("heretic-raider", "reinforced-armour") to 1)
        bad("cannot take", key("heretic-raider", "wreckers-torch") to 1)
        bad("cannot take", key("heretic-raider", "silenced-pistol") to 1)
        bad("not in the Heretic Naval Raiders", key("heretic-raider", "tormentor-chain") to 1)
        bad("not in the Heretic Naval Raiders", key("heretic-raider", "automatic-pistol") to 1)
    }

    @Test fun `Naval Raiders Battlekit (pp15-18)`() {
        assertEquals(10, data.itemCost(F, "boarding-axe")); assertEquals(20, data.itemCost(F, "hull-drill")); assertEquals(15, data.itemCost(F, "wreckers-torch"))
        assertEquals(10, data.itemCost(F, "shark-tooth-talisman")); assertTrue("NEGATE FEAR" in data.rule("shark-tooth-talisman").tags)
        ok(key("abyssal-commando", "hull-drill", "silenced-pistol") to 1); ok(key("abyssal-commando", "tartarus-claws") to 1)
        bad("cannot take", key("heretic-raider", "hull-drill") to 1)
        bad("cannot take", key("drowned-chorister", "tartarus-claws") to 1)
        val three = errs(key("drowned-chorister", "sacrificial-blade") to 1, key("abyssal-commando", "sacrificial-blade") to 1, lead = key("heretic-captain", "sacrificial-blade"))
        assertTrue(three.any { "limit 2" in it }, "$three")
    }

    @Test fun `entry Battlekit sentences (pp22-33)`() {
        bad("Silenced Pistols", key("abyssal-commando", "pistol") to 1)
        bad("Gas Grenades", key("abyssal-commando", "frag-grenade") to 1)
        ok(key("abyssal-commando", "silenced-pistol", "gas-grenade") to 1)
        bad("up to 10 ducats", key("naval-wretched", "semi-automatic-rifle") to 1)
        bad("at least 1 Weapon", key("naval-wretched") to 1)
        bad("cannot have other Armour", key("anointed-heretic-raider", "standard-armour") to 1)
        bad("cannot have Ranged Weapons or Grenades", key("sea-hag", "frag-grenade") to 1)
        ok(key("sea-hag", "trench-knife", "infernal-mine") to 1)
        assertEquals(110, price(key("sea-hag", "infernal-mine")))
        assertEquals(75, price(key("drowned-chorister", "leviathan-bell")))
    }

    @Test fun `Legionnaires and Unseen Advance (pp11, 27)`() {
        val r = key("heretic-raider", "sword-axe", "naval-legionnaire-ranged"); val m = key("heretic-raider", "sword-axe", "naval-legionnaire-melee")
        assertEquals(1, data.model(r).ranged); assertEquals(1, data.model(m).melee); assertEquals(44, price(m))
        ok(r to 1, m to 1, key("heretic-raider", "sword-axe") to 2)
        bad("no more Legionnaires", r to 2, key("heretic-raider", "sword-axe") to 1)
        bad("either its Ranged or its Melee", key("heretic-raider", "sword-axe", "naval-legionnaire-ranged", "naval-legionnaire-melee") to 1, key("heretic-raider", "sword-axe") to 1)
        val u = key("heretic-raider", "sword-axe", "unseen-advance")
        assertEquals(44, price(u)); assertTrue("INFILTRATOR" in data.model(u).keywords)
        ok(u to 3); bad("limit 3", u to 4)
        bad("without the ELITE Keyword", key("drowned-chorister", "unseen-advance") to 1)
        assertTrue("unseen-advance" in allowed(key("heretic-raider", "sword-axe")))
        assertFalse("unseen-advance" in allowed(key("drowned-chorister")))
        assertFalse("legionnaire-melee" in allowed(key("heretic-raider", "sword-axe")))
    }

    @Test fun `Abyssal Armour is an upgrade of bought Reinforced Armour (p22)`() {
        ok(key("abyssal-commando", "reinforced-armour", "abyssal-armour", "silenced-pistol") to 1)
        bad("upgrade of Reinforced Armour", key("abyssal-commando", "abyssal-armour", "silenced-pistol") to 1)
        assertEquals(90 + 40 + 5 + 15, price(key("abyssal-commando", "reinforced-armour", "abyssal-armour", "silenced-pistol")))
    }

    @Test fun `the HERETIC Mercenaries can be hired`() {
        ok(key("goetic-warlock-naval") to 1)
        assertEquals(4, glory(key("goetic-warlock-naval")))
        assertEquals(F, data.models.getValue("sin-eater-naval").faction)
    }

    /** APP-228: a Raider that infiltrated would show it. Unseen Advance (p11) gives the INFILTRATOR Keyword; without it a Raider is set up in its Deployment Zone. */
    @Test fun `in every template only Unseen Advance makes a Raider an INFILTRATOR (p11)`() {
        val templates = Templates.all(data).filter { it.id.startsWith("naval-") }
        var with = 0; var without = 0
        for ((i, t) in templates.withIndex()) {
            val s = InteractiveSession(data, Rosters.warband(data, t.roster(), "You"), Rosters.warband(data, t.roster(), "AI"), Scenario.SKIRMISH, 100L + i).noPause()
            val asked = CountDownLatch(1); val errors = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
            s.listener = { p ->
                if (p is Prompt.Deploy && asked.count > 0) {
                    try {
                        val zone = Deployment.zoneCells(s.state, 0).toSet()
                        for (m in s.state.models) {
                            val unseen = "unseen-advance" in m.def.abilities
                            if (!unseen && "heretic-raider" !in m.def.id) continue
                            assertEquals(unseen, "INFILTRATOR" in s.view.models.first { it.id == m.id }.keywords, "${t.id}: ${m.def.id}")
                            if (unseen) with++ else { without++; if (m.side == 0) assertTrue(Deployment.allowedCells(s.state, m).all { it in zone }, "${t.id}: ${m.def.id}") }
                        }
                    } catch (e: Throwable) { errors += e }
                    asked.countDown()
                }
            }
            s.start()
            val ok = asked.await(20, TimeUnit.SECONDS)
            s.stopAndWait()
            errors.firstOrNull()?.let { throw it }
            assertTrue(ok, "${t.id}: no deployment")
        }
        assertTrue(with > 0 && without > 0, "$with with, $without without")
    }

    /**
     * TEST-20: the AI's whole deployment on the Town Square, as the app plays it. Only INFILTRATOR sets a Naval model up outside its Deployment Zone
     * (Rulebook p.77), and the sheet shows the Keyword on every model that stands there.
     */
    @Test fun `the AI sets up only INFILTRATORS outside its Deployment Zone (Rulebook p77)`() {
        val templates = Templates.all(data).filter { it.id.startsWith("naval-") }
        val foe = Templates.all(data).first { it.faction == "New Antioch" && it.variant == null }
        val table = Scenario.SKIRMISH.withMap(tc.engine.sim.Places.townSquare).onOneTable()
        val wrong = ArrayList<String>(); var ahead = 0; var raiders = 0
        for ((i, t) in templates.withIndex()) for (ai in 0..1) for (seed in 1L..5L) {
            val case = "${t.id}, side $ai, seed $seed"
            val s = InteractiveSession(data, Rosters.warband(data, foe.roster(), "You"), Rosters.warband(data, t.roster(), "AI"), table, 1000L * i + seed, 1 - ai).noPause()
            // where each model was set up, read when the first model is Activated or you are first asked, before the AI can move
            val at = AtomicReference<Map<Int, Pos>>()
            fun read() { if (at.get() == null) at.set(s.state.models.filter { it.side == ai && it.onTable }.associate { it.id to it.pos }) }
            val motion = s.state.motion
            s.state.motion = { read(); motion?.invoke(it) }
            val asked = CountDownLatch(1)
            s.listener = { p ->
                when (p) {
                    is Prompt.Deploy -> s.deployRest()
                    Prompt.Starting, Prompt.Watching -> {}
                    else -> { read(); asked.countDown() }
                }
            }
            s.start()
            val ok = asked.await(20, TimeUnit.SECONDS)
            val view = s.view.models.associateBy { it.id }
            s.stopAndWait()
            assertTrue(ok && at.get() != null, "$case: no first Turn, stuck at ${s.prompt::class.simpleName}")
            assertEquals(s.state.models.count { it.side == ai }, at.get().size, "$case: not every model was set up")
            for ((id, pos) in at.get()) {
                val m = view.getValue(id)
                val inZone = Deployment.inZone(s.state, ai, pos)
                if (!inZone) ahead++
                if (m.modelId == "heretic-raider" && "INFILTRATOR" !in m.keywords) raiders++
                if (!inZone && "INFILTRATOR" !in m.keywords) wrong += "$case: ${m.name} at $pos, keywords ${m.keywords}"
            }
        }
        assertEquals(emptyList(), wrong, "set up outside the zone without INFILTRATOR")
        assertTrue(ahead > 0 && raiders > 0, "$ahead ahead, $raiders Raiders without INFILTRATOR")
    }
}
