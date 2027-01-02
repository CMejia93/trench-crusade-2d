package tc.engine.sim

/**
 * SCENARIOS-29: the pieces of the battlefields ([Battlefields]) that the palette does not have. [PieceCatalog] knows them by their keys, so a player's copy of a
 * battlefield can be edited; the palette does not offer them.
 */
object BattlefieldSets {
    private val TP = TerrainPieces
    /** An upper floor's plan, [h] rows of [w]: the rows given, and no deck in the others. */
    private fun up(h: Int, w: Int, vararg rows: Pair<Int, String>) = List(h) { y -> (rows.firstOrNull { it.first == y }?.second ?: "").padEnd(w, '.') }

    /** Small things by a plan: `~` Difficult ground, `^` wire, `#` a landmark's block, `w` a field wall, `F` a fence, `C` crates, `B` barrels, `A` ammunition (1" cover), `.` nothing. */
    private fun ground(name: String, vararg rows: String, kind: FeatureKind? = null): Piece {
        val c = Canvas(rows.maxOf { it.length }, rows.size)
        for ((y, r) in rows.withIndex()) for ((x, ch) in r.withIndex()) when (ch) {
            '~' -> c.put(x, y, Terrain.DIFFICULT); '^' -> c.put(x, y, Terrain.DANGEROUS); '#' -> c.put(x, y, Terrain.WALL)
            'w' -> c.cover(x, y, 1, Look.STONE_WALL); 'F' -> c.cover(x, y, 1, Look.FENCE)
            'C' -> c.cover(x, y, 1, Look.CRATES); 'B' -> c.cover(x, y, 1, Look.BARREL); 'A' -> c.cover(x, y, 1, Look.AMMO)
            '.' -> {}
            else -> error("$name: '$ch'")
        }
        return c.build(name, kind = kind)
    }
    /** A trench by its plan: each digit how many inches the cell is dug. Its Trench sections are its straight runs ([Maps.straightRuns]). */
    private fun works(name: String, vararg rows: String): Piece {
        val c = Canvas(rows.maxOf { it.length }, rows.size)
        for ((y, r) in rows.withIndex()) for ((x, ch) in r.withIndex()) if (ch != '.') c.put(x, y, Terrain.TRENCH, -ch.digitToInt())
        return c.build(name, "Trench dug 3\" below the table", kind = FeatureKind.TRENCH_CORRIDOR)
    }
    /** Raised ground by its [heights], sandbagged unless [dress] says stone; [marks]: `S` a 1" parapet of sandbags on it, `W` one of stone, `L` a ladder up its side. */
    private fun raised(name: String, heights: List<String>, marks: List<String>, kind: FeatureKind = FeatureKind.RAISED_GROUND, dress: Dress = Dress.STRONGPOINT): Piece {
        val c = Canvas(heights.maxOf { it.length }, heights.size)
        for ((y, r) in heights.withIndex()) for ((x, ch) in r.withIndex()) if (ch != '.') when (marks[y][x]) {
            'S' -> c.put(x, y, Terrain.COVER, ch.digitToInt(), 1, Look.SANDBAGS)
            'W' -> c.put(x, y, Terrain.COVER, ch.digitToInt(), 1, Look.STONE_WALL)
            'L' -> { c.put(x, y, Terrain.OPEN, ch.digitToInt()); c.ladder(x, y) }
            else -> c.put(x, y, Terrain.OPEN, ch.digitToInt())
        }
        return c.build(name, "Raised ground", kind = kind, dress = dress)
    }

