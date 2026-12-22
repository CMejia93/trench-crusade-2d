package tc.engine.sim

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import tc.engine.platform.HashMap

@Serializable data class PosDto(val x: Int, val y: Int, val up: Int = 0)
@Serializable data class CellDto(val x: Int, val y: Int, val t: String, val h: Int = 0, val ob: Int = 0, val look: String = "NONE", val smoke: Boolean = false, val ladder: Boolean = false,
    /** MOVE-17 (schema 3): 1 for a deck over this cell, `h` its top; `post`: something holds it up here. */
    val up: Int = 0, val post: Boolean = false)
@Serializable data class FeatureDto(
    val id: String, val kind: String, val name: String, val cells: List<CellDto>,
    val objectiveMarker: PosDto? = null, val fixed: Boolean = false, val placedOnId: String? = null, val pairId: String? = null,
    val setupOrder: Int = 0, val placedBy: Int = 0,
)
@Serializable data class MapDto(
    val schemaVersion: Int, val id: String, val name: String, val width: Int, val height: Int, val zoneDepth: Int = 3,
    val fixedTournamentLayout: Boolean = true, val profileId: String? = null, val seed: Long? = null,
    val levels: List<Int> = emptyList(), val blurb: String = "", val scene: String = "", val logic: String = "", val madeFor: List<String> = emptyList(),
    /** Plain objective points of a table without objective pieces. */
    val objectives: List<PosDto> = emptyList(),
    val features: List<FeatureDto>,
)

/**
 * Tables as JSON. Schema 3 (MOVE-17) adds decks: cells with `up` = 1; schema 2 files, which have none, read the same. Schema 2 stores every terrain feature with its id, kind, explicit cell boundary, objective marker, fixed flag and setup order;
 * the gameplay of a cell (terrain, ground height, obstacle height) is stored apart from how it looks (`look` is the only drawing hint). Files without
 * a `schemaVersion` are the first format (a list of non-flat cells plus the pieces' placements): they are migrated by grouping the cells into features.
 */
object MapIo {
    const val SCHEMA = 3
    private const val NO_DECKS = 2
    private val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

    fun toDto(l: MapLayout): MapDto {
        val b = Maps.board(l).layoutView()   // SCENARIOS-11, SCENARIOS-12: a map file holds the layout; the rim and the parapets are added when the board is built
        val feats = b.features.map { f ->
            val base = f.cells.filter { it.up == 0 }.minOfOrNull { b.groundAt(it) } ?: 0
            FeatureDto(
                f.id, f.kind.name, f.name,
                f.cells.sortedWith(compareBy({ it.y }, { it.x }, { it.up })).map { c ->
                    val t = b.at(c)
                    // a piece standing on another is stored relative to the ground it stands on
                    val h = if (f.placedOnId != null && c.up == 0) (if (t == Terrain.COVER || t == Terrain.BLOCKER) 0 else b.groundAt(c) - base) else b.groundAt(c)
                    CellDto(c.x, c.y, t.name, h, b.obstacleAt(c), b.lookAt(c).name, f.kind == FeatureKind.SMOKE, c in b.ladders, c.up, b.decks[c]?.post ?: false)
                },
                f.objectiveMarker?.let { PosDto(it.x, it.y, it.up) }, f.fixed, f.placedOnId, f.pairId, f.setupOrder, f.placedBy,
            )
        }
        return MapDto(SCHEMA, l.id, l.name, l.w, l.h, l.zone, l.fixedTournamentLayout, l.profileId, l.seed, l.levels, l.blurb, l.scene, l.logic, l.madeFor.sorted(), l.objectives.map { PosDto(it.x, it.y) }, feats)
    }

    fun toJson(l: MapLayout): String = json.encodeToString(MapDto.serializer(), toDto(l))

    fun fromJson(text: String): MapLayout {
        val root = json.parseToJsonElement(text).jsonObject
        val v = root["schemaVersion"]?.jsonPrimitive?.intOrNull
        return when {
            v == null -> migrateV1(root)
            v == SCHEMA || v == NO_DECKS -> fromDto(json.decodeFromString(MapDto.serializer(), text))
            else -> throw IllegalArgumentException("map schema $v is not supported (this build reads 1 to $SCHEMA)")
        }
    }

