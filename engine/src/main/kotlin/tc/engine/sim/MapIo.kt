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
    val up: Int = 0, val post: Boolean = false,
    /** SCENARIOS-25: a deck's solid body ([Deck.solid]). */
    val solid: Int = 0)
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
    val zoneRight: Int = zoneDepth,
)

/** SCENARIOS-16 (schema 4): a terrain piece written in full, so a saved map opens after the piece is redrawn or removed. `row` / `col`: its Trench section ([Piece.sectionRow]). `turn`: the turn of a piece without a `ref` (APP-201). */
@Serializable data class PieceDto(val name: String, val kind: String, val w: Int, val h: Int, val row: Int? = null, val col: Int? = null, val ref: PieceRef? = null, val turn: Int? = null, val cells: List<CellDto>,
    /** SCENARIOS-20: what a building's floor is laid with ([Piece.floor]). */
    val floor: Pavement? = null,
    /** SCENARIOS-20: what it is drawn as ([Piece.dress]). */
    val dress: Dress? = null)
/** SCENARIOS-16 (schema 4): a [Placement]: a half-turn pair unless `central` or `single`; `on` is the piece it stands on. */
@Serializable data class PlacementDto(val id: String? = null, val x: Int, val y: Int, val central: Boolean = false, val single: Boolean = false, val on: String? = null, val marker: PosDto? = null, val piece: PieceDto)
/** SCENARIOS-16: a table's file since schema 4: its placements as the layout has them. The texts are stored as they are (a key of the catalogs, or the player's own words). */
@Serializable data class MapFileDto(
    val schemaVersion: Int, val id: String, val name: String, val width: Int, val height: Int, val zoneDepth: Int = Maps.ZONE, val mirror: Boolean = true,
    val fixedTournamentLayout: Boolean = true, val profileId: String? = null, val seed: Long? = null,
    val levels: List<Int> = emptyList(), val blurb: String = "", val scene: String = "", val logic: String = "", val madeFor: List<String> = emptyList(),
    val objectives: List<PosDto> = emptyList(), val placements: List<PlacementDto>,
    /** SCENARIOS-20: the paved rectangles ([MapLayout.paving]); none in a file saved before. */
    val paving: List<Paving> = emptyList(),
    /** SCENARIOS-24: [MapLayout.digs]. */
    val digs: Boolean = true,
    /** SCENARIOS-29: the kind of place it is ([MapLayout.setting]); plain in a file saved before. */
    val setting: Setting = Setting.PLAIN,
    /** SCENARIOS-28: [MapLayout.zoneRight]; the same as [zoneDepth] in a file saved before. */
    val zoneRight: Int = zoneDepth,
)

/**
 * Tables as JSON. Schema 4 (SCENARIOS-16) stores the layout's placements ([MapFileDto]), so the half-turn pairs and the Trench sections survive; it is what
 * [toJson] writes. Schemas 1 to 3 still read, every piece of theirs a single one.
 *
 * Schema 3 (MOVE-17) adds decks: cells with `up` = 1; schema 2 files, which have none, read the same. Schema 2 stores every terrain feature with its id, kind, explicit cell boundary, objective marker, fixed flag and setup order;
 * the gameplay of a cell (terrain, ground height, obstacle height) is stored apart from how it looks (`look` is the only drawing hint). Files without
 * a `schemaVersion` are the first format (a list of non-flat cells plus the pieces' placements): they are migrated by grouping the cells into features.
 *
 * SCENARIOS-17: no table has smoke (Christian, 2026-12-23), so the smoke clouds of a file saved before that are left out when it is read.
 */
object MapIo {
    const val SCHEMA = 4
    /** The last schema that stored a table by its features ([MapDto]). */
    const val FEATURES = 3
    private const val NO_DECKS = 2
    private val SMOKE = FeatureKind.SMOKE.name
    /** The largest table a file may hold, in inches a side: a guard for files from elsewhere (the book's largest is 48"). */
    private const val MAX_SIDE = 100
    // SCENARIOS-35: a ground a later version added opens plain
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun toDto(p: Piece) = PieceDto(p.name, p.featureKind.name, p.w, p.h, p.sectionRow, p.sectionCol, p.ref, p.turn.takeIf { p.ref == null && it != 0 },
        p.cells.entries.sortedWith(compareBy({ it.key.y }, { it.key.x }, { it.key.up })).map { (q, c) -> CellDto(q.x, q.y, c.t.name, c.h, c.ob, c.look.name, c.smoke, c.ladder, q.up, c.post, c.solid) }, p.floor, p.dress)

    fun toFile(l: MapLayout) = MapFileDto(SCHEMA, l.id, l.name, l.w, l.h, l.zone, l.mirror, l.fixedTournamentLayout, l.profileId, l.seed, l.levels, l.blurbRaw, l.sceneRaw, l.logicRaw, l.madeFor,
        l.objectives.map { PosDto(it.x, it.y, it.up) }, l.placements.map { p -> PlacementDto(p.id, p.x, p.y, p.central, p.single, p.onTopOf, p.objective?.let { PosDto(it.x, it.y, it.up) }, toDto(p.piece)) }, l.paving, l.digs, l.setting, l.zoneRight)

