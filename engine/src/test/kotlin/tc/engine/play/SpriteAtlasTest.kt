package tc.engine.play

import tc.engine.sim.TestShared
import java.io.File
import java.io.RandomAccessFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * APP-36 S0: the baked Court sheets in the app's assets (`app/src/main/assets/sprites/court/`) are whole: every atlas parses, every row and
 * frame fits its PNG, every event lands on a frame of its row, every attack row exists, every weapon named is in `weapons.json`, and every
 * Court model in `models.json` finds a sheet ([SpriteRows.sheetFor]).
 */
class SpriteAtlasTest {
    private val data = TestShared.data
    private val root = listOf(File("../app/src/main/assets/sprites"), File("app/src/main/assets/sprites")).first { it.isDirectory }
    private val files = root.listFiles { f -> f.isDirectory }!!.flatMap { it.listFiles { f -> f.name.endsWith(".json") }!!.toList() }.sortedBy { it.name }
    private val atlases = files.associate { it.nameWithoutExtension to SpriteAtlas.parse(it.readText()) }

    /** Width and height from the PNG's IHDR chunk. */
    private fun pngSize(f: File): Pair<Int, Int> = RandomAccessFile(f, "r").use { r -> r.seek(16); r.readInt() to r.readInt() }

    @Test fun `the 17 Court, 10 New Antioch, 6 Mercenary, 17 Sultanate, 9 Heretic Legions, 7 Naval Raiders, 8 Trench Pilgrims, 5 Procession and 9 Black Grail sheets parse and fit their images`() {
        assertEquals(mapOf("court" to 17, "new-antioch" to 10, "mercenaries" to 6, "sultanate" to 17, "heretic-legions" to 9, "naval-raiders" to 7, "trench-pilgrims" to 8, "procession" to 5, "black-grail" to 9), files.groupingBy { it.parentFile.name }.eachCount())
        assertEquals(files.size, atlases.size, "no two sheets share a name")
        for ((name, a) in atlases) {
            val png = File(files.first { it.nameWithoutExtension == name }.parentFile, a.image)
            assertTrue(png.isFile, "$name: ${a.image} is missing")
            val (w, h) = pngSize(png)
            assertEquals(96, a.frameWidth); assertEquals(96, a.frameHeight)
            for ((row, an) in a.animations) {
                assertTrue((an.row + 1) * a.frameHeight <= h, "$name.$row: row ${an.row} is below the ${h}px image")
                assertTrue(an.frames in 1..(w / a.frameWidth), "$name.$row: ${an.frames} frames in a ${w}px image")
                assertTrue(an.fps > 0, "$name.$row: fps")
                for ((e, f) in an.events) assertTrue(f in 0 until an.frames, "$name.$row: event $e on frame $f of ${an.frames}")
            }
            assertTrue(a.anchor.x in 0 until a.frameWidth && a.anchor.y in 0 until a.frameHeight, "$name: anchor")
            for (base in listOf("idle", "move", "charge", "hit", "down", "death")) assertTrue(base in a.animations, "$name has no $base row")
        }
    }

    @Test fun `every attack row exists and names a weapon of the data`() {
        for ((name, a) in atlases) for ((w, rows) in a.attacks) {
            if (data.weapons[w] == null) fail("$name: weapon $w is not in weapons.json")
            for (r in rows) assertTrue(r in a.animations, "$name: attack row $r for $w is missing")
        }
    }

    @Test fun `every New Antioch model has its own sheet with a row for each weapon it starts with`() {
        val own = data.models.values.filter { it.faction == "New Antioch" && "MERCENARY" !in it.keywords }
        assertEquals(10, own.size, "models: ${own.map { it.id }}")
        for (m in own) {
            assertEquals(m.id, SpriteRows.sheetFor(m.id, 0, atlases.keys))
            for (w in m.weapons) assertTrue(w in atlases.getValue(m.id).attacks, "${m.id} has no row for $w")
        }
        for (id in listOf("scripture-guardian-antioch", "goetic-warlock-naval", "sin-eater-grail")) {
            assertTrue(id in data.models, id); assertTrue(SpriteRows.sheetFor(id, 0, atlases.keys) != null, "$id draws the Court's sheet of the same Mercenary")
        }
    }

    @Test fun `every hired Mercenary of New Antioch finds a sheet with a row for each weapon it starts with`() {
        val ids = listOf("communicant-anti-tank-hunter", "combat-biologist", "observer", "witchburner", "ammo-monk", "mamluk-faris")
        val hired = data.models.values.filter { "MERCENARY" in it.keywords && ids.any { p -> it.id.startsWith(p) } }
        assertEquals(20, hired.size, "models: ${hired.map { it.id }}")
        for (m in hired) {
            val sheet = SpriteRows.sheetFor(m.id, 0, atlases.keys) ?: fail("no sheet for ${m.id}")
            assertEquals("mercenaries", files.first { it.nameWithoutExtension == sheet }.parentFile.name, "${m.id} draws $sheet")
            for (w in m.weapons) assertTrue(w in atlases.getValue(sheet).attacks, "${m.id} ($sheet) has no row for $w")
        }
    }

