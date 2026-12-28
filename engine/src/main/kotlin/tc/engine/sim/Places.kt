package tc.engine.sim

/**
 * SCENARIOS-21 (Christian, 2026-12-25): the buildings and stone blocks of the six places ([Places]). [PieceCatalog] knows them by their keys, so a player's
 * copy of a place can be edited; the palette does not offer them.
 */
object PlacePieces {
    private val TP = TerrainPieces
    private fun b(name: String, vararg rows: String, up: List<String> = emptyList(), floor: Pavement = Pavement.FLAGSTONES, dress: Dress) = TP.building(name, rows.toList(), up, floor = floor).with(dress = dress)
    /** An upper floor's plan, [h] rows of [w]: the rows given, and no deck in the others. */
    private fun up(h: Int, w: Int, vararg rows: Pair<Int, String>) = List(h) { y -> rows.firstOrNull { it.first == y }?.second?.padEnd(w, '.') ?: ".".repeat(w) }

    /** Every building by its key ([TerrainPieces.building] reads the plans). */
    val buildings: Map<String, () -> Piece> = linkedMapOf(
        "ruined-inn" to { b("Ruined inn", "4434434", "4.....3", "......4", "4.....1", "343.434", "4.....r", "1....r4", "44.4r34", up = up(8, 7, 1 to ".ddd", 2 to ".ddL"), floor = Pavement.FLOORBOARDS, dress = Dress.FARMHOUSE) },
        "farmhouse" to { b("Farmhouse", "4434xxx", "4..3xxx", "1..4434", "4.....3", ".....r4", "4.....1", "344..43", up = up(7, 7, 1 to ".dd", 2 to ".dL"), floor = Pavement.FLOORBOARDS, dress = Dress.FARMHOUSE) },
        "smithy" to { b("Smithy", "34.434", "4....3", "1.....", "....r4", "4....3", "43.r44", dress = Dress.COTTAGE) },
        "wayside-chapel" to { b("Wayside chapel", "4434444", "4.....4", "1.....1", "4.....4", "......3", "4.....4", "1.....4", "4.....3", "44..r44", up = up(9, 7, 1 to ".ddd", 2 to ".ddL"), dress = Dress.CHURCH) },
        "ruined-villa" to { b("Ruined villa", "4434..4344", "4........3", "1........1", "4........4", "4..31.3..4", "4..4..4..3", "...1..1...", "4..3..4..4", "43r4..4.34", up = up(9, 10, 1 to ".dddddddd.", 2 to ".L......L."), dress = Dress.VILLA) },
        "gatehouse" to { b("Gatehouse", "44..43", "4....4", "1....1", "r....3", "4....4", "34..44", dress = Dress.VILLA) },
        "orangery" to { b("Orangery", "413114", "1....1", ".....1", "4....3", "1....1", "41..14", dress = Dress.VILLA) },
        "stables" to { b("Stables", "444434", "4....4", ".....1", ".....4", "4...r3", "34..44", floor = Pavement.COBBLES, dress = Dress.COTTAGE) },
        "gardeners-lodge" to { b("Gardener's lodge", "4434", "4..3", "...1", "1..4", "4...", "34r4", dress = Dress.COTTAGE) },
        "garden-pavilion" to { b("Garden pavilion", "3443", "...4", "4..1", "1...", "4..3", "4r43", dress = Dress.VILLA) },
        "town-hall" to { b("Town hall", "4434434434", "4........4", "1........1", "4...34...3", "r........4", "4........4", "44...1..34", up = up(7, 10, 1 to ".ddddd", 2 to ".ddddL"), dress = Dress.VILLA) },
        "church-front" to { b("Church front", "443...344", "4.......4", "4.......4", "1.......1", "4.......3", "4.......r", "4.......4", "344.43344", up = up(8, 9, 6 to ".ddd", 5 to ".ddL"), dress = Dress.CHURCH) },
        "cafe" to { b("Cafe", "44.34", "4....", "1...1", "4....", "4.r44", floor = Pavement.FLOORBOARDS, dress = Dress.TOWNHOUSE) },
        "bakers" to { b("Baker's", "43444", "4...1", "....4", "4....", "1...3", "44.34", floor = Pavement.FLOORBOARDS, dress = Dress.TOWNHOUSE) },
        "drapers" to { b("Draper's", "44344", "....4", "1...3", "4....", "43.44", floor = Pavement.FLOORBOARDS, dress = Dress.TOWNHOUSE) },
        "chemists" to { b("Chemist's", "44.44", "1...3", "4...1", "....4", "44.34", floor = Pavement.FLOORBOARDS, dress = Dress.TOWNHOUSE) },
        "corner-house" to { b("Corner house", "44.34", "4...4", "....1", "1...4", "3....", "44344", floor = Pavement.FLOORBOARDS, dress = Dress.TOWNHOUSE) },
        "post-office" to { b("Post office", "4434", "4..1", "....", "4..3", "4.44", dress = Dress.TOWNHOUSE) },
        "tenement" to { b("Tenement", "44.4", "4..3", "1...", "4..4", "...1", "4434", floor = Pavement.FLOORBOARDS, dress = Dress.TOWNHOUSE) },
        "machine-hall-north" to { b("Machine hall, north", "443443443444", "4..........4", "1..........3", "4..........4", "...........4", "4...........", "1..........4", "4..........3", "443..44343.3", up = up(9, 12, 7 to ".......Lddd.", 6 to ".........dd."), floor = Pavement.FLAGSTONES, dress = Dress.FACTORY) },
        "machine-hall-south" to { b("Machine hall, south", "43.34..44344", "3..........4", "4..........1", "...........4", "4...........", "1..........4", "3..........1", "4..........4", "444344344344", up = up(9, 12, 1 to ".dddL.......", 2 to ".dd........."), floor = Pavement.FLAGSTONES, dress = Dress.FACTORY) },
        "boiler-house" to { b("Boiler house", "444344.", "4.....4", "......1", "4.....4", "4......", "44.4434", dress = Dress.FACTORY) },
        "office" to { b("Office", "44.4434", "4.....1", "1......", "......4", "4434.44", floor = Pavement.FLOORBOARDS, dress = Dress.FACTORY) },
        "station-house" to { b("Station house", "44344", "4...1", "1....", "4...4", "....3", "4...4", "4....", "4...4", "44.34", up = up(9, 5, 1 to ".dd", 2 to ".dL"), floor = Pavement.FLOORBOARDS, dress = Dress.STATION) },
        "goods-shed" to { b("Goods shed", "44344", "4...4", "4....", "4...3", ".....", "1...4", "4...1", "4....", "43.44", up = up(9, 5, 7 to ".dd", 6 to ".dL"), dress = Dress.FACTORY) },
        "signal-box" to { b("Signal box", "44344", "....4", "1...3", "4....", "44.34", floor = Pavement.FLOORBOARDS, dress = Dress.STATION) },
        "lamp-room" to { b("Lamp room", "44.44", "1...4", "....3", "4....", "1...4", "44344", dress = Dress.STATION) },
    )
    private val built: Map<String, Lazy<Piece>> = buildings.mapValues { (_, make) -> lazy(make) }
    internal fun building(key: String): Piece = built.getValue(key).value