    /** Every piece by its key. */
    val pieces: Map<String, () -> Piece> = linkedMapOf(
        "foresters-house" to { TP.building("Forester's house", listOf("44.434", "4....3", "1.....", "4....1", ".....4", "4....4", "43.r44"), up(7, 6, 1 to ".dd", 2 to ".dL"), floor = Pavement.FLOORBOARDS).with(dress = Dress.COTTAGE) },
        "battery-office" to { TP.building("Battery office", listOf("34.443", "4....4", "1.....", "4....1", ".....4", "4....3", "44r.44"), floor = Pavement.FLOORBOARDS).with(dress = Dress.FARMHOUSE) },
        "observation-post" to { TP.scaffoldTower(4, 5, name = "Observation post").with(dress = Dress.STRONGPOINT) },
        "shell-store" to { TP.scaffoldTower(4, 3, name = "Shell store").with(dress = Dress.STRONGPOINT) },
        "barbed-wire" to { ground("Barbed wire", "^^^^", "^^.", kind = FeatureKind.BARBED_WIRE) },
        "barbed-wire-2" to { ground("Barbed wire", "^^^^", ".^^", kind = FeatureKind.BARBED_WIRE) },
        "woodland-shrine" to { ground("Woodland shrine", "##", "##", kind = FeatureKind.LANDMARK).with(dress = Dress.SHRINE) },
        "gunners-cross" to { ground("Gunners' cross", "##", "##", kind = FeatureKind.LANDMARK).with(dress = Dress.CROSS) },
        "shell-holes" to { ground("Shell holes", ".~~.", "~~~~", ".~~~", kind = FeatureKind.CRATER_FIELD) },
        "shell-holes-2" to { ground("Shell holes", "~~", ".~", kind = FeatureKind.CRATER_FIELD) },
        "shell-boxes" to { ground("Shell boxes", "CA", ".C") },
        "shell-boxes-2" to { ground("Shell boxes", "A", "CB") },
        "shell-boxes-3" to { ground("Shell boxes", "CC") },
        "garden-fence" to { ground("Garden fence", "F", "F", ".", "F") },
        "ruined-farmhouse" to { TP.building("Ruined farmhouse", listOf("443.44", "4....3", "1....4", "......", "4....1", "4....4", "34.444"), up(7, 6, 1 to ".dd", 2 to ".dL"), floor = Pavement.FLOORBOARDS) },
        "ruined-barn" to { TP.building("Ruined barn", listOf("44344.4", "4.....3", "......1", "4.....4", "44.3444"), floor = Pavement.COBBLES).with(dress = Dress.COTTAGE) },
        "headquarters-trench" to { works("Headquarters trench", ".11", ".22", ".33", "333", "33.", "33.", "333", ".33", ".22", ".11") },
        "dugout-roof" to { raised("Dugout roof", listOf(".333.", "33333", ".3333"), listOf(".....", "L....", ".....")) },
        "staff-car" to { TP.wreckedTransport("Staff car").with(dress = Dress.GUN_PIT) },
        "wayside-shrine" to { ground("Wayside shrine", "##", "##", kind = FeatureKind.LANDMARK).with(dress = Dress.SHRINE) },
        "stone-cross" to { ground("Stone cross", "##", "##", kind = FeatureKind.LANDMARK).with(dress = Dress.CROSS) },
        "barbed-wire-3" to { ground("Barbed wire", "^^^^", ".^^^", kind = FeatureKind.BARBED_WIRE) },
        "barbed-wire-4" to { ground("Barbed wire", "^^^^.", ".^^^^", kind = FeatureKind.BARBED_WIRE) },
        "shell-holes-3" to { ground("Shell holes", ".~~~.", "~~~~~", ".~~~.", kind = FeatureKind.CRATER_FIELD) },
        "field-wall" to { ground("Field wall", "w", "w", ".", "w", "w") },
        "field-wall-2" to { ground("Field wall", "w", "w", ".", "w") },
        "yard-stores" to { ground("Yard stores", "CB") },
        "signal-stores" to { ground("Signal stores", "CA", "C.") },
        "fire-and-support-trenches-north" to { works("Fire and support trenches, north", "...........11...", "...........22...", "...........33...", "..333333...33...", "..333333...33...", "..33..3333333...", "..33..3333333...", "..33.......3333.", "..33.......3333.", "..33.........33.", "3333.........33.", "3333.........33.", "33...........333", "3333..........33", "3333..........33", "..33..........33", "..33..........33") },
        "fire-and-support-trenches-south" to { works("Fire and support trenches, south", "..33..........33", "..33..........33", "3333.........333", "3333.........33.", "33.........3333.", "3333.......3333.", "3333.......33...", "..33.......33...", "..33333..3333...", "..33333..3333...", ".....333333.....", ".....333333.....", ".....33..3333...", ".....33..3333...", "...........33...", "...........33...", "...........33...", "...........22...", "...........11...") },
        "machine-gun-nest" to { raised("Machine-gun nest", listOf("333.", "3333", "3333", ".333"), listOf(".SS.", "S..S", "L...", "..S.")) },
        "machine-gun-nest-2" to { raised("Machine-gun nest", listOf(".333", "3333", "3333", "333."), listOf(".S.S", "L..S", "...S", ".S..")) },
        "machine-gun-nest-3" to { raised("Machine-gun nest", listOf(".333", "3333", "3333", "333."), listOf(".S.S", "S..S", "L...", ".S..")) },
        "dugout" to { raised("Dugout", listOf("333", "333", ".33", ".33"), listOf("...", "L..", "...", "...")) },
        "shell-holes-4" to { ground("Shell holes", ".~~", "~~~", "~~.", kind = FeatureKind.CRATER_FIELD) },
        "barbed-wire-5" to { ground("Barbed wire", ".^", "^^", kind = FeatureKind.BARBED_WIRE) },
        "barbed-wire-6" to { ground("Barbed wire", "^^^^", kind = FeatureKind.BARBED_WIRE) },
        "shell-holes-5" to { ground("Shell holes", "~~", "~~", kind = FeatureKind.CRATER_FIELD) },
        "shell-holes-6" to { ground("Shell holes", ".~", "~~", ".~", kind = FeatureKind.CRATER_FIELD) },
        "shell-holes-7" to { ground("Shell holes", "~~", "~~", ".~", kind = FeatureKind.CRATER_FIELD) },
        "shell-holes-8" to { ground("Shell holes", ".~~~", "~~~~", ".~~", kind = FeatureKind.CRATER_FIELD) },
        "hamlet-church" to { TP.cornerRuin("441144", "44..4", null, "Hamlet church").with(dress = Dress.CHURCH) },
        "hamlet-house" to { TP.cornerRuin("441144", "44..4", null, "Hamlet house").with(dress = Dress.COTTAGE) },
        "shell-holes-9" to { ground("Shell holes", ".~~.", "~~~~", ".~~", kind = FeatureKind.CRATER_FIELD) },
        "shell-holes-10" to { ground("Shell holes", "~~~.", "~~~~", ".~~.", kind = FeatureKind.CRATER_FIELD) },
        "fuel-drums" to { ground("Fuel drums", "BB", ".B") },
        "salvage" to { ground("Salvage", "C", "A") },
        "north-west-bastion" to { raised("North-west bastion", listOf("5555.", "55555", "55555", "55555", ".5555"), listOf(".WW..", "W....", "....L", "W....", "..L.."), dress = Dress.STONEWORK) },
        "north-east-bastion" to { raised("North-east bastion", listOf(".5555", "55555", "55555", "55555", "555.."), listOf("..WW.", "W....", "....L", "W....", "..L.."), dress = Dress.STONEWORK) },
        "south-east-bastion" to { raised("South-east bastion", listOf("55555", "55555", "55555", "5555.", ".555."), listOf(".W.W.", "W....", "....L", "W....", "..L.."), dress = Dress.STONEWORK) },
        "south-west-bastion" to { raised("South-west bastion", listOf(".555.", "55555", "55555", "55555", "5555."), listOf("..W..", "W....", "....L", "W....", "..L.."), dress = Dress.STONEWORK) },
        "the-keep" to { raised("The keep", listOf("66666.", "666666", "666666", "666666", "666666", ".66666"), listOf(".WL...", "W.....", "....L.", "W....L", ".....W", "..LW.W"), FeatureKind.RUINED_BUILDING, dress = Dress.STONEWORK) },
        "north-casemate" to { TP.building("North casemate", listOf("444334", "4....1", "1.....", "4....4", "44.r44")).with(dress = Dress.FORT) },
        "south-casemate" to { TP.building("South casemate", listOf("443.44", "4....4", ".....1", "1....4", "4r3444")).with(dress = Dress.FORT) },
        "barrack-block" to { TP.building("Barrack block", listOf("4434434444", "4........4", "1........4", "4........r", "443.44.344"), floor = Pavement.FLOORBOARDS).with(dress = Dress.FORT) },
        "gatehouse" to { TP.building("Gatehouse", listOf("44.4", "4..3", "1...", "...1", "4..4", "43.4"), floor = Pavement.COBBLES).with(dress = Dress.FORT) },
        "magazine" to { TP.building("Magazine", listOf("4.44", "4..4", "3...", "...1", "4..4", "4.3r")).with(dress = Dress.FORT) },
        "dry-ditch" to { works("Dry ditch", "12333333333321", "12333333333321") },
        "outwork" to { raised("Outwork", listOf("333.", "3333", "2222", "1111"), listOf("....", "....", "....", "...."), dress = Dress.STONEWORK) },
        "shell-holes-11" to { ground("Shell holes", ".~~", "~~~", "~~~", ".~", kind = FeatureKind.CRATER_FIELD) },
        "shell-holes-12" to { ground("Shell holes", ".~~.", "~~~~", kind = FeatureKind.CRATER_FIELD) },
        "fort-stores" to { ground("Fort stores", "CB") },
        "fort-stores-2" to { ground("Fort stores", "B", "B") },
        "cut-trench-north" to { works("Cut trench, north", "11..", "22..", "33..", "33..", "3333", "3333", "..33", "..22", "..11") },
        "cut-trench-south" to { works("Cut trench, south", "..11", "..22", "..33", "3333", "3333", "33..", "33..", "22..", "11..") },
        "pumping-house" to { TP.building("Pumping house", listOf("44.434", "4....3", "1.....", "4....1", ".....4", "44r.44"), floor = Pavement.COBBLES).with(dress = Dress.FACTORY) },
        "ruined-chapel" to { TP.building("Ruined chapel", listOf("44444", "4...4", "1...1", "4...4", "4....", "1...1", "4...4", "4.r.4")).with(dress = Dress.CHURCH) },
        "dugout-roof-2" to { raised("Dugout roof", listOf(".333", "3333", "3333", "333."), listOf(".S.S", "...S", "L..S", ".L..")) },
        "barbed-wire-7" to { ground("Barbed wire", "^^^.", ".^^^", kind = FeatureKind.BARBED_WIRE) },
        "sappers-stores" to { ground("Sappers' stores", "CB") },
        "sappers-stores-2" to { ground("Sappers' stores", "BC") },
        "pilgrims-chapel" to { TP.building("Pilgrims' chapel", listOf("444344", "4....4", "1....4", "4....4", ".....4", ".....4", "4....1", "4.r..4", "44..34"), up(9, 6, 1 to ".ddd", 2 to ".ddL")).with(dress = Dress.CHURCH) },
        "shrine-cloister" to { TP.cornerRuin("441144", "44..4", null, "Broken cloister").with(dress = Dress.CHURCH) },
        "fallen-belfry" to { raised("Fallen belfry", listOf(".555.", "55555", "55555", "55555", "5555."), listOf("..WW.", "L...W", ".....", "L...W", "WW.L."), dress = Dress.STONEWORK) },
        "pilgrims-crypt" to { raised("Crypt", listOf("3333", "3333", "3333", "3333"), listOf("W.WW", "...W", "L...", "..L."), dress = Dress.STONEWORK) },
        "pilgrims-graves" to { ground("Pilgrims' graves", "w.w", "...", "w.w").with(dress = Dress.GRAVES) },
        "pilgrims-graves-2" to { ground("Pilgrims' graves", "w", ".", "w", ".", "w").with(dress = Dress.GRAVES) },
        "trench-end" to { works("Trench end", "11", "22", "33", "33", "33") },
    )
    private val built: Map<String, Lazy<Piece>> = pieces.mapValues { (_, make) -> lazy(make) }
    internal fun of(key: String, turn: Int = 0): Piece = built.getValue(key).value.turned(turn)
}

