package tc.engine.sim

import tc.engine.sim.TerrainPieces.StatueFigure

/** SCENARIOS-16: the groups of the map builder's palette. */
enum class PieceGroup { RUINS, WALLS_AND_COVER, RAISED_GROUND, TRENCHES, BRIDGES, HAZARDS, LANDMARKS_AND_WRECKS }

/**
 * One size of a catalogue entry. `key` is stable: maps are saved with it. `offered`: the palette shows it; the others are only known, so a piece of a built-in or
 * generated table is recognised ([PieceCatalog.identify]) and keeps its size among the entry's when it is edited.
 */
class PieceSize(val key: String, val offered: Boolean, private val make: () -> Piece) {
    /** The piece as [TerrainPieces] makes it, not turned. */
    val piece: Piece by lazy(make)
}

/**
 * One piece of the palette, in every size it comes in. `marker`: the cell of a size's unturned piece where an objective marker goes; null for a piece that holds
 * none. `firstKey`: the size the palette places first, when that is not the first it offers.
 */
class PieceEntry(val id: String, val group: PieceGroup, val sizes: List<PieceSize>, private val marker: ((Piece) -> Pos)? = null, private val firstKey: String? = null) {
    /** The key of its name in the catalogs. */
    val nameKey: String get() = "piece.$id"
    val holdsObjective: Boolean get() = marker != null
    val offered: List<PieceSize> get() = sizes.filter { it.offered }
    /** The size the palette places first. */
    val first: PieceSize get() = firstKey?.let(::sizeOf) ?: sizes.firstOrNull { it.offered } ?: sizes.first()

    fun sizeOf(key: String): PieceSize? = sizes.firstOrNull { it.key == key }

    private val turnsBySize: Map<String, List<Int>> by lazy { sizes.associate { it.key to turnsOf(it.piece) } }
    /** The quarter turns that give a different piece: one for a pillar, two for a straight wall, four for a corner or a piece with a front ([Piece.front]). */
    fun turns(size: String): List<Int> = turnsBySize[size] ?: listOf(0)

    /** The piece in this [size], turned; null when the entry has no such size. */
    fun piece(size: String = first.key, turn: Int = 0): Piece? = sizeOf(size)?.piece?.let { it.with(ref = PieceRef(id, size)).turned(turn) }

    /** Where an objective marker goes on [piece], one of this entry's (its cell on the piece as it is turned); null when it holds none. */
    fun markerOn(piece: Piece): Pos? {
        val r = piece.ref ?: return null
        val flat = sizeOf(r.size)?.piece ?: return null
        var at = marker?.invoke(flat) ?: return null
        var deep = flat.h; var wide = flat.w
        repeat(r.turn) { at = at.turned(deep); val d = deep; deep = wide; wide = d }
        return at.takeIf { piece.cells[it] != null }
    }

    companion object {
        /** The quarter turns that give a different piece. */
        fun turnsOf(p: Piece): List<Int> = when { p.front -> listOf(0, 1, 2, 3); p.rotated90().cells == p.cells -> listOf(0); p.isPointSymmetric -> listOf(0, 1); else -> listOf(0, 1, 2, 3) }
    }
}

/**
 * SCENARIOS-16: the terrain pieces a player can build a table from (Rulebook p.28-32), by group. Ids and size keys are stable, since saved maps name them ([PieceRef]);
 * a saved map also holds its pieces' cells, so an entry can be redrawn or dropped. The zone trenches and their parapets are not here: [Maps.board] makes them itself.
 */
object PieceCatalog {
    private val TP = TerrainPieces
    private val BP = BattlefieldPieces