    /** A bastion in dressed stone, 5" x 5" and 5" high: a belvedere, the stump of a belfry, a coal bunker. */
    fun stoneBlock(name: String = "Belvedere"): Piece = TP.bastion(5, 5, 5, name).with(dress = Dress.STONEWORK)
    /** A stone stand 4" x 4" and 3" high, with ladders. */
    fun bandstand(): Piece = TP.scaffoldTower(4, 3, name = "Bandstand").with(dress = Dress.STONEWORK)
    /** A stone loading stage, 6" x 4" and 3" high ([TerrainPieces.gunDeck]). */
    fun loadingStage(): Piece = TP.gunDeck(6, 4, "Loading stage").with(dress = Dress.STONEWORK)
}

/**
 * SCENARIOS-21 (Christian, 2026-12-25): six real places, each built for one scenario (the first of its `madeFor`) and serving others too. Buildings stand once,
 * with no half-turn twins: the sides are made even by measuring. Pieces stand in x 8 to 27, 2" clear of the zones' trenches (SCENARIOS-14); only paving
 * reaches further. Christian approved the designs on 2026-12-25.
 */
object Places {
    private val T = TerrainPieces
    private val PP = PlacePieces
    private fun s(p: Piece, x: Int, y: Int, id: String, onTopOf: String? = null) = Placement(p, x, y, id = id, single = true, onTopOf = onTopOf)
    /** An objective piece, its marker at [m] of the table. */
    private fun o(p: Piece, x: Int, y: Int, m: Pos, id: String) = Placement(p, x, y, id = id, single = true, objective = m)
    private fun place(id: String, name: String, madeFor: List<String>, setting: Setting, pieces: List<Placement>, paving: List<Paving>): MapLayout {
        val key = "map." + id.replace('-', '_')
        return MapLayout(id, name, Maps.W, Maps.H, pieces, key + "_blurb", listOf(3, 5), key + "_scene", key + "_logic", madeFor, mirror = false, paving = paving, setting = setting)
    }