/**
 * SCENARIOS-29: the war's own ground, beside the places the war came to ([Places]): each built for one scenario (the first of its `madeFor`) and serving others too.
 * Buildings stand once, and the sides are made even by measuring. Christian approved all six on 2026-12-27.
 */
object Battlefields {
    private val P = BattlefieldSets
    /** A piece of the palette, in one of its sizes. */
    private fun cat(id: String, size: String, turn: Int = 0, name: String? = null): Piece = PieceCatalog.entry(id)!!.piece(size, turn)!!.let { if (name == null) it else it.with(name = name) }
    private fun s(p: Piece, x: Int, y: Int, id: String) = Placement(p, x, y, id = id, single = true)
    /** An objective piece, its marker at [m] of the table. */
    private fun o(p: Piece, x: Int, y: Int, m: Pos, id: String) = Placement(p, x, y, id = id, single = true, objective = m)
    private fun field(id: String, name: String, madeFor: List<String>, setting: Setting, pieces: List<Placement>, paving: List<Paving> = emptyList(), levels: List<Int> = listOf(3, 5)): MapLayout {
        val key = "map." + id.replace('-', '_')
        return MapLayout(id, name, Maps.W, Maps.H, pieces, key + "_blurb", levels, key + "_scene", key + "_logic", madeFor, mirror = false, paving = paving, setting = setting)
    }