    @Test fun `the Iron Wall models of the Sultanate find a sheet with a row for each weapon they start with`() {
        val ids = listOf("silahdar", "janissary-officer", "sipahi-automaton", "sipahi-automaton-polearm", "sipahi-automaton-pistol", "sultanate-sapper")
        for (id in ids) {
            val m = data.models.getValue(id)
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            assertEquals("sultanate", files.first { it.nameWithoutExtension == sheet }.parentFile.name, "$id draws $sheet")
            for (w in m.weapons) assertTrue(w in atlases.getValue(sheet).attacks, "$id ($sheet) has no row for $w")
        }
    }

    @Test fun `every other Sultanate entry finds a sheet, the natural attacks fall back to a bare row`() {
        val sultanate = data.models.values.filter { it.faction == "Sultanate" }.map { it.id }
        assertEquals(25, sultanate.size, "models: $sultanate")
        for (id in sultanate) {
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            val m = data.models.getValue(id)
            if ("MERCENARY" in m.keywords) continue // hired Mercenaries draw the Court's or the Mercenaries' sheet (their own tests)
            assertEquals("sultanate", files.first { it.nameWithoutExtension == sheet }.parentFile.name, "$id draws $sheet")
            for (w in m.weapons) {
                val e = data.weapons[w]
                if (e != null && ("ABILITY-ATTACK" in e.tags || "INNATE" in e.tags)) continue // teeth and claws, Trample, Pummelling Blows: no item to draw
                if (id == "brazen-bull") continue                                                // its cannon and Zulfiqar are part of the body: bare rows
                assertTrue(w in atlases.getValue(sheet).attacks, "$id ($sheet) has no row for $w")
            }
        }
        for (id in listOf("lion-of-jabir", "takwin-homunculus")) {
            val rows = atlases.getValue(id).animations.keys
            assertTrue(rows.any { it.startsWith("fight") }, "$id has no bare attack row")
        }
        val bull = atlases.getValue("brazen-bull").animations.keys
        assertTrue(bull.any { it.startsWith("fight") } && "shoot_heavy" in bull, "the Bull has a melee row and a Flame Cannon row")
        assertEquals("silahdar", SpriteRows.sheetFor("yuzbasi", 0, atlases.keys))
    }

    @Test fun `every Heretic Legions entry finds a sheet, the natural attacks fall back to a bare row`() {
        val legions = data.models.values.filter { it.faction == "Heretic Legions" }.map { it.id }
        assertEquals(11, legions.size, "models: $legions")
        for (id in legions) {
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            val m = data.models.getValue(id)
            if ("MERCENARY" in m.keywords) continue // the Goetic Warlock and the Sin Eater draw the Court's sheets
            assertEquals("heretic-legions", files.first { it.nameWithoutExtension == sheet }.parentFile.name, "$id draws $sheet")
            for (w in m.weapons) {
                val e = data.weapons[w]
                if (e != null && ("ABILITY-ATTACK" in e.tags || "INNATE" in e.tags) && id != "artillery-witch") continue // teeth and claws: no item to draw
                assertTrue(w in atlases.getValue(sheet).attacks, "$id ($sheet) has no row for $w")
            }
        }
        assertTrue(atlases.getValue("war-wolf").animations.keys.any { it.startsWith("fight") }, "the War Wolf has a bare attack row")
        for (w in listOf("silenced-pistol", "blasphemous-staff", "tartarus-claws")) assertTrue(w in atlases.getValue("heretic-priest").attacks || w in atlases.getValue("death-commando").attacks, w)
    }

    @Test fun `every Naval Raiders entry finds a sheet, the Warlock and the Sin Eater keep the Court's`() {
        val naval = data.models.values.filter { it.faction == "Heretic Naval Raiders" }.map { it.id }
        assertEquals(9, naval.size, "models: $naval")
        for (id in naval) {
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            val m = data.models.getValue(id)
            if ("MERCENARY" in m.keywords) continue // the Goetic Warlock and the Sin Eater draw the Court's sheets
            assertEquals("naval-raiders", files.first { it.nameWithoutExtension == sheet }.parentFile.name, "$id draws $sheet")
            for (w in m.weapons) assertTrue(w in atlases.getValue(sheet).attacks, "$id ($sheet) has no row for $w")
        }
        for (w in listOf("boarding-axe", "hull-drill", "wreckers-torch")) assertTrue(atlases.getValue("heretic-captain").attacks.containsKey(w) || atlases.getValue("abyssal-commando").attacks.containsKey(w) || atlases.getValue("heretic-raider").attacks.containsKey(w), w)
    }