    /** No Man's Land (p.32): a cobbled road crosses a cart road at a sandbagged checkpoint; an inn, a farmhouse, a smithy and a chapel at the corners. */
    val crossroads = place("crossroads", "The Crossroads", listOf("I", "XII"), Setting.COUNTRY, listOf(
        o(T.sandbagRing(5, 3, "Checkpoint"), 16, 16, Pos(18, 18), "obj-mid"),
        o(PP.building("ruined-inn"), 8, 4, Pos(12, 6), "obj-inn"),
        o(PP.building("farmhouse"), 21, 2, Pos(23, 6), "obj-farm"),
        o(PP.building("smithy"), 9, 28, Pos(12, 30), "obj-smithy"),
        o(PP.building("wayside-chapel"), 21, 21, Pos(23, 28), "obj-chapel"),
        s(T.windmillStump(), 22, 11, "mill"),
        s(T.hill(8, 8, 3, "Low rise"), 8, 20, "rise"),
        s(T.wreckedTransport(), 16, 9, "convoy-1"),
        s(T.wreckedCart(), 17, 25, "convoy-2"),
        s(T.statue(TerrainPieces.StatueFigure.SAINT), 13, 13, "cross"),
        s(T.landmark(2, "Shrine"), 20, 32, "shrine"),
        s(T.wireField(4, 2), 24, 16, "wire-1"),   // on the way of the right side, which was the strong one (1,200 games)
        s(T.wireField(4, 2), 24, 32, "wire-2"),
        s(T.wreckedTank(), 12, 0, "tank"),
        s(T.craterField(4, 3), 8, 0, "holes-1"),
        s(T.craterField(4, 3), 16, 30, "holes-2"),
        s(T.lowWallV(4), 20, 26, "hedge-1"),
        s(T.crateStack(), 25, 34, "stack"),
    ), listOf(Paving(Pavement.ROAD, 6, 17, 24, 3), Paving(Pavement.COBBLES, 16, 0, 4, 36, true)))

    /** No Man's Land: a ruined U-shaped house in the middle of its garden, a terrace before it, five objectives among its outbuildings. A piece stands on each of II's four spots too. */
    val villa = place("villa", "The Villa", listOf("I", "XII"), Setting.GARDEN, listOf(
        o(PP.building("ruined-villa"), 13, 12, Pos(18, 18), "obj-house"),
        o(PP.building("gatehouse"), 8, 0, Pos(11, 4), "obj-gate"),
        o(T.sandbagRing(5, name = "Rose garden post"), 21, 2, Pos(23, 4), "obj-roses"),
        o(PP.building("orangery"), 8, 27, Pos(11, 29), "obj-orangery"),
        o(PP.building("stables"), 22, 27, Pos(24, 29), "obj-stables"),
        s(T.terrace(8).turned(2), 14, 8, "terrace"),
        s(T.bridge(2, 1, 3, name = "Terrace doors"), 17, 12, "doors"),
        s(PP.stoneBlock("Belvedere"), 16, 24, "belvedere"),
        s(PP.building("gardeners-lodge"), 8, 15, "lodge"),
        s(PP.building("garden-pavilion"), 24, 15, "pavilion"),
        s(T.fountain(), 16, 3, "fountain"),
        s(T.swamp(6, 4, "Flooded pond"), 14, 31, "pond"),
        s(T.wireField(4, 2), 22, 24, "wire"),
        s(T.statue(TerrainPieces.StatueFigure.ANGEL), 13, 23, "statue-1"),
        s(T.statue(TerrainPieces.StatueFigure.SAINT), 10, 34, "statue-2"),
        s(T.lowWallV(3), 14, 3, "hedge-1"),
        s(T.wreckedTransport("Staff car"), 9, 10, "car"),
        s(T.lowWallV(4), 21, 27, "hedge-2"),
        s(T.craterField(4, 3), 24, 9, "holes"),
    ), listOf(Paving(Pavement.LAWN, 6, 0, 24, 36), Paving(Pavement.COBBLES, 14, 0, 7, 8), Paving(Pavement.COBBLES, 6, 0, 24, 2), Paving(Pavement.FLAGSTONES, 6, 21, 24, 2), Paving(Pavement.FLAGSTONES, 17, 21, 3, 15)))