    private fun size(key: String, offered: Boolean = true, make: () -> Piece) = PieceSize(key, offered, make)
    private fun one(id: String, group: PieceGroup, marker: ((Piece) -> Pos)? = null, offered: Boolean = true, make: () -> Piece) = PieceEntry(id, group, listOf(size("1", offered, make)), marker)
    /** An entry whose sizes are lengths: those in [shown] are offered. */
    private fun lengths(id: String, group: PieceGroup, all: IntRange, shown: Set<Int>, first: Int? = null, make: (Int) -> Piece) =
        PieceEntry(id, group, all.map { n -> size("$n", n in shown) { make(n) } }, firstKey = first?.toString())
    /** An entry whose sizes are a width and a depth: those in [shown] are offered. */
    private fun areas(id: String, group: PieceGroup, ws: IntRange, hs: IntRange, shown: Set<Pair<Int, Int>>, marker: ((Piece) -> Pos)? = null, make: (Int, Int) -> Piece) =
        PieceEntry(id, group, ws.flatMap { w -> hs.map { h -> size("${w}x$h", (w to h) in shown) { make(w, h) } } }, marker)

    private val middle: (Piece) -> Pos = { Pos(it.w / 2, it.h / 2) }

    val entries: List<PieceEntry> by lazy { ruins() + walls() + raised() + trenches() + bridges() + hazards() + landmarks() }

    private val byId: Map<String, PieceEntry> by lazy { entries.associateBy { it.id } }
    fun entry(id: String): PieceEntry? = byId[id]
    /** The entries the palette shows, in its order. */
    val palette: Map<PieceGroup, List<PieceEntry>> by lazy { entries.filter { it.offered.isNotEmpty() }.groupBy { it.group } }

    private fun ruins(): List<PieceEntry> {
        val g = PieceGroup.RUINS
        /** SCENARIOS-18: a corner ruin by its two wall plans and its floor ([TerrainPieces.cornerRuin]); its key is its width and depth. */
        fun ruin(row: String, col: String, floor: Pair<Int, Int>? = null) = size("${row.length}x${col.length + 1}") { TP.cornerRuin(row, col, floor) }
        fun corner(id: String, before: List<PieceSize>, first: String?, vararg ruins: PieceSize) = PieceEntry(id, g, before + ruins, firstKey = first)
        val halls = setOf(6 to 6, 8 to 6, 10 to 6, 10 to 8)
        fun hall(id: String, variant: Int) = areas(id, g, 6..10, 6..8, halls, middle) { w, h -> TP.objectiveRuin(w, h, variant) }
        return listOf(
            hall("hall-end-doors", 0), hall("hall-side-doors", 1), hall("hall-breached", 2),
            // size "1" of these: their upper floor raised ground with stairs of earth, as it was before SCENARIOS-18
            PieceEntry("ruined-building", g, listOf(size("1", false) { TP.ruinedBuilding(deck = false) }, size("9x7") { TP.ruinedBuilding() }), { Pos(3, 4) }),
            one("barracks", g, { Pos(2, 2, 1) }) { TP.barracks(deck = true) },
            one("barracks-solid", g, { Pos(2, 2) }, offered = false) { TP.barracks() },          // its upper floor solid ground: the tables' has room under it (MOVE-17)
            // "-table": the ones the random tables use
            corner("corner-ruin-floor", listOf(size("1", false) { TP.cornerRuin(variant = 0, deck = false) }, size("6x6-table", false) { TP.cornerRuin(variant = 0) }), "6x6",
                ruin("44311", "4321", 2 to 2), ruin("443.34", "43112", 2 to 2), ruin("4443..43", "44312", 3 to 2), ruin("443113", "443..34", 2 to 3)),
            corner("corner-ruin-long", listOf(size("1", false) { TP.cornerRuin(variant = 1, deck = false) }, size("7x5-table", false) { TP.cornerRuin(variant = 1) }), null,
                ruin("4431123", "3321", 2 to 2), ruin("4431143.34", "431", 2 to 2)),
            corner("corner-ruin-stubs", listOf(size("1") { TP.cornerRuin(variant = 2) }), null, ruin("42r1", "321"), ruin("3.211", "21")),
            corner("corner-ruin-tall", emptyList(), null, ruin("441144", "44..4"), ruin("44114..4", "41144")),
            corner("corner-ruin-low", emptyList(), null, ruin("221.2", "2112"), ruin("2211.21", "211")),
            PieceEntry("tower", g, listOf(size("7") { TP.tower() }, size("5") { TP.tower(5) })),
            PieceEntry("pillbox", g, listOf(6, 5).map { w -> size("${w}x5") { BP.pillbox(w) } }, middle),          // SCENARIOS-29
            // SCENARIOS-21: the places' own buildings: known, so a copy of a place can be edited, and not offered
            PieceEntry("battlefield-piece", g, BattlefieldSets.pieces.map { (key, make) -> size(key, false, make) }),          // SCENARIOS-29, as the next
            PieceEntry("place-building", g, PlacePieces.buildings.map { (key, make) -> size(key, false, make) }),
        )
    }