    /** No Man's Land (p.32): a battery in a shell-torn wood: three gun pits, the forester's house and the battery office hold I's five objectives. */
    val gunLine = field("gun-line", "The Gun Line", listOf("I", "XII"), Setting.FOREST, listOf(
        o(P.of("foresters-house"), 9, 3, Pos(12, 6), "obj-house"),
        o(cat("field-gun-pit", "5x5", name = "North gun"), 22, 2, Pos(24, 5), "obj-gun-n"),
        o(cat("field-gun-pit", "5x5", 3, name = "Middle gun"), 15, 16, Pos(18, 18), "obj-mid"),
        o(cat("field-gun-pit", "5x5", 2, name = "South gun"), 9, 28, Pos(11, 29), "obj-gun-s"),
        o(P.of("battery-office"), 21, 27, Pos(23, 30), "obj-office"),
        s(P.of("observation-post"), 23, 11, "post"),
        s(cat("shattered-trunk", "1x1"), 9, 13, "stump-9"),
        s(cat("shattered-trunk", "1x1"), 9, 14, "stump-8"),
        s(cat("shattered-trunk", "2x2"), 8, 24, "stump-7"),
        s(P.of("shell-store"), 9, 17, "store"),
        s(cat("felled-tree", "7x2", 1), 16, 8, "tree-1"),
        s(cat("felled-tree", "5x2"), 24, 22, "tree-2"),
        s(cat("felled-tree", "5x2"), 8, 22, "tree-3"),
        s(cat("shattered-trunk", "2x2"), 19, 11, "trunk-1"),
        s(cat("shattered-trunk", "2x2"), 13, 0, "trunk-2"),
        s(cat("shattered-trunk", "2x2"), 13, 14, "trunk-3"),
        s(cat("shattered-trunk", "2x2"), 18, 24, "trunk-4"),
        s(cat("shattered-trunk", "1x1"), 23, 19, "trunk-5"),
        s(cat("shattered-trunk", "1x1"), 27, 1, "trunk-6"),
        s(cat("shattered-trunk", "2x2"), 16, 30, "trunk-7"),
        s(P.of("barbed-wire"), 24, 17, "wire-1"),
        s(P.of("barbed-wire-2"), 9, 0, "wire-2"),
        s(P.of("woodland-shrine"), 17, 33, "shrine"),
        s(P.of("gunners-cross"), 15, 22, "cross"),
        s(P.of("shell-holes"), 17, 0, "holes"),
        s(P.of("shell-holes-2"), 20, 22, "holes-2"),
        s(P.of("shell-boxes"), 21, 9, "boxes-1"),
        s(P.of("shell-boxes-2"), 14, 28, "boxes-2"),
        s(P.of("shell-boxes-3"), 21, 18, "boxes-3"),
        s(P.of("garden-fence"), 8, 11, "fence-1"),
        s(cat("shattered-trunk", "2x2"), 11, 10, "trunk-9"),
        s(cat("shattered-trunk", "2x2"), 26, 24, "trunk-10"),
        s(cat("shattered-trunk", "2x2"), 8, 26, "trunk-11"),
        s(cat("shattered-trunk", "2x2"), 11, 24, "trunk-13"),
        s(cat("shattered-trunk", "2x2"), 8, 34, "trunk-12"),
    ), listOf(Paving(Pavement.ROAD, 6, 13, 24, 3), Paving(Pavement.RAILS, 6, 25, 24, 3)))