    /** Decimated Ruins (p.32): a paved square with a fountain and a bandstand, the town hall and the church on two sides, shops and houses on the others. */
    val townSquare = place("town-square", "The Town Square", listOf("skirmish", "VII", "XII"), Setting.TOWN, listOf(
        s(PP.building("town-hall"), 14, 5, "hall"),
        s(PP.stoneBlock("Belfry stump"), 9, 5, "belfry"),
        s(PP.building("church-front"), 13, 24, "church"),
        s(PP.building("cafe"), 8, 14, "cafe"),
        s(PP.building("bakers"), 8, 20, "baker"),
        s(PP.building("drapers"), 23, 12, "draper"),
        s(PP.building("chemists"), 23, 18, "chemist"),
        s(PP.building("corner-house"), 23, 26, "corner"),
        s(PP.building("post-office"), 24, 3, "post"),
        s(PP.building("tenement"), 8, 28, "tenement"),
        s(T.fountain(), 15, 16, "fountain"),
        s(PP.bandstand(), 18, 18, "bandstand"),
        s(T.barricadeV(3), 14, 20, "barricade-1"),
        s(T.barricadeV(3), 21, 13, "barricade-2"),
        s(T.wreckedCart(), 17, 13, "cart"),
        s(T.craterField(4, 3), 13, 1, "holes"),
        s(T.wreckedTransport(), 18, 0, "lorry"),
        s(T.crateStack(), 24, 34, "stack"),
        s(T.rubbleHeap(1, "Rubble spill"), 14, 33, "rubble"),
    ), listOf(Paving(Pavement.COBBLES, 6, 0, 24, 36), Paving(Pavement.FLAGSTONES, 13, 12, 10, 12)))

    /** Decimated Ruins: two machine halls with a lane between them and a gantry over it; boiler house, office, coal bunker and a siding. */
    val factory = place("factory", "The Factory", listOf("XII", "skirmish"), Setting.WORKS, listOf(
        s(PP.building("machine-hall-north"), 8, 5, "hall-n"),
        s(PP.building("machine-hall-south"), 16, 18, "hall-s"),
        s(T.bridge(6, 1, 3, vertical = true, name = "Gantry"), 18, 13, "gantry"),
        s(T.boiler(4, "Machine"), 10, 7, "machine-1", "hall-n"),
        s(T.boiler(3, "Machine"), 15, 7, "machine-2", "hall-n"),
        s(T.boiler(4, "Machine"), 22, 22, "machine-3", "hall-s"),
        s(T.boiler(3, "Machine"), 18, 22, "machine-4", "hall-s"),
        s(PP.building("boiler-house"), 21, 2, "boiler-house"),
        s(T.chimneyStump(), 17, 2, "chimney"),
        s(PP.stoneBlock("Coal bunker").turned(2), 23, 9, "bunker"),   // its ladder and parapet serve the right side, which was the weak one (1,200 games)
        s(PP.building("office"), 20, 29, "office"),
        s(T.railwayWagon().turned(1), 8, 20, "wagon"),
        s(T.coalHeap(4), 12, 20, "coal-1"),
        s(T.coalHeap(4), 8, 32, "coal-2"),
        s(T.swamp(5, 4, "Chemical spill"), 14, 31, "spill"),
        s(T.crateStack(), 20, 9, "crates"),
        s(T.crateStack(), 12, 0, "stack-1"),
        s(T.crateStack(), 19, 34, "stack-2"),
    ), listOf(Paving(Pavement.COBBLES, 6, 0, 24, 36), Paving(Pavement.RAILS, 8, 18, 4, 18, true)))