    private fun walls(): List<PieceEntry> {
        val g = PieceGroup.WALLS_AND_COVER
        /** A line in lengths, whole or with a gap at its second or third cell (keys "5", "5-gap1"). */
        fun gapped(id: String, all: IntRange, shown: Set<Int>, gaps: IntRange, make: (Int, Set<Int>) -> Piece) =
            PieceEntry(id, g, all.flatMap { n -> listOf(size("$n", n in shown) { make(n, emptySet()) }) + gaps.filter { it < n - 1 }.map { k -> size("$n-gap$k", false) { make(n, setOf(k)) } } })
        fun column(id: String, d: Dress) = PieceEntry(id, g, listOf(size("1") { TP.pillar(d) }, size("3") { TP.columnRowV(3, d) }))
        /** APP-299: ammunition boxes of one kind, two stacks of them, shut or open. */
        fun boxes(id: String, shut: Dress, open: Dress) = PieceEntry(id, g, listOf(size("2") { TP.ammoBoxes(2, shut) }, size("2-open") { TP.ammoBoxes(2, open) }))
        return listOf(
            PieceEntry("masonry-wall", g, (4..8).flatMap { n -> listOf(4, 3).map { h -> size("${n}x$h", h == 4 && n % 2 == 0) { TP.masonryWall(n, h) } } }),
            lengths("buttressed-wall", g, 4..8, setOf(4, 7)) { TP.buttressedWall(it) },
            lengths("window-wall", g, 5..8, setOf(6, 8)) { TP.windowWall(it) },
            lengths("firing-step-wall", g, 4..8, setOf(4, 6, 8)) { TP.firingStepWall(it) },
            lengths("rampart", g, 5..8, setOf(6, 8)) { TP.rampart(it) },
            gapped("wall-fragment", 3..8, setOf(3, 5, 7), 1..3) { n, gaps -> TP.ruinWallV(n, gaps = gaps) },
            lengths("broken-wall", g, 3..8, setOf(4, 6, 8)) { TP.brokenWallV(it) },
            lengths("ledge-wall", g, 4..7, setOf(5, 7)) { TP.ledgeWallV(it) },
            PieceEntry("l-wall", g, (3..6).flatMap { n -> (2..4).map { a -> size("${n}x$a", (n to a) in setOf(4 to 3, 6 to 4)) { TP.wallL(n, a) } } }),
            gapped("hedge", 3..8, setOf(4, 6, 8), 1..2) { n, gaps -> TP.lowWallV(n, gaps = gaps) },
            gapped("fence", 3..8, setOf(4, 6, 8), 1..2) { n, gaps -> TP.fenceV(n, gaps = gaps) },
            lengths("sandbags", g, 1..8, setOf(1, 2, 3, 4, 6, 8), first = 3) { TP.sandbagsV(it) },
            PieceEntry("sandbag-corner", g, listOf(2 to 2, 3 to 3, 4 to 4, 3 to 2, 2 to 3).map { (w, h) -> size("${w}x$h") { TP.sandbagCorner(w, h) } }, firstKey = "3x3"),
            one("sandbag-curve", g) { TP.sandbagCurve() },
            // size "1" of these two: 2" high, as they were before SCENARIOS-18
            PieceEntry("sandbag-emplacement", g, listOf(size("1", false) { TP.sandbagEmplacement(high = 2) }, size("4x3") { TP.sandbagEmplacement() })),
            PieceEntry("sandbag-ring", g, listOf(5, 7).flatMap { n -> listOf(2, 3).map { k -> size("$n-gaps$k") { TP.sandbagRing(n, k) } } }, middle),
            // SCENARIOS-29
            PieceEntry("field-gun-pit", g, listOf(5, 6).map { w -> size("${w}x5") { BP.fieldGunPit(w) } }, { Pos(it.w - 3, 3) }),
            one("machine-gun-pit", g) { BP.machineGunPit() }, one("mortar-pit", g) { BP.mortarPit() }, one("siege-gun-pit", g) { BP.greatGunPit() },          // APP-299
            PieceEntry("tank-traps", g, listOf(3, 5, 7).map { n -> size("$n") { BP.tankTraps(n) } }, firstKey = "5"),
            PieceEntry("shattered-trunk", g, listOf(size("1x1") { BP.shatteredTrunk() }, size("2x2") { BP.shatteredTrunk(true) })),
            lengths("sandbag-bank", g, 3..8, setOf(3, 5, 8)) { TP.sandbagBank(it) },
            lengths("barricade", g, 2..4, setOf(2, 3, 4)) { TP.barricadeV(it) },
            lengths("crates", g, 2..3, setOf(2, 3)) { TP.crates(it) },
            // APP-299: one of each kind, and two groups besides the row
            one("crate", g) { TP.crate() }, one("crate-slatted", g) { TP.crate(Dress.CRATE_SLATTED) }, one("crate-chest", g) { TP.crate(Dress.CRATE_CHEST) }, one("crate-open", g) { TP.crate(Dress.CRATE_OPEN) }, one("crate-banded", g) { TP.crate(Dress.CRATE_BANDED) },
            one("crate-corner", g) { TP.crateCorner() }, one("crate-pile", g) { TP.cratePile() },
            one("crate-stack", g) { TP.crateStack() }, PieceEntry("barrels", g, listOf(size("1", false) { TP.barrels(high = 2) }, size("3x1in") { TP.barrels() })),
            lengths("ammo-boxes", g, 2..3, setOf(2, 3)) { TP.ammoBoxes(it) },
            boxes("cartridge-boxes", Dress.ROUNDS, Dress.ROUNDS_OPEN), boxes("grenade-boxes", Dress.GRENADES, Dress.GRENADES_OPEN), boxes("shell-boxes", Dress.SHELL_BOXES, Dress.SHELL_BOXES_OPEN),
            one("supply-dump", g) { TP.supplyDump() },
            // size "1": scattered, as on maps saved before; "-heap" and "-row" since APP-299
            PieceEntry("spent-shells", g, listOf(size("1") { TP.defectiveShells() }, size("2x2") { TP.shellHeap() }, size("3x1") { TP.shellRow() })),
            one("rocks", g) { TP.rocks() }, one("debris", g) { TP.debris() },
            one("rubble-heap", g) { TP.rubbleHeap(0) }, one("rubble-spill", g) { TP.rubbleHeap(1, "Rubble spill") }, one("rubble-corner", g) { TP.rubbleHeap(2, "Rubble corner") },
            one("fallen-beams", g) { TP.fallenBeams() },
            // APP-299: a column of each kind, and a row of three
            column("column-plain", Dress.COLUMN_PLAIN), column("column-fluted", Dress.COLUMN_FLUTED), column("column-square", Dress.COLUMN_SQUARE), column("column-clustered", Dress.COLUMN_CLUSTERED), column("column-drums", Dress.COLUMN_DRUMS),
            one("pillar", g) { TP.pillar() }, lengths("columns", g, 2..4, setOf(2, 3, 4)) { TP.columnRowV(it) },
        )
    }