    /** No Man's Land: a headquarters dug in behind the line, II's own table (p.80): two pillboxes, a ruined farmhouse and a signal post stand on its four spots. */
    val commandPost = field("command-post", "The Command Post", listOf("II", "XII"), Setting.FARMYARD, listOf(
        o(cat("pillbox", "5x5", 1, name = "North pillbox"), 15, 6, Pos(18, 8), "obj-pill-n"),
        o(cat("pillbox", "6x5", 3, name = "South pillbox"), 15, 26, Pos(18, 28), "obj-pill-s"),
        o(P.of("ruined-farmhouse"), 8, 15, Pos(11, 18), "obj-farm"),
        s(P.of("ruined-barn"), 8, 3, "barn"),
        o(cat("sandbag-ring", "5-gaps3", name = "Signal post"), 23, 16, Pos(25, 18), "obj-signal"),
        s(P.of("headquarters-trench"), 17, 14, "trench"),
        s(cat("strongpoint", "1", name = "Lookout"), 23, 3, "lookout"),
        s(P.of("dugout-roof"), 8, 23, "dugout"),
        s(P.of("staff-car"), 8, 10, "car-1"),
        s(cat("wrecked-transport", "1", name = "Wrecked transport"), 22, 25, "car-2"),
        s(P.of("wayside-shrine"), 24, 12, "shrine"),
        s(P.of("stone-cross"), 26, 30, "cross"),
        s(P.of("barbed-wire-3"), 8, 0, "wire-1"),
        s(P.of("barbed-wire-4"), 23, 33, "wire-2"),
        s(P.of("shell-holes"), 15, 1, "holes-1"),
        s(P.of("shell-holes-3"), 10, 31, "holes-2"),
        s(P.of("field-wall"), 8, 28, "wall-1"),
        s(P.of("field-wall-2"), 26, 21, "wall-2"),
        s(P.of("yard-stores"), 9, 27, "stores-1"),
        s(P.of("signal-stores"), 21, 9, "stores-2"),
        s(cat("shattered-trunk", "1x1"), 9, 8, "tree-1"),
        s(cat("shattered-trunk", "1x1"), 24, 23, "tree-2"),
        s(cat("shattered-trunk", "2x2"), 9, 34, "tree-3"),
        s(cat("shattered-trunk", "1x1"), 23, 9, "tree-6"),
        s(cat("shattered-trunk", "1x1"), 13, 0, "tree-7"),
        s(cat("shattered-trunk", "2x2"), 26, 8, "tree-8"),
        s(cat("shattered-trunk", "1x1"), 12, 26, "tree-9"),
        s(cat("shattered-trunk", "1x1"), 12, 14, "tree-10"),
        s(cat("shattered-trunk", "1x1"), 13, 12, "tree-4"),
        s(cat("shattered-trunk", "1x1"), 27, 27, "tree-5"),
    ), listOf(Paving(Pavement.ROAD, 6, 11, 17, 3), Paving(Pavement.ROAD, 20, 0, 3, 14, true), Paving(Pavement.ROAD, 21, 22, 3, 14, true)))