    /** Decimated Ruins: two tracks from edge to edge, a platform along each and a footbridge over them. */
    val trainStation = place("train-station", "The Train Station", listOf("skirmish", "VII", "XII"), Setting.RAILYARD, listOf(
        s(PP.building("station-house"), 8, 3, "house"),
        s(PP.building("goods-shed"), 8, 24, "shed"),
        s(PP.building("signal-box"), 23, 4, "signals"),
        s(PP.building("lamp-room"), 23, 27, "lamps"),
        s(T.stationPlatform(12, "West platform").turned(1), 13, 10, "platform-w"),
        s(T.stationPlatform(12, "East platform").turned(1), 23, 13, "platform-e"),
        s(T.bridge(7, 2, 3, name = "Footbridge"), 16, 16, "footbridge"),
        s(T.waterTower(), 8, 14, "tower"),
        s(T.railwayWagon().turned(1), 16, 4, "wagon-1"),
        s(T.wagonOnSide().turned(1), 16, 26, "wagon-2"),
        s(T.boiler(4, "Engine boiler").turned(1), 21, 20, "engine"),
        s(T.craterField(3, 3), 20, 9, "holes"),
        s(T.crates(), 13, 25, "crates"),
        s(T.crateStack("Milk churns"), 26, 23, "churns"),
        s(T.crateStack("Luggage"), 24, 0, "luggage"),
        s(T.crateStack("Buffer stop"), 17, 34, "buffer"),
    ), listOf(Paving(Pavement.COBBLES, 6, 0, 10, 36), Paving(Pavement.COBBLES, 23, 0, 7, 36), Paving(Pavement.RAILS, 16, 0, 4, 36, true), Paving(Pavement.RAILS, 20, 0, 3, 36, true)))

    /** Trench Lines (p.32): a canal dug 3" deep from the top edge to the bottom one is the trench line; quays, barges and lock gates. */
    val canalDocks = place("canal-docks", "The Canal Docks", listOf("IX", "XII"), Setting.QUAYSIDE, listOf(
        s(T.canalSideBasin(6, east = true, stepSouth = false), 16, 0, "canal-n"),
        s(T.canal(12, 3, stepNorth = false, stepSouth = false), 16, 12, "canal-m"),
        s(T.canalSideBasin(0, east = false, stepNorth = false), 8, 24, "canal-s"),
        s(T.barge().turned(1), 16, 10, "barge-1"),
        s(T.barge().turned(1), 16, 26, "barge-2"),
        s(T.bridge(3, 2, 0, name = "Lock gates"), 16, 21, "gates-1"),
        s(T.bridge(3, 1, 0, name = "Lock gates"), 16, 3, "gates-2"),
        s(T.stationPlatform(12, "West quay").turned(1), 11, 3, "quay-w"),
        s(T.stationPlatform(12, "East quay").turned(1), 21, 18, "quay-e"),
        s(T.quayCrane(), 10, 16, "crane"),
        s(PP.loadingStage(), 22, 13, "stage"),
        s(T.coalHeap(4), 24, 0, "coal-1"),
        s(T.coalHeap(5), 8, 31, "coal-2"),
        s(T.crateStack(), 25, 24, "stack-1"),
        s(T.crateStack(), 8, 20, "stack-2"),
        s(T.crates(3), 8, 6, "crates-1"),
        s(T.crates(3), 25, 28, "crates-2"),
        s(T.barrels(), 8, 12, "barrels"),
        s(T.crateStack(), 11, 0, "stack-3"),
        s(T.crateStack(), 21, 34, "stack-4"),
        s(T.wireField(4, 2), 23, 33, "wire"),
    ), listOf(Paving(Pavement.COBBLES, 6, 0, 24, 36), Paving(Pavement.FLAGSTONES, 14, 0, 7, 36)))

    /** The six, and the battlefields of SCENARIOS-29. */
    val all: List<MapLayout> = listOf(crossroads, villa, townSquare, factory, trainStation, canalDocks) + Battlefields.all
}
