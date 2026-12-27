package tc.engine.sim

/** Tables the app no longer has, kept for the rules' tests that count on their squares. */
object TestTables {
    private val TP = TerrainPieces
    private fun O(p: Piece, x: Int, y: Int, mx: Int, my: Int, id: String) = Placement(p, x, y, id = id, objective = Pos(x + mx, y + my))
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
}
