package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.data.ModelInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Lists the books sell as a class of their own carry `CLASS:<tag>` and are grouped, counted and priced as printed (docs/agent-reference.md). */
class PowerClassTest {
    private val data = GameData.loadBundled()
    private fun errs(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun cls(id: String) = PowerClass.of(data, id)
    private fun with(key: String, vararg ids: String) = ids.fold(key) { k, id -> Rosters.withKit(data, k, id) }

    @Test fun `Proud Defiance and Wounded Pride are Goetic Powers in the Sorcerer's 3 slots (Court pp6, 11, 17)`() {
        // "Goetic Powers are divided into Goetic Abilities and Goetic Spells" (p.6); Pride: "Proud Defiance | 15 | Ability | ELITE only", "Wounded Pride | 10 | ELITE only" (p.17)
        for (id in listOf("proud-defiance", "wounded-pride", "light-of-samael", "too-proud-to-fall")) {
            assertEquals(PowerClass.GOETIC, cls(id), id); assertTrue(PowerClass.boughtGoetic(data, id), id)
        }
        assertEquals(15, data.rule("proud-defiance").cost); assertEquals(10, data.rule("wounded-pride").cost)
        val sorcerer = Rosters.bareKey(data, "sorcerer")
        val r = Roster("pride", mapOf(sorcerer to 1, Rosters.bareKey(data, "yoke-fiend") to 2), 1000, "pride", 10)
        val offered = Rosters.options(data, r, sorcerer).filter { it.allowed }.map { it.id }
        assertTrue("proud-defiance" in offered && "wounded-pride" in offered, "$offered")
        // the Sorcerer "has the Burning Inferno Goetic Spell and can have up to 3 additional Goetic Powers" (p.11)
        val three = with(sorcerer, "proud-defiance", "wounded-pride", "light-of-samael")
        assertTrue(errs(r.copy(models = mapOf(three to 1, Rosters.bareKey(data, "yoke-fiend") to 2))).none { "Goetic" in it })
        val four = with(three, "too-proud-to-fall")
        assertTrue(errs(r.copy(models = mapOf(four to 1, Rosters.bareKey(data, "yoke-fiend") to 2))).any { "4 Goetic Powers but only 3 allowed" in it })
        // and once three are taken, a fourth Goetic Ability is no longer offered
        val r3 = r.copy(models = mapOf(with(sorcerer, "too-proud-to-fall", "wounded-pride", "light-of-samael") to 1, Rosters.bareKey(data, "yoke-fiend") to 2))
        assertFalse(Rosters.options(data, r3, with(sorcerer, "too-proud-to-fall", "wounded-pride", "light-of-samael")).any { it.id == "proud-defiance" && it.allowed })
    }

    @Test fun `innate Goetic Powers are Goetic but take no slot (Court pp11-13, Mercenaries p13)`() {
        for (id in listOf("burning-inferno", "blood-magic", "left-hand-path", "oracle-beast-cloak", "shadow-walker", "necrotic-gaze", "goetic-portal")) {
            assertEquals(PowerClass.GOETIC, cls(id), id); assertFalse(PowerClass.boughtGoetic(data, id), id)
        }
        // the profile shows Burning Inferno as printed, under the Goetic Powers heading in the sidebar
        val inferno = ModelInfo.profile(data, data.models.getValue("sorcerer")).first { it.name.startsWith("Burning Inferno") }
        assertEquals("Goetic Powers", inferno.group)
    }

    @Test fun `every purchasable Court Goetic Power is in the class, 28 in all (Court pp9, 17, 21, 25, 29, 33, 37, 40)`() {
        val bought = data.rules.values.filter { PowerClass.boughtGoetic(data, it.id) }.map { it.id }.toSet()
        assertEquals(28, bought.size, "$bought")
        // Goetic Abilities included, not only the spells
        assertTrue(setOf("infernal-challenge", "body-of-gold", "forbidden-pleasures", "meat-shield", "belly-of-the-beast", "eater-of-the-flesh",
            "blind-rage", "charge-of-hatred", "daemonium-meridianum", "proud-defiance", "wounded-pride").all { it in bought })
        assertEquals(1, PowerClass.GOETIC.quartermasterGlory)
    }

    @Test fun `the Sultanate and Black Grail lists are classes of their own (Sultanate pp17, 22, 25, Grail pp11, 13)`() {
        fun ids(c: PowerClass) = data.rules.values.filter { PowerClass.of(it.tags) == c }.map { it.id }.toSet()
        assertEquals(setOf("secret-medicine", "secret-cartography", "secret-takwin", "secret-chemistry", "secret-philosophy"), ids(PowerClass.SECRET))
        assertEquals(setOf("hallucinogen-disguise", "mirage-of-time", "secret-paths", "thunderbolt-of-alamut"), ids(PowerClass.ART))
        assertEquals(15, ids(PowerClass.FORMULA).size)
        assertEquals(setOf("bolgias-gut", "hellfly-host", "leech-grip", "tapeworm-throng"), ids(PowerClass.GRAIL_STRAIN))
        assertTrue(setOf("knight-companion-ranged", "knight-companion-melee", "knight-rotten-cross", "plague-almoner").all { it in ids(PowerClass.PLAGUE_RANK) })
        for (c in PowerClass.entries.filter { it != PowerClass.GOETIC }) assertEquals(0, c.quartermasterGlory, c.name)
        // the class limits still hold: one Plague Knight Rank (p.11)
        val pk = with(Rosters.bareKey(data, "plague-knight"), "knight-companion-ranged", "plague-almoner")
        val r = Roster("bg", mapOf(pk to 1, Rosters.bareKey(data, "grail-thrall") to 1), 1000, null, 10)
        assertTrue(errs(r).any { "only one Plague Knight Rank" in it }, "${errs(r)}")
    }

    @Test fun `the Quartermaster Glory per class is pinned (Court p6, campaign only)`() {
        // BUILD-1: "+1 Glory per model" for a Goetic Power gained in the Quartermaster Step (Court p.6); the other books add nothing. There is no
        // campaign mode yet, so it is not charged; this keeps the data from drifting until there is one.
        assertEquals(mapOf(PowerClass.GOETIC to 1, PowerClass.SECRET to 0, PowerClass.ART to 0, PowerClass.FORMULA to 0, PowerClass.GRAIL_STRAIN to 0, PowerClass.PLAGUE_RANK to 0),
            PowerClass.entries.associateWith { it.quartermasterGlory })
    }
}