    /** Trench Lines (p.32): a fire trench with traverses, a support trench and the communication trenches between them, dug 3" deep from the top edge to the bottom one. */
    val oldFrontLine = field("old-front-line", "The Old Front Line", listOf("IX", "XII"), Setting.WET_MUD, listOf(
        s(P.of("fire-and-support-trenches-north"), 9, 0, "works-n"),
        s(P.of("fire-and-support-trenches-south"), 9, 17, "works-s"),
        s(cat("duckboards", "2x2"), 11, 16, "boards-1"),
        s(cat("duckboards", "2x2"), 9, 20, "boards-2"),
        s(cat("duckboards", "2x2"), 20, 3, "boards-3"),
        s(cat("duckboards", "2x2"), 22, 10, "boards-4"),
        s(cat("duckboards", "2x2"), 20, 23, "boards-5"),
        s(cat("duckboards", "2x2", 1), 16, 27, "boards-6"),
        s(cat("duckboards", "2x2"), 11, 6, "boards-7"),
        s(cat("strongpoint", "1"), 15, 14, "strong"),
        s(P.of("machine-gun-nest", 2), 24, 1, "nest-ne"),
        s(P.of("machine-gun-nest-2"), 8, 29, "nest-sw"),
        s(P.of("machine-gun-nest-3", 2), 24, 25, "nest-se"),
        s(P.of("dugout"), 15, 9, "dug-1"),
        s(P.of("shell-holes-4"), 16, 20, "holes-6"),
        s(P.of("barbed-wire-5"), 26, 5, "wire-1"),
        s(P.of("barbed-wire-3"), 24, 32, "wire-2"),
        s(cat("shattered-trunk", "1x1"), 12, 0, "trunk-9"),
        s(P.of("barbed-wire-6"), 8, 0, "wire-3"),
        s(P.of("shell-holes-5"), 16, 0, "holes-1"),
        s(P.of("shell-holes-6"), 16, 23, "holes-5"),
        s(P.of("shell-holes-7"), 26, 16, "holes-2"),
        s(P.of("shell-holes-8"), 13, 33, "holes-3"),
        s(P.of("stone-cross"), 26, 23, "cross"),
        s(cat("shattered-trunk", "1x1"), 8, 7, "trunk-1"),
        s(cat("shattered-trunk", "2x2"), 26, 8, "trunk-2"),
        s(cat("shattered-trunk", "1x1"), 24, 30, "trunk-7"),
        s(cat("shattered-trunk", "2x2"), 9, 34, "trunk-8"),
        s(cat("shattered-trunk", "1x1"), 27, 14, "trunk-3"),
        s(cat("shattered-trunk", "1x1"), 27, 19, "trunk-4"),
        s(cat("shattered-trunk", "1x1"), 8, 26, "trunk-5"),
    ))