    @Test fun `every Trench Pilgrims entry finds a sheet, the hired Mercenaries keep their own`() {
        val tp = data.models.values.filter { it.faction == "Trench Pilgrims" }.map { it.id }
        assertEquals(13, tp.size, "models: $tp")
        for (id in tp) {
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            val m = data.models.getValue(id)
            if ("MERCENARY" in m.keywords && !id.startsWith("sister-of-saint-cosmas")) continue // P1's and the Court's sheets
            assertEquals("trench-pilgrims", files.first { it.nameWithoutExtension == sheet }.parentFile.name, "$id draws $sheet")
            for (w in m.weapons) assertTrue(w in atlases.getValue(sheet).attacks, "$id ($sheet) has no row for $w")
        }
        assertEquals("sister-of-saint-cosmas-pilgrims", SpriteRows.sheetFor("sister-of-saint-cosmas-procession", 0, atlases.keys))
        for (w in listOf("flail-scourge", "great-flail-scourge", "anti-tank-hammer", "molotov-cocktail", "punt-gun", "warcross")) assertTrue(atlases.getValue("communicant").attacks.containsKey(w) || atlases.getValue("castigator").attacks.containsKey(w) || atlases.getValue("war-prophet").attacks.containsKey(w), w)
    }

    @Test fun `every Procession entry finds a sheet, the shared figures keep the Pilgrims and the hired Mercenaries their own`() {
        val pr = data.models.values.filter { it.faction == "Procession" }.map { it.id }
        assertEquals(14, pr.size, "models: $pr")
        val shared = mapOf("procession-stigmatic-nun" to "stigmatic-nun", "procession-ecclesiastic-prisoner" to "ecclesiastic-prisoner", "procession-anchorite-shrine" to "anchorite-shrine",
            "sister-of-saint-cosmas-procession" to "sister-of-saint-cosmas-pilgrims")
        for (id in pr) {
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            val m = data.models.getValue(id)
            val dir = files.first { it.nameWithoutExtension == sheet }.parentFile.name
            when {
                id in shared -> { assertEquals(shared.getValue(id), sheet, id); assertEquals("trench-pilgrims", dir, id) }
                "MERCENARY" in m.keywords -> {}                                              // P1's and the Court's sheets
                else -> assertEquals("procession", dir, "$id draws $sheet")
            }
            for (w in m.weapons) assertTrue(w in atlases.getValue(sheet).attacks, "$id ($sheet) has no row for $w")
        }
    }

    @Test fun `every Black Grail entry finds a sheet, the natural attacks fall back to a bare row`() {
        val grail = data.models.values.filter { it.faction == "Black Grail" }.map { it.id }
        assertEquals(10, grail.size, "models: $grail")
        for (id in grail) {
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            val m = data.models.getValue(id)
            if ("MERCENARY" in m.keywords) continue // the Sin Eater draws the Court's sheet
            assertEquals("black-grail", files.first { it.nameWithoutExtension == sheet }.parentFile.name, "$id draws $sheet")
            assertTrue(atlases.getValue(sheet).animations.keys.any { it.startsWith("fight") } || m.weapons.any { it in atlases.getValue(sheet).attacks }, "$id has no attack row")
            for (w in m.weapons) {
                val e = data.weapons[w]
                if (e != null && ("ABILITY-ATTACK" in e.tags || "INNATE" in e.tags)) continue // teeth, claws, Trample, the Amalgam's arsenal: no item to draw
                assertTrue(w in atlases.getValue(sheet).attacks, "$id ($sheet) has no row for $w")
            }
        }
        val amalgam = atlases.getValue("amalgam").animations.keys
        assertTrue(amalgam.any { it.startsWith("fight") } && amalgam.any { it.startsWith("shoot") }, "the Amalgam has a melee and a ranged row")
        for (w in listOf("beelzebubs-axe", "plague-blade", "viscera-cannon", "infested-rifle", "putrid-shotgun", "corruption-belcher", "parasite-grenades")) assertTrue(atlases.getValue("executor").attacks.containsKey(w) || atlases.getValue("plague-knight").attacks.containsKey(w) || atlases.getValue("corpse-guard").attacks.containsKey(w), w)
    }

    @Test fun `every Court model finds a sheet, variations by look`() {
        val court = data.models.values.filter { it.faction == "Court" }.map { it.id }
        assertTrue(court.size >= 11, "Court models: $court")
        for (id in court) {
            val sheet = SpriteRows.sheetFor(id, 0, atlases.keys) ?: fail("no sheet for $id")
            assertEquals(SpriteRows.baseModel(id), atlases.getValue(sheet).modelId, "$id draws $sheet")
            assertTrue(data.models[atlases.getValue(sheet).modelId] != null, "$sheet names a model that is not in models.json")
        }
        assertEquals(listOf("hell-knight-a", "hell-knight-b", "hell-knight-c", "hell-knight-a"), (0..3).map { SpriteRows.sheetFor("hell-knight", it, atlases.keys) })
        assertEquals(5, (0..4).mapNotNull { SpriteRows.sheetFor("yoke-fiend-muzzled", it, atlases.keys) }.toSet().size)
    }
}