    private fun raised(): List<PieceEntry> {
        val g = PieceGroup.RAISED_GROUND
        return listOf(
            areas("low-rise", g, 7..10, 7..10, setOf(7 to 7, 9 to 7, 9 to 9)) { w, h -> TP.hill(w, h, 3, "Low rise") },
            one("tall-hill", g) { TP.hill(11, 11, 5, "Tall hill") },
            PieceEntry("rock-shelf", g, (5..7).flatMap { w -> (3..4).flatMap { d -> listOf(3, 6).map { top -> size("${w}x${d}x$top", w == 6 && d == 4) { TP.mesa(w, d, top, "Rock shelf") } } } }),
            PieceEntry("scaffold-tower", g, (3..6).flatMap { n -> (3..6).map { top -> size("${n}x$top", (n to top) in setOf(4 to 3, 4 to 5, 6 to 5)) { TP.scaffoldTower(n, top) } } }),
            PieceEntry("rock-stack", g, (3..6).flatMap { n -> (3..6).map { top -> size("${n}x$top", (n to top) in setOf(3 to 3, 4 to 5, 6 to 5)) { TP.scaffoldTower(n, top, ladders = false) } } }),
            areas("gun-deck", g, 5..8, 3..6, setOf(5 to 3, 6 to 4, 8 to 5)) { w, h -> TP.gunDeck(w, h) },
            PieceEntry("bastion", g, (listOf(Triple(5, 5, 5)) + (6..7).flatMap { w -> (5..7).map { d -> Triple(w, d, 6) } }).map { (w, d, top) ->
                size("${w}x${d}x$top", (w to d) in setOf(5 to 5, 6 to 6, 7 to 7)) { TP.bastion(w, d, top) } }),
            lengths("redoubt", g, 6..8, setOf(6, 7, 8)) { TP.redoubt(it) }.let { PieceEntry(it.id, it.group, it.sizes, middle) },
            one("ridge", g) { TP.ridge() },
            PieceEntry("place-stonework", g, listOf(size("block", false) { PlacePieces.stoneBlock() }, size("bandstand", false) { PlacePieces.bandstand() }, size("stage", false) { PlacePieces.loadingStage() })),
            // SCENARIOS-20
            one("railway-wagon", g, middle) { TP.railwayWagon() }, PieceEntry("station-platform", g, listOf(8, 10, 12).map { n -> size("$n") { TP.stationPlatform(n) } }, middle),
            one("water-tower", g) { TP.waterTower() }, one("quay-crane", g) { TP.quayCrane() }, PieceEntry("terrace", g, listOf(8, 12).map { n -> size("$n") { TP.terrace(n) } }),
            one("windmill-stump", g) { TP.windmillStump() },
            PieceEntry("armoured-train", g, listOf(size("bank", false) { TP.embankment() }, size("bridge", false) { TP.trainBridge() }, size("wagon", false) { TP.bridgeWagon() })),   // SCENARIOS-25
            // SCENARIOS-29
            PieceEntry("landship", g, listOf(size("1", false) { BP.tallLandship() }, size("8x6") { BP.landship() })), one("spoil-heap", g) { BP.spoilHeap() }, one("strongpoint", g, { Pos(2, 2) }) { BP.strongpoint() },
            PieceEntry("ziggurat", g, listOf(size("12x10") { TP.ziggurat12x10() }, size("13x11") { TP.ziggurat() })),
        )
    }