    /** No Man's Land: an assault that stopped here, wrecks in two lines, tank traps, a broken causeway, a landship as low as the tanks and, behind it, a heap of spoil as the high ground (a second level at 5", p.29). */
    val tankGraveyard = field("tank-graveyard", "The Tank Graveyard", listOf("XII", "skirmish"), Setting.CLAY, listOf(
        s(cat("landship", "8x6"), 14, 15, "landship"),
        s(cat("wrecked-tank", "1"), 9, 4, "tank-1"),
        s(cat("wrecked-tank", "1"), 8, 12, "tank-2"),
        s(cat("wrecked-tank", "1"), 10, 23, "tank-3"),
        s(cat("wrecked-tank", "1", 2), 23, 7, "tank-4"),
        s(cat("wrecked-tank", "1", 2), 23, 19, "tank-5"),
        s(cat("wrecked-tank", "1", 2), 24, 24, "tank-6"),
        s(cat("wrecked-transport", "1"), 9, 20, "lorry-1"),
        s(cat("wrecked-transport", "1", 2), 22, 15, "lorry-2"),
        s(cat("station-platform", "10", 1, name = "Broken causeway"), 17, 1, "cause-n"),
        s(cat("station-platform", "8", 1, name = "Broken causeway"), 16, 28, "cause-s"),
        s(cat("tank-traps", "7"), 14, 6, "traps-1"),
        s(cat("tank-traps", "7"), 21, 27, "traps-2"),
        s(cat("tank-traps", "3", 1), 14, 21, "traps-3"),
        s(cat("tank-traps", "5"), 21, 10, "traps-4"),
        s(P.of("hamlet-church"), 22, 1, "wall-1"),
        s(P.of("hamlet-house", 2), 8, 30, "wall-2"),
        s(cat("swamp", "5x4", name = "Flooded ground"), 22, 11, "flood"),
        s(cat("spoil-heap", "1", 1), 15, 22, "heap"),
        s(P.of("shell-holes-9"), 10, 0, "holes-1"),
        s(P.of("shell-holes-10"), 22, 33, "holes-2"),
        s(cat("wire", "4x2"), 9, 17, "wire"),
        s(P.of("wayside-shrine"), 10, 8, "shrine"),
        s(P.of("stone-cross"), 22, 30, "cross"),
        s(P.of("fuel-drums"), 15, 12, "stack-1"),
        s(cat("shattered-trunk", "1x1"), 26, 22, "trunk-1"),
        s(P.of("salvage"), 8, 1, "stack-2"),
        s(cat("shattered-trunk", "2x2"), 8, 26, "trunk-2"),
        s(cat("shattered-trunk", "2x2"), 8, 10, "stump-1"),
        s(cat("shattered-trunk", "1x1"), 14, 0, "stump-3"),
        s(cat("shattered-trunk", "1x1"), 13, 10, "stump-2"),
    ), listOf(Paving(Pavement.ROAD, 16, 0, 5, 36, true)))

    /** Decimated Ruins (p.32): a star fort after the bombardment, XI's own table: its four corner bastions and the keep, the tallest, are the five objective pieces (p.97). */
    val brokenFort = field("broken-fort", "The Broken Fort", listOf("XI", "XII"), Setting.STONE_DUST, listOf(
        o(P.of("north-west-bastion"), 8, 7, Pos(10, 9), "obj-nw"),
        o(P.of("north-east-bastion", 1), 23, 8, Pos(26, 10), "obj-ne"),
        o(P.of("south-east-bastion", 2), 23, 25, Pos(26, 27), "obj-se"),
        o(P.of("south-west-bastion", 3), 8, 24, Pos(10, 26), "obj-sw"),
        o(P.of("the-keep"), 15, 15, Pos(18, 18), "obj-mid"),
        s(P.of("north-casemate"), 15, 8, "case-n"),
        s(P.of("south-casemate"), 15, 23, "case-s"),
        s(P.of("barrack-block"), 12, 0, "barrack"),
        s(P.of("gatehouse"), 8, 15, "gate"),
        s(P.of("magazine"), 24, 16, "magazine"),
        s(cat("shattered-trunk", "1x1"), 8, 32, "trunk-2"),
        s(P.of("dry-ditch"), 13, 33, "ditch"),
        s(P.of("outwork"), 23, 0, "ramp"),
        s(cat("debris", "1"), 22, 22, "rub-2"),
        s(P.of("shell-holes-11"), 8, 1, "ditch-1"),
        s(P.of("shell-holes-12"), 23, 31, "ditch-2"),
        s(cat("firing-step-wall", "4", name = "Curtain wall"), 22, 14, "wall-1"),
        s(cat("shattered-trunk", "1x1"), 8, 35, "trunk-3"),
        s(P.of("fort-stores"), 9, 34, "stores-1"),
        s(P.of("fort-stores-2"), 21, 11, "stores-2"),
    ), listOf(Paving(Pavement.FLAGSTONES, 13, 13, 10, 10), Paving(Pavement.FLAGSTONES, 13, 23, 10, 6), Paving(Pavement.COBBLES, 6, 17, 7, 2), Paving(Pavement.COBBLES, 23, 17, 7, 2)), levels = listOf(3, 5, 6))