    private fun side(n: Int) = require(n in 1..MAX_SIDE) { "a side of $n\" is not supported (at most $MAX_SIDE\")" }

    private fun cell(c: CellDto) = Cell(Terrain.valueOf(c.t), c.h, c.ob, Look.valueOf(c.look), c.smoke, c.ladder, c.post, c.solid)

    private fun piece(d: PieceDto): Piece {
        side(d.w); side(d.h)
        require(d.cells.isNotEmpty() && d.cells.all { it.x in 0 until d.w && it.y in 0 until d.h && it.up in 0..1 }) { "${d.name} has no cells, or some outside its ${d.w} x ${d.h}" }
        return Piece(d.name, d.w, d.h, d.cells.associate { Pos(it.x, it.y, it.up) to cell(it) }, "", d.row, FeatureKind.valueOf(d.kind), d.col, d.ref, (d.ref?.turn ?: d.turn ?: 0).mod(4), d.floor, d.dress)
    }

    fun fromFile(d: MapFileDto): MapLayout {
        side(d.width); side(d.height)
        require(d.zoneDepth >= 0 && d.zoneRight >= 0 && d.zoneDepth + d.zoneRight <= d.width) { "zones ${d.zoneDepth}\" and ${d.zoneRight}\" deep do not fit" }
        return MapLayout(d.id, d.name, d.width, d.height, d.placements.filter { it.piece.kind != SMOKE }.map { p -> Placement(piece(p.piece), p.x, p.y, p.central, p.id, p.marker?.let { Pos(it.x, it.y, it.up) }, p.single, p.on) },
            d.blurb, d.levels, d.scene, d.logic, d.madeFor, d.fixedTournamentLayout, d.profileId, d.seed, d.objectives.map { Pos(it.x, it.y, it.up) }, d.zoneDepth, d.mirror, d.paving, d.digs, d.setting, d.zoneRight)
    }

    /** A table by its features, as schema 3 stored it: cell for cell, the pairs and the Trench sections lost. */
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
                    CellDto(c.x, c.y, t.name, h, b.obstacleAt(c), b.lookAt(c).name, f.kind == FeatureKind.SMOKE, c in b.ladders, c.up, b.decks[c]?.post ?: false, b.decks[c]?.solid ?: 0)
                },
                f.objectiveMarker?.let { PosDto(it.x, it.y, it.up) }, f.fixed, f.placedOnId, f.pairId, f.setupOrder, f.placedBy,
            )
        }
        return MapDto(FEATURES, l.id, l.name, l.w, l.h, l.zone, l.fixedTournamentLayout, l.profileId, l.seed, l.levels, l.blurb, l.scene, l.logic, l.madeFor, l.objectives.map { PosDto(it.x, it.y) }, feats, l.zoneRight)
    }

    fun toJson(l: MapLayout): String = json.encodeToString(MapFileDto.serializer(), toFile(l))

    fun fromJson(text: String): MapLayout {
        val root = json.parseToJsonElement(text).jsonObject
        val v = root["schemaVersion"]?.jsonPrimitive?.intOrNull
        return when {
            v == null -> migrateV1(root)
            v == SCHEMA -> fromFile(json.decodeFromString(MapFileDto.serializer(), text))
            v == FEATURES || v == NO_DECKS -> fromDto(json.decodeFromString(MapDto.serializer(), text))
            else -> throw IllegalArgumentException("map schema $v is not supported (this build reads 1 to $SCHEMA)")
        }
    }

    fun fromDto(d: MapDto): MapLayout {
        // SCENARIOS-12: a book table's zone trenches are dug again when its board is built (Maps.board), whatever form a file saved them in
        val placements = d.features.filter { it.kind != SMOKE }.filter { d.zoneDepth < Maps.ZONE || !it.id.startsWith(Maps.ZONE_TRENCH_ID) }.sortedBy { it.setupOrder }.map { f ->
            val xs = f.cells.map { it.x }; val ys = f.cells.map { it.y }
            val x0 = xs.min(); val y0 = ys.min()
            val cells = f.cells.associate { c ->
                Pos(c.x - x0, c.y - y0, c.up) to cell(c)
            }
            val kind = FeatureKind.valueOf(f.kind)
            val piece = Piece(f.name, xs.max() - x0 + 1, ys.max() - y0 + 1, cells, kind = kind)
            Placement(piece, x0, y0, single = true, id = f.id, objective = f.objectiveMarker?.let { Pos(it.x, it.y, it.up) }, onTopOf = f.placedOnId)
        }
        return MapLayout(d.id, d.name, d.width, d.height, placements, d.blurb, d.levels, d.scene, d.logic, d.madeFor, d.fixedTournamentLayout, d.profileId, d.seed, d.objectives.map { Pos(it.x, it.y) }, zone = d.zoneDepth, zoneRight = d.zoneRight)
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
        return MapLayout(str("id"), str("name"), w, h, placements, "", levels, str("scene"), str("logic"), listOf("I"), true, null, null, objectives, zone = 3)
    }
}