    private fun trenches(): List<PieceEntry> {
        val g = PieceGroup.TRENCHES
        return listOf(
            PieceEntry("trench", g, (6..12).flatMap { n -> (2..4).map { w -> size("${n}x$w", n % 2 == 0 && w < 4) { TP.dugTrenchV(n, w) } } }),
            // an end that joins another length of trench is not stepped up (SCENARIOS-7)
            PieceEntry("trench-joined", g, listOf(6, 8, 12).map { n -> size("$n") { TP.dugTrenchV(n, stepSouth = false) } }),
            PieceEntry("trench-middle", g, listOf(6, 8, 12).map { n -> size("$n") { TP.dugTrenchV(n, stepNorth = false, stepSouth = false) } }),
            PieceEntry("trench-bend", g, listOf(size("7x6") { TP.dugBend() }, size("9x8") { TP.dugBend(9, 7) })),
            // SCENARIOS-20
            PieceEntry("canal", g, listOf(6, 8, 10, 12).flatMap { n -> (2..4).map { w -> size("${n}x$w") { TP.canal(n, w) } } }, firstKey = "10x3"),
            PieceEntry("canal-joined", g, listOf(6, 8, 12).flatMap { n -> (2..4).map { w -> size("${n}x$w") { TP.canal(n, w, stepSouth = false) } } }, firstKey = "8x3"),
            PieceEntry("canal-middle", g, listOf(6, 8, 12).flatMap { n -> (2..4).map { w -> size("${n}x$w") { TP.canal(n, w, stepNorth = false, stepSouth = false) } } }, firstKey = "8x3"),
            PieceEntry("canal-basin", g, listOf(size("7x6") { TP.canalBasin() }, size("9x8") { TP.canalBasin(9, 7, 3) })),
            // SCENARIOS-21: "north" and "south" are the Canal Docks', each open where it joins the middle length
            PieceEntry("canal-side-basin", g, listOf(size("11x12") { TP.canalSideBasin() }, size("north", false) { TP.canalSideBasin(6, east = true, stepSouth = false) },
                size("south", false) { TP.canalSideBasin(0, east = false, stepNorth = false) })),
            one("trench-junction", g, { Pos(5, 6) }) { TP.junction() },
            // the first form of a trench, bare cells at table level: known on old maps, no v1.1 trench (Rulebook p.31), so not offered
            one("trench-work", g, offered = false) { TP.trenchWork() },   // SCENARIOS-24: the sections of Trench Warfare, on their own table
            one("trench-flat", g, offered = false) { TP.trenchSection() }, one("trench-flat-bend", g, offered = false) { TP.trenchBend() },
        )
    }