    fun fromDto(d: MapDto): MapLayout {
        // SCENARIOS-12: a book table's zone trenches are dug again when its board is built (Maps.board), whatever form a file saved them in
        val placements = d.features.filter { d.zoneDepth < Maps.ZONE || !it.id.startsWith(Maps.ZONE_TRENCH_ID) }.sortedBy { it.setupOrder }.map { f ->
            val xs = f.cells.map { it.x }; val ys = f.cells.map { it.y }
            val x0 = xs.min(); val y0 = ys.min()
            val cells = f.cells.associate { c ->
                Pos(c.x - x0, c.y - y0, c.up) to Cell(Terrain.valueOf(c.t), c.h, c.ob, Look.valueOf(c.look), c.smoke, c.ladder, c.post)
            }
            val kind = FeatureKind.valueOf(f.kind)
            val piece = Piece(f.name, xs.max() - x0 + 1, ys.max() - y0 + 1, cells, kind = kind)
            Placement(piece, x0, y0, single = true, id = f.id, objective = f.objectiveMarker?.let { Pos(it.x, it.y, it.up) }, onTopOf = f.placedOnId)
        }
        return MapLayout(d.id, d.name, d.width, d.height, placements, d.blurb, d.levels, d.scene, d.logic, d.madeFor.toSet(), d.fixedTournamentLayout, d.profileId, d.seed, d.objectives.map { Pos(it.x, it.y) }, zone = d.zoneDepth)
    }

    /** The first file format (as exported for No Man's Land): non-flat cells with `terrain`, `groundHeight`, `obstacleHeight`, `look`, and a list of objective points. */
    private fun migrateV1(o: JsonObject): MapLayout {
        fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull ?: ""
        val w = o.getValue("width").jsonPrimitive.int; val h = o.getValue("height").jsonPrimitive.int
        val cells = HashMap<Pos, Cell>()
        for (c in (o["cells"] as? JsonArray ?: JsonArray(emptyList()))) {
            val co = c.jsonObject
            val pos = Pos(co.getValue("x").jsonPrimitive.int, co.getValue("y").jsonPrimitive.int)
            val t = Terrain.valueOf(co.getValue("terrain").jsonPrimitive.content)
            val ob = co["obstacleHeight"]?.jsonPrimitive?.intOrNull ?: 0
            val look = co["look"]?.jsonPrimitive?.contentOrNull?.let { runCatching { Look.valueOf(it) }.getOrNull() } ?: Look.NONE
            // cover comes from a piece at least 1/2" high (Rulebook p.19): a bare cover cell of the first format becomes 1" of debris
            val bare = t == Terrain.COVER && ob == 0
            cells[pos] = Cell(t, co["groundHeight"]?.jsonPrimitive?.intOrNull ?: 0, if (bare) 1 else ob, if (bare && look == Look.NONE) Look.DEBRIS else look)
        }
        val rest = cells.keys.toMutableSet(); val groups = ArrayList<List<Pos>>()
        while (rest.isNotEmpty()) {
            val s = rest.minWith(compareBy({ it.y }, { it.x })); val g = ArrayList<Pos>(); val q = ArrayDeque<Pos>(); q += s; rest -= s
            while (q.isNotEmpty()) { val c = q.removeFirst(); g += c; for (dx in -1..1) for (dy in -1..1) { val n = Pos(c.x + dx, c.y + dy); if (rest.remove(n)) q += n } }
            groups += g
        }
        val placements = groups.mapIndexed { i, g ->
            val x0 = g.minOf { it.x }; val y0 = g.minOf { it.y }
            val local = g.associate { Pos(it.x - x0, it.y - y0) to cells.getValue(it) }
            val piece = Piece("Terrain ${i + 1}", g.maxOf { it.x } - x0 + 1, g.maxOf { it.y } - y0 + 1, local)
            Placement(piece, x0, y0, single = true, id = "legacy-${i + 1}")
        }
        val objectives = (o["objectives"] as? JsonArray)?.map { Pos(it.jsonObject.getValue("x").jsonPrimitive.int, it.jsonObject.getValue("y").jsonPrimitive.int) } ?: emptyList()
        val levels = (o["levelsInches"] as? JsonArray)?.map { it.jsonPrimitive.int } ?: emptyList()
        return MapLayout(str("id"), str("name"), w, h, placements, "", levels, str("scene"), str("logic"), setOf("I"), true, null, null, objectives, zone = 3)
    }
}