    /** No Man's Land: a mine blown under the line, its crater in the middle, the cut trench at both ends and a spoil heap over it. */
    val mineCrater = field("mine-crater", "The Mine Crater", listOf("skirmish", "XII"), Setting.CHALK, listOf(
        s(cat("great-crater", "12x12", name = "The mine crater"), 12, 12, "crater"),
        s(P.of("cut-trench-north"), 16, 2, "cut-n"),
        s(P.of("cut-trench-south"), 17, 24, "cut-s"),
        s(cat("spoil-heap", "1", 2), 8, 5, "heap"),
        s(P.of("pumping-house"), 22, 2, "pump"),
        s(P.of("ruined-chapel"), 8, 26, "chapel"),
        s(P.of("dugout-roof-2"), 23, 26, "dugout"),
        s(cat("shattered-trunk", "2x2"), 9, 13, "trunk-1"),
        s(cat("shattered-trunk", "2x2"), 25, 11, "trunk-2"),
        s(cat("shattered-trunk", "2x2"), 13, 24, "trunk-5"),
        s(cat("shattered-trunk", "1x1"), 9, 35, "stump-5"),
        s(cat("shattered-trunk", "2x2"), 10, 22, "trunk-3"),
        s(cat("shattered-trunk", "1x1"), 14, 26, "stump-6"),
        s(cat("shattered-trunk", "1x1"), 13, 26, "stump-7"),
        s(cat("shattered-trunk", "1x1"), 27, 24, "trunk-9"),
        s(cat("shattered-trunk", "2x2"), 26, 22, "trunk-4"),
        s(cat("felled-tree", "5x2"), 20, 34, "tree-2"),
        s(cat("wire", "4x2"), 24, 16, "wire-1"),
        s(P.of("barbed-wire-7"), 8, 17, "wire-2"),
        s(P.of("wayside-shrine"), 25, 31, "shrine"),
        s(P.of("stone-cross"), 12, 0, "cross"),
        s(P.of("sappers-stores"), 14, 35, "stack"),
        s(P.of("sappers-stores-2"), 24, 14, "stack-2"),
        s(cat("shattered-trunk", "2x2"), 8, 11, "trunk-6"),
        s(cat("shattered-trunk", "2x2"), 8, 0, "trunk-7"),
        s(cat("shattered-trunk", "1x1"), 8, 14, "trunk-8"),
        s(cat("shattered-trunk", "1x1"), 8, 22, "stump-1"),
    ))

    /**
     * SCENARIOS-31: III's own table, No Man's Land (Rulebook p.81, p.32): a bombed pilgrim shrine, not one of the six in [all]. Every piece has its twin turned half way
     * round. The two late Reliquaries, (18, 15) and (18, 21), stand in the open court; no wall, prop, trench or shell hole lies within 2" of any of the six.
     */
    val pilgrimShrine = MapLayout("pilgrim-shrine", "The Pilgrims' Shrine", Maps.W, Maps.H, listOf(
        Placement(P.of("stone-cross").with(name = "Processional cross"), 17, 17, central = true, id = "cross"),
        Placement(P.of("pilgrims-chapel"), 15, 0, id = "chapel"),
        Placement(P.of("shrine-cloister"), 9, 9, id = "cloister"),
        Placement(P.of("fallen-belfry"), 9, 17, id = "belfry"),
        Placement(P.of("pilgrims-crypt"), 9, 24, id = "crypt"),
        Placement(P.of("wayside-shrine"), 8, 5, id = "shrine"),
        Placement(P.of("trench-end"), 8, 31, id = "trench"),
        Placement(P.of("barbed-wire-5"), 14, 24, id = "wire"),
        Placement(P.of("shell-holes-3"), 15, 9, id = "holes-1"),
        Placement(P.of("shell-holes-5"), 9, 1, id = "holes-2"),
        Placement(P.of("pilgrims-graves"), 11, 0, id = "graves-1"),
        Placement(P.of("pilgrims-graves-2"), 14, 12, id = "graves-2"),
        Placement(cat("shattered-trunk", "2x2"), 14, 22, id = "tree"),
    ), "map.pilgrim_shrine_blurb", listOf(3, 5), "map.pilgrim_shrine_scene", "map.pilgrim_shrine_logic", listOf("III"), setting = Setting.CHALK,
        paving = listOf(Paving(Pavement.FLAGSTONES, 14, 11, 8, 14), Paving(Pavement.FLAGSTONES, 16, 9, 4, 18, true), Paving(Pavement.COBBLES, 6, 15, 8, 2), Paving(Pavement.COBBLES, 22, 19, 8, 2)) +
            listOf(10 to 4, 22 to 4, 10 to 28, 22 to 28).map { (x, y) -> Paving(Pavement.FLAGSTONES, x, y, 4, 4) })   // the stations of the first four

    val all: List<MapLayout> = listOf(gunLine, commandPost, oldFrontLine, tankGraveyard, brokenFort, mineCrater)
}