    private fun bridges(): List<PieceEntry> {
        val g = PieceGroup.BRIDGES
        return listOf(
            PieceEntry("bridge", g, (3..6).flatMap { top -> (1..2).flatMap { w -> (1..8).map { n -> size("${n}x${w}x$top", top != 4 && top != 6 && n in setOf(2, 3, 4, 5)) { TP.bridge(n, w, top) } } } }),
            PieceEntry("duckboards", g, (2..4).flatMap { n -> (1..2).map { w -> size("${n}x$w", w == 2) { TP.bridge(n, w, 0, name = "Duckboards") } } }),
            one("barge", g) { TP.barge() },
            PieceEntry("catwalk", g, (3..4).flatMap { top -> (1..2).flatMap { w -> (3..12).map { n -> size("${n}x${w}x$top", n in setOf(4, 6, 8)) { TP.catwalk(n, w, top) } } } }),
            PieceEntry("gantry", g, listOf(4, 6, 8, 10).map { n -> size("$n") { TP.gantry(n) } }),
            areas("factory-platform", g, 4..8, 3..4, setOf(4 to 4, 6 to 4, 8 to 3)) { w, h -> TP.factoryPlatform(w, h) }, PieceEntry("factory-walkway", g, listOf(7 to 6, 10 to 8).map { (w, h) -> size("${w}x$h") { TP.factoryWalkway(w, h) } }),          // APP-299
        )
    }

    private fun hazards(): List<PieceEntry> {
        val g = PieceGroup.HAZARDS
        return listOf(
            areas("craters", g, 3..8, 2..5, setOf(4 to 3, 6 to 4, 8 to 5)) { w, h -> TP.craterField(w, h) },
            areas("wire", g, 2..9, 2..5, setOf(4 to 2, 7 to 2, 2 to 5)) { w, h -> TP.wireField(w, h) },
            areas("swamp", g, 5..7, 4..5, setOf(5 to 4, 6 to 4, 7 to 5)) { w, h -> TP.swamp(w, h) },
            areas("lava", g, 4..6, 4..4, setOf(4 to 4, 6 to 4)) { w, h -> TP.lavaPool(w, h) },
            one("stream", g) { TP.stream(14, 3, 9) },
            PieceEntry("ichor-pit", g, listOf(size("1", false) { TP.ichorPit() })),   // SCENARIOS-27
            PieceEntry("coal-heap", g, listOf(4, 5).map { w -> size("${w}x4") { TP.coalHeap(w) } }),
            // SCENARIOS-29
            PieceEntry("felled-tree", g, listOf(5, 7).map { n -> size("${n}x2") { BP.felledTree(n) } }), PieceEntry("great-crater", g, listOf(12, 9).map { n -> size("${n}x$n") { BP.greatCrater(n) } }),
        )
    }

