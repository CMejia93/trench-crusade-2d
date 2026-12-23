package tc.engine.sim

import tc.engine.dice.SeededRng

/** SCENARIOS-16: tables as a player would build them, for the map builder's tests. */
object PlayerMaps {
    fun done(r: EditResult): EditResult.Done = r as? EditResult.Done ?: (r as EditResult.Refused).let { throw AssertionError("refused: ${it.reason} ${it.featureId} at ${it.cells.take(4)}") }
    fun piece(id: String, size: String? = null, turn: Int = 0): Piece = PieceCatalog.entry(id)!!.let { it.piece(size ?: it.first.key, turn)!! }

    val empty: MapLayout get() = MapEdit.empty("mine", "Mine")
    val unmirrored: MapLayout get() = done(MapEdit.setMirror(empty, false)).layout

    /** One edit chosen by [rng]: every kind of edit, on any piece, to any place, a few of them impossible. */
    fun randomEdit(l: MapLayout, rng: SeededRng): EditResult {
        val x = rng.nextInt(l.w + 4) - 2; val y = rng.nextInt(l.h + 4) - 2
        val some = l.placements.takeIf { it.isNotEmpty() }?.let { it[rng.nextInt(it.size)].id }
        return when (val k = rng.nextInt(20)) {
            in 0..8 -> {
                val e = PieceCatalog.entries[rng.nextInt(PieceCatalog.entries.size)]
                MapEdit.place(l, e.piece(e.sizes[rng.nextInt(e.sizes.size)].key, rng.nextInt(4))!!, x, y)
            }
            in 9..11 -> MapEdit.move(l, some ?: "none", x, y, twin = k == 9)
            in 12..14 -> MapEdit.turn(l, some ?: "none")
            15 -> MapEdit.resize(l, some ?: "none", l.placements.firstOrNull { it.id == some }?.piece?.ref?.let { r -> PieceCatalog.entry(r.id)!!.sizes.let { it[rng.nextInt(it.size)].key } } ?: "none")
            in 16..17 -> MapEdit.remove(l, some ?: "none")
            18 -> MapEdit.setMarker(l, some ?: "none", rng.nextInt(3) > 0)
            else -> MapEdit.setMirror(l, if (rng.nextInt(3) == 0) !l.mirror else l.mirror)
        }
    }

    /** A crowded table, not the same on both sides, that can still be played on: the offered pieces dropped at random between the zones, each kept only if the table stays playable. */
    val crowded: MapLayout by lazy {
        val rng = SeededRng(16); var l = unmirrored
        val offered = PieceCatalog.palette.values.flatten()
        var tries = 0
        while (l.placements.size < 22 && tries++ < 600) {
            val e = offered[rng.nextInt(offered.size)]; val s = e.offered[rng.nextInt(e.offered.size)]
            val r = MapEdit.place(l, e.piece(s.key, rng.nextInt(4))!!, 4 + rng.nextInt(28), rng.nextInt(36))
            if (r is EditResult.Done && MapValidator.playable(r.layout).playable) l = r.layout
        }
        l.with(id = "crowded")
    }

    /** Five objective pieces of four kinds, set one by one with the mirror off. */
    val fiveObjectives: MapLayout by lazy {
        var l = unmirrored
        for ((p, x, y) in listOf(Triple(piece("redoubt", "7"), 14, 14), Triple(piece("hall-end-doors", "8x6"), 8, 2), Triple(piece("sandbag-ring", "5-gaps2"), 22, 4),
            Triple(piece("hall-side-doors", "6x6", 1), 9, 26), Triple(piece("sandbag-ring", "7-gaps3"), 21, 25))) {
            val r = done(MapEdit.place(l, p, x, y)); l = done(MapEdit.setMarker(r.layout, r.id!!, true)).layout
        }
        for ((p, x, y) in listOf(Triple(piece("hedge", "6"), 10, 14), Triple(piece("wrecked-tank"), 24, 14))) l = done(MapEdit.place(l, p, x, y)).layout
        l.with(id = "five")
    }
}
