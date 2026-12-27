package tc.engine.sim

/** Tables the app no longer has, kept for the rules' tests that count on their squares. */
object TestTables {
    private val TP = TerrainPieces
    private fun O(p: Piece, x: Int, y: Int, mx: Int, my: Int, id: String) = Placement(p, x, y, id = id, objective = Pos(x + mx, y + my))
    private fun C(p: Piece, id: String, m: Pos) = Placement(p, (36 - p.w) / 2, (36 - p.h) / 2, central = true, id = id, objective = m)
    private fun S(p: Piece, x: Int, y: Int, id: String? = null) = Placement(p, x, y, id = id)

    /** SCENARIOS-22's plain table of II Hunt for Heroes, until the Command Post (SCENARIOS-29). */
    val brokenManors = MapLayout(
        "broken-manors", "Broken Manors", 36, 36, listOf(
            O(TP.objectiveRuin(8, 6, 1, "Ruined manor"), 14, 5, 4, 3, "obj-q1"),
            O(TP.objectiveRuin(8, 6, 0, "Ruined chapel"), 8, 15, 3, 3, "obj-q2"),
            S(TP.gunDeck(6, 4), 8, 0, "deck"),
            S(TP.scaffoldTower(4, 5), 24, 9, "tower"),
            S(TP.statue(TerrainPieces.StatueFigure.ANGEL), 16, 13),
            S(TP.sandbagsV(4), 10, 7),
            S(TP.supplyDump(), 24, 3),
            S(TP.rubbleHeap(1, "Rubble spill"), 9, 12),
        ),
        "map.broken_manors_blurb", levels = listOf(3, 5),
        scene = "map.broken_manors_scene", logic = "map.broken_manors_logic", madeFor = listOf("II"),
    )

    /** SCENARIOS-22's plain table of XI The High Ground, until the Broken Fort (SCENARIOS-29): towers of 5" and, in the middle, 6" on its five objectives. */
    val fiveSummits = MapLayout(
        "five-summits", "Five Summits", 36, 36, listOf(
            C(TP.scaffoldTower(6, 6, name = "High scaffold"), "obj-mid", Pos(18, 18)),
            O(TP.scaffoldTower(5, 5), 8, 7, 2, 3, "obj-q1"),
            O(TP.scaffoldTower(5, 5), 8, 24, 2, 2, "obj-q2"),
            S(TP.statue(TerrainPieces.StatueFigure.SAINT), 17, 9),
            S(TP.sandbagsV(4), 10, 16),
            S(TP.rubbleHeap(2, "Rubble corner"), 15, 4),
            S(TP.supplyDump(), 9, 1),
            S(TP.craterField(4, 3), 16, 0),
            S(TP.gunDeck(6, 4), 20, 0, "deck"),
        ),
        "map.five_summits_blurb", levels = listOf(3, 5, 6),
        scene = "map.five_summits_scene", logic = "map.five_summits_logic", madeFor = listOf("XI"),
    )
}