    private fun landmarks(): List<PieceEntry> {
        val g = PieceGroup.LANDMARKS_AND_WRECKS
        fun statue(id: String, f: StatueFigure, shown: Set<String>) = PieceEntry(id, g, listOf(false, true).flatMap { rubble -> (2..3).flatMap { w -> (2..3).map { h ->
            "${w}x$h${if (rubble) "-rubble" else ""}".let { k -> size(k, k in shown) { TP.statue(f, w, h, rubble) } } } } })
        return listOf(
            statue("statue-saint", StatueFigure.SAINT, setOf("2x2", "2x2-rubble")), statue("statue-angel", StatueFigure.ANGEL, setOf("2x2", "2x2-rubble")),
            statue("statue-horseman", StatueFigure.HORSEMAN, setOf("2x3", "2x3-rubble")),
            one("shrine", g) { TP.landmark() },
            one("light-tank", g) { TP.lightTank() }, one("wrecked-tank", g) { TP.wreckedTank() }, one("heavy-tank", g) { TP.heavyTank() }, one("tank-hunter", g) { TP.tankHunter() },          // APP-299, as the others with no number
            one("wrecked-transport", g) { TP.wreckedTransport() }, one("wrecked-lorry", g) { TP.wreckedLorry() },
            one("wrecked-machine-gun", g) { TP.wreckedMachineGun() }, one("wrecked-mortar", g) { TP.wreckedMortar() }, one("wrecked-gun", g) { TP.wreckedGun() }, one("wrecked-siege-gun", g) { TP.wreckedGreatGun() },
            one("wrecked-cart", g) { TP.wreckedCart() }, PieceEntry("wreck", g, listOf(size("1", false) { TP.wreck(whole = false) }, size("3x2") { TP.wreck() })),
            one("wagon-on-side", g) { TP.wagonOnSide() }, one("wagon-of-stores", g) { TP.wagonOfStores() }, one("wagon-of-tools", g) { TP.wagonOfTools() },
            one("furnace", g) { TP.furnace() }, one("steam-engine", g) { TP.steamEngine() }, PieceEntry("pipes", g, listOf(4, 6).map { n -> size("$n") { TP.pipes(n) } }),
            PieceEntry("silo", g, listOf(size("3x3") { TP.silo() }, size("6x3") { TP.silo(true) })), one("blast-furnace", g) { TP.blastFurnace() },
            PieceEntry("boiler", g, listOf(3, 4).map { n -> size("${n}x2") { TP.boiler(n) } }),
            one("chimney-stump", g) { TP.chimneyStump() }, one("fountain", g) { TP.fountain() },
        )
    }

    private class Known(val ref: PieceRef, val name: String, val kind: FeatureKind, val dress: Dress?)
    private val shapes: Map<Map<Pos, Cell>, List<Known>> by lazy {
        val out = LinkedHashMap<Map<Pos, Cell>, ArrayList<Known>>()
        for (e in entries) for (s in e.sizes) for (t in e.turns(s.key)) e.piece(s.key, t)!!.let { p -> out.getOrPut(p.cells) { ArrayList() } += Known(p.ref!!, p.name, p.featureKind, p.dress) }
        out
    }

    /**
     * The entry, size and turn that give [piece], cell for cell, of the same kind and drawn as the same thing; null when none does. A piece's name decides between two that are alike
     * but for what stands on them (a saint's plinth and an angel's); any other name is the table's own ("Chapter house"). A piece with a front is alike at
     * several turns: its own [Piece.turn] decides, or else the first.
     */
    fun identify(piece: Piece): PieceRef? {
        val same = shapes[piece.cells]?.filter { it.kind == piece.featureKind } ?: return null
        // SCENARIOS-33: a building saved before buildings had a dress is still that building
        val alike = same.filter { it.dress == piece.dress }.ifEmpty { if (piece.dress == null) same else emptyList() }
        val first = alike.firstOrNull { it.name == piece.name } ?: alike.firstOrNull() ?: return null
        return (if (piece.front) alike.firstOrNull { it.name == first.name && it.ref.turn == piece.turn } ?: first else first).ref
    }

    /** [piece] with its catalogue entry known, if it has one. */
    fun known(piece: Piece): Piece = if (piece.ref != null) piece else identify(piece)?.let { piece.with(ref = it) } ?: piece
}
