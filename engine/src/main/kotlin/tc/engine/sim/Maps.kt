package tc.engine.sim

/** A piece placed on the left half of the table; its half-turn twin lands on the right half, so neither side has the better ground. */
class Placement(
    val piece: Piece, val x: Int, val y: Int, val central: Boolean = false,
    /** A stable id for the feature (a half-turn pair gets `<id>-a` and `<id>-b`). Pieces without one are numbered by their place in the list. */
    val id: String? = null,
    /** Where the objective marker stands on this piece (table coordinates of the left-hand copy); null when the piece is not an objective. */
    val objective: Pos? = null,
    /** Painted exactly where it is, with no half-turn twin and no symmetry needed (every piece of a layout read from a file is single). */
    val single: Boolean = false,
    /** The id of the feature this piece is placed on top of (it may overlap that piece only). */
    val onTopOf: String? = null,
)

/**
 * A named table layout made of [TerrainPieces]. Every table is [W] x [H] inches: 37" x 37" of playing area between two deployment zones of 3" each
 * (the three outer columns), which the pieces never touch.
 */
class MapLayout(
    val id: String, val name: String, val w: Int, val h: Int, val placements: List<Placement>, val blurb: String = "",
    /** The raised levels the table has (2 or 3 of them, the first at 3" or more): flat ground at these heights, besides the ground level at 0". */
    val levels: List<Int> = emptyList(),
    /** The scene the table shows, in a line. */
    val scene: String = "",
    /** Why the pieces sit where they do: what each part of the table is for in play. */
    val logic: String = "",
    /** The ids of the scenarios (game modes) the table is built to serve best. */
    val madeFor: Set<String> = emptySet(),
    /** True for a prebuilt tournament layout; false when the terrain is set up live, alternating, in the order of [Maps.setupPlan]. */
    val fixedTournamentLayout: Boolean = true,
    /** The generator profile and seed the table came from, if it was generated. */
    val profileId: String? = null,
    val seed: Long? = null,
    /** Objective markers of a table whose objectives are bare points (the legacy tables); tables with objective pieces carry them in their features. */
    val objectives: List<Pos> = emptyList(),
)

object Maps {
    /** 37" of table between the deployment zones, plus 3" of zone on each side. */
    const val ZONE = 3
    const val PLAY = 37
    const val W = PLAY + 2 * ZONE
    const val H = PLAY

    private fun P(p: Piece, x: Int, y: Int) = Placement(p, x, y)
    private fun central(p: Piece, w: Int, h: Int): Placement {
        require((w - p.w) % 2 == 0 && (h - p.h) % 2 == 0) { "${p.name} cannot be centred on $w x $h" }
        return Placement(p, (w - p.w) / 2, (h - p.h) / 2, central = true)
    }

    /** Scenario I: the five objectives are kept clear; round them lie shell holes, wire, hedges, cover obstacles, wall fragments, a low rise (3") and a rock shelf (6"). */
    val noMansLand = MapLayout(
        "no-mans-land", "No Man's Land (legacy)", W, H,
        listOf(
            P(TerrainPieces.hill(9, 9, 3, "Low rise"), 4, 15),
            P(TerrainPieces.mesa(6, 4, 6, "Rock shelf"), 5, 2),
            P(TerrainPieces.craterField(7, 5), 15, 1),
            P(TerrainPieces.wireField(8, 2), 4, 26),
            P(TerrainPieces.barrels(), 8, 12),
            P(TerrainPieces.crates(2), 18, 13),
            P(TerrainPieces.rocks(), 17, 22),
            P(TerrainPieces.debris(), 4, 31),
            P(TerrainPieces.sandbagsV(4), 16, 29),
            P(TerrainPieces.ruinWallV(5), 16, 13),
            P(TerrainPieces.wreck(), 9, 29),
            P(TerrainPieces.crateStack(), 18, 7),
            P(TerrainPieces.pillar(), 12, 34),
            P(TerrainPieces.lowWallV(6), 14, 31),
            P(TerrainPieces.rocks(), 19, 10),
            P(TerrainPieces.barrels(), 19, 28),
        ),
        "Shell craters, wire, cover and sight-blocking obstacles, a 3\" rise and a 6\" rock shelf around five objectives.", levels = listOf(3, 6),
        scene = "The churned strip between two trench lines after a night barrage: craters, wire, wrecked carts and wall stubs.",
        logic = "The five objectives sit on cleared ground. Craters and wire fill the broad middle, so crossing it costs time; barrels, crates and wall stubs make a cover cache a short dash from each quarter objective; the rise and the rock shelf are the only high ground, one for each side.",
        madeFor = setOf("I"),
        objectives = listOf(Pos(21, 18), Pos(14, 10), Pos(28, 10), Pos(14, 26), Pos(28, 26)),
    )

    /** Scenario IX: four trench sections of 8" (each side can raid the two that lie within 8" of the enemy's zone), a 12" ruined tower with a spiral stair, a ruined building with a 3" floor, wire, obstacles. */
    val trenchLine = MapLayout(
        "trench-line", "Trench Line", W, H,
        listOf(
            P(TerrainPieces.trenchSection(8), 3, 4),
            P(TerrainPieces.trenchSection(8), 3, 31),
            P(TerrainPieces.tower(7, 12), 14, 12),
            P(TerrainPieces.ruinedBuilding(), 4, 12),
            P(TerrainPieces.wireField(10, 3), 8, 22),
            P(TerrainPieces.craterField(6, 4), 18, 3),
            P(TerrainPieces.barrels(), 17, 9),
            P(TerrainPieces.rocks(), 9, 27),
            P(TerrainPieces.debris(), 4, 27),
            P(TerrainPieces.ruinWallV(6), 6, 20),
            P(TerrainPieces.wreck(), 15, 31),
            P(TerrainPieces.crateStack(), 12, 34),
            P(TerrainPieces.pillar(), 4, 25),
            P(TerrainPieces.sandbagsV(6), 19, 24),
            P(TerrainPieces.lowWallV(4), 12, 29),
            P(TerrainPieces.crates(2), 13, 8),
        ),
        "Four trench sections, a 12\" ruined tower and a ruin with a 3\" floor: three levels of ground.", levels = listOf(3, 12),
        scene = "A shattered front line: two trench sections at each edge, a collapsed tower and a ruined strongpoint in the middle.",
        logic = "The 8\" trench sections lie wholly inside each side's raiding reach, so the Trench Raider deed is always on the table. The tower and the ruin give the high ground for Death From Above; wire and craters make the way over the middle a risk worth Risk It All; wreck and wall cover sit between, for Reaper and Personal Revenge.",
        madeFor = setOf("IX"),
    )

    /** Scenario XII: a three-tier temple platform (3", 6", 9") in the middle, ruins, lava, a rise and obstacles either side. */
    val highlands = MapLayout(
        "highlands", "Ziggurat Highlands", W, H,
        listOf(
            central(TerrainPieces.ziggurat(), W, H),
            P(TerrainPieces.hill(9, 9, 3, "Low rise"), 4, 3),
            P(TerrainPieces.lavaPool(6, 4), 5, 15),
            P(TerrainPieces.ruinedBuilding(), 4, 22),
            P(TerrainPieces.cornerRuin(), 3, 31),
            P(TerrainPieces.pillar(), 12, 13),
            P(TerrainPieces.barrels(), 12, 19),
            P(TerrainPieces.wreck(), 10, 34),
            P(TerrainPieces.craterField(8, 6), 14, 1),
            P(TerrainPieces.ruinWallV(5), 17, 8),
            P(TerrainPieces.wireField(6, 2), 14, 26),
            P(TerrainPieces.landmark(1, "Wayside shrine"), 14, 30),
            P(TerrainPieces.rocks(), 16, 34),
            P(TerrainPieces.crates(2), 3, 13),
            P(TerrainPieces.sandbagsV(4), 3, 17),
        ),
        "A 9\" ziggurat with ruins, lava and shell holes round it: levels at 3\", 6\" and 9\".", levels = listOf(3, 6, 9),
        scene = "A ruined temple platform raised above a scorched plain, with lava and shrines at its feet.",
        logic = "With no objectives and no Morale, the fight is for kills. The ziggurat in the middle is the one place to shoot down from, so both sides are pulled to it; ruins and pillars on each flank give covered lanes of advance, wire and lava keep the open corners costly.",
        madeFor = setOf("XII"),
    )

    /** A ruined village for skirmishes: ruined buildings, corner ruins, hedges, a stream with a bridge and a ford, obstacles. */
    val village = MapLayout(
        "village", "Ruined Village", W, H,
        listOf(
            P(TerrainPieces.ruinedBuilding(), 4, 3),
            P(TerrainPieces.ruinedBuilding(), 14, 10),
            P(TerrainPieces.cornerRuin(), 4, 14),
            P(TerrainPieces.mesa(6, 4, 6, "Rock shelf"), 12, 22),
            P(TerrainPieces.lowWallV(4), 4, 21),
            P(TerrainPieces.barrels(), 14, 3),
            P(TerrainPieces.crates(2), 17, 4),
            P(TerrainPieces.rocks(), 18, 18),
            P(TerrainPieces.ruinWallV(5), 13, 32),
            P(TerrainPieces.crateStack(), 13, 20),
            P(TerrainPieces.wreck(), 9, 33),
            P(TerrainPieces.stream(14, 3, 9), 10, 15),
            P(TerrainPieces.pillar(), 8, 10),
            P(TerrainPieces.sandbagsV(4), 8, 19),
            P(TerrainPieces.lowWallV(4), 5, 33),
            P(TerrainPieces.craterField(6, 4), 3, 26),
        ),
        "Ruined buildings with 3\" floors, a 6\" rock shelf, corner ruins, hedges and a stream with a bridge and a ford.", levels = listOf(3, 6),
        scene = "A shelled village: roofless houses, hedged gardens and a stream cutting the street.",
        logic = "Buildings stand a long dash apart so fighters, shooters and snipers each have a place to work; the stream forces a choice between the bridge and the ford; hedges and low walls link the houses into covered routes.",
        madeFor = setOf("skirmish"),
    )

    /** Marshland: a river through the middle (Dangerous, with a bridge and a ford), swamps, a 4\" ridge and a 3\" knoll. */
    val marsh = MapLayout(
        "marsh", "Black Marsh", W, H,
        listOf(
            central(TerrainPieces.stream(37, 8, 27, river = true, width = 3), W, H),
            P(TerrainPieces.swamp(9, 7), 4, 3),
            P(TerrainPieces.swamp(11, 8), 4, 26),
            P(TerrainPieces.ridge(11), 5, 14),
            P(TerrainPieces.hill(7, 7, 3, "Knoll"), 13, 5),
            P(TerrainPieces.craterField(5, 4), 15, 30),
            P(TerrainPieces.barrels(), 16, 16),
            P(TerrainPieces.crates(2), 3, 20),
            P(TerrainPieces.rocks(), 9, 20),
            P(TerrainPieces.ruinWallV(4), 13, 17),
            P(TerrainPieces.wreck(), 16, 22),
            P(TerrainPieces.debris(), 15, 34),
            P(TerrainPieces.pillar(), 9, 12),
            P(TerrainPieces.sandbagsV(4), 24, 8),
        ),
        "A river with a bridge and a ford, swamps, a 4\" ridge and a 3\" knoll.", levels = listOf(3, 4),
        scene = "Marshland cut by a slow black river, with reed swamps and a low ridge.",
        logic = "The river splits the table in two and only the bridge and the ford cross it, so every game is decided at two choke points; the swamps shut the far corners, the ridge and the knoll are the dry ground to shoot from.",
        madeFor = setOf("skirmish"),
    )


    // ------------------------------------------------------------------ more tables for Scenario I (Claim No Man's Land): the five objectives stay on clear flat ground

    /** Scenario I: a pulled-back gun line. */
    val artilleryPark = MapLayout(
        "artillery-park", "Artillery Park", W, H,
        listOf(
            P(TerrainPieces.mesa(6, 4, 6, "Gun platform"), 5, 12),
            P(TerrainPieces.hill(9, 9, 3, "Spoil heap"), 4, 27),
            P(TerrainPieces.gunPit(), 11, 3),
            P(TerrainPieces.gunPit(), 13, 30),
            P(TerrainPieces.wireField(6, 2), 5, 5),
            P(TerrainPieces.barrels(), 9, 8),
            P(TerrainPieces.wreck("Limber"), 17, 12),
            P(TerrainPieces.craterField(5, 4), 15, 14),
            P(TerrainPieces.crateStack("Ammunition dump"), 18, 21),
            P(TerrainPieces.sandbagsV(4), 18, 24),
            P(TerrainPieces.barrels(), 8, 23),
            P(TerrainPieces.rocks(), 3, 22),
            P(TerrainPieces.debris(), 4, 2),
            P(TerrainPieces.ruinWallV(5), 18, 32),
        ),
        "Gun pits, limbers and an ammunition dump round five objectives, a 6\" gun platform and a 3\" spoil heap.", levels = listOf(3, 6),
        scene = "An abandoned artillery park behind the old front: gun pits, limbers, shell dumps and the crater-pocked ground the battery answered on.",
        logic = "Each quarter objective has a gun pit just beyond it on the outer flank, so whoever holds it fights from sandbag cover. The centre objective is the junction of the supply track: only craters lie across its approach, and the ammunition dump and limber on either side of it are the one place to take cover. The gun platform and spoil heap are the high ground, one on each flank.",
        madeFor = setOf("I"),
    )

    /** Scenario I: a hamlet at a crossroads. */
    val chapelCrossroads = MapLayout(
        "chapel-crossroads", "Chapel Crossroads", W, H,
        listOf(
            P(TerrainPieces.ruinedBuilding("Chapel"), 9, 17),
            P(TerrainPieces.mesa(6, 4, 6, "Graveyard terrace"), 4, 26),
            P(TerrainPieces.hill(9, 9, 3, "Orchard knoll"), 4, 3),
            P(TerrainPieces.cornerRuin("Farmhouse corner"), 16, 3),
            P(TerrainPieces.lowWallV(7, "Lane hedge"), 7, 12),
            P(TerrainPieces.lowWallV(8, "Lane hedge"), 19, 24),
            P(TerrainPieces.ruinWallV(5, "Churchyard wall"), 16, 11),
            P(TerrainPieces.pillar("Grave cross"), 10, 25),
            P(TerrainPieces.pillar("Grave cross"), 10, 27),
            P(TerrainPieces.pillar("Grave cross"), 11, 29),
            P(TerrainPieces.landmark(1, "Wayside shrine"), 15, 30),
            P(TerrainPieces.barrels(), 19, 14),
            P(TerrainPieces.debris(), 5, 21),
            P(TerrainPieces.crates(2), 16, 33),
            P(TerrainPieces.rocks(), 14, 35),
        ),
        "A ruined chapel with a 3\" floor, a graveyard terrace, an orchard knoll, hedged lanes and a wayside shrine.", levels = listOf(3, 6),
        scene = "A hamlet at a crossroads: a roofless chapel with its graveyard, an orchard on a knoll and hedged lanes between farm walls.",
        logic = "The chapel stands one lane from the centre objective, so holding the middle means fighting through its doors and breaches. The quarter objectives lie on the lanes: a churchyard wall and a lane hedge cover one approach to each, the graveyard crosses break sight on the other. Knoll and terrace give the shooters a hill on either flank.",
        madeFor = setOf("I"),
    )

    /** Scenario I: flooded fields with dry causeways. */
    val drownedMeadows = MapLayout(
        "drowned-meadows", "Drowned Meadows", W, H,
        listOf(
            P(TerrainPieces.swamp(9, 6), 4, 4),
            P(TerrainPieces.swamp(8, 6), 4, 28),
            P(TerrainPieces.swamp(5, 7), 16, 2),
            P(TerrainPieces.swamp(5, 6), 17, 29),
            P(TerrainPieces.hill(9, 9, 3, "Dry knoll"), 4, 14),
            P(TerrainPieces.ridge(9, "Dyke"), 3, 24),
            P(TerrainPieces.lowWallV(8, "Field hedge"), 19, 10),
            P(TerrainPieces.lowWallV(6, "Field hedge"), 17, 16),
            P(TerrainPieces.debris(), 9, 11),
            P(TerrainPieces.crates(2), 12, 23),
            P(TerrainPieces.barrels(), 18, 24),
            P(TerrainPieces.pillar("Gatepost"), 19, 22),
            P(TerrainPieces.ruinWallV(4), 21, 24),
            P(TerrainPieces.rocks(), 14, 32),
            P(TerrainPieces.wreck("Sunken barge"), 9, 35),
        ),
        "Flooded meadows with dry causeways: four swamps, a 3\" knoll and a 4\" dyke round five objectives.", levels = listOf(3, 4),
        scene = "Flooded water-meadows after the dykes were blown: reed swamps, hedged fields on dry banks and a drowned barge.",
        logic = "The swamps (Dangerous in the middle, Difficult at the shore) fill the gaps between the objectives, so every objective is reached along a dry causeway rather than across the open. The centre objective is the crown of the meadow with a hedge on each side of it; the dyke and the knoll are the dry ground to shoot from, and the hedges give cover along the causeways.",
        madeFor = setOf("I"),
    )

    // ------------------------------------------------------------------ more tables for Scenario IX (Fields of Glory): raidable trenches, ground to dive from, ground worth a risk

    /** Scenario IX: a fortified strongpoint with a communication trench. */
    val redoubt = MapLayout(
        "redoubt", "The Redoubt", W, H,
        listOf(
            P(TerrainPieces.trenchSection(8), 3, 4),
            P(TerrainPieces.trenchSection(8), 3, 31),
            P(TerrainPieces.trenchBend(7, 5, "Communication trench"), 13, 11),
            P(TerrainPieces.ruinedBuilding("Command post"), 3, 14),
            P(TerrainPieces.tower(7, 12, "Observation tower"), 14, 22),
            P(TerrainPieces.wireField(2, 8), 11, 3),
            P(TerrainPieces.wireField(2, 8), 11, 26),
            P(TerrainPieces.craterField(6, 4), 14, 2),
            P(TerrainPieces.crateStack("Ammunition dump"), 17, 8),
            P(TerrainPieces.ruinWallV(5), 6, 22),
            P(TerrainPieces.sandbagsV(6), 6, 7),
            P(TerrainPieces.barrels(), 8, 11),
            P(TerrainPieces.pillar(), 10, 28),
            P(TerrainPieces.crates(2), 16, 31),
            P(TerrainPieces.wreck(), 9, 35),
        ),
        "Two raidable trench sections at each edge, a communication trench, a command post with a 3\" floor and a 12\" tower.", levels = listOf(3, 12),
        scene = "A fortified strongpoint: front trenches at both edges, a communication trench running toward the middle, a command post and an observation tower.",
        logic = "Each deployment edge has two straight 8\" trench sections inside the enemy's raiding reach (Trench Raider), screened by a wire belt in front of them (Risk It All). The communication trench is a covered way to the centre but cannot be raided. The tower and the command post floor are the high ground to dive from (Death From Above), and the cover between the lines gives Reaper and Personal Revenge their kills.",
        madeFor = setOf("IX"),
    )

    /** Scenario IX: wire belts in front of the trenches. */
    val wireGardens = MapLayout(
        "wire-gardens", "Wire Gardens", W, H,
        listOf(
            P(TerrainPieces.trenchSection(8), 3, 6),
            P(TerrainPieces.trenchSection(8), 3, 29),
            P(TerrainPieces.wireField(3, 12), 11, 2),
            P(TerrainPieces.wireField(3, 12), 11, 23),
            P(TerrainPieces.hill(7, 7, 3, "Spoil bank"), 13, 15),
            P(TerrainPieces.cornerRuin(), 5, 12),
            P(TerrainPieces.cornerRuin(), 5, 21),
            P(TerrainPieces.mesa(6, 4, 6, "Observation post"), 16, 3),
            P(TerrainPieces.crateStack(), 14, 12),
            P(TerrainPieces.sandbagsV(5), 20, 13),
            P(TerrainPieces.barrels(), 9, 9),
            P(TerrainPieces.rocks(), 15, 28),
            P(TerrainPieces.wreck(), 16, 24),
            P(TerrainPieces.craterField(6, 4), 15, 32),
        ),
        "Wire belts guard four raidable trench sections; two ruins, a spoil bank and a 6\" post to fight from.", levels = listOf(3, 6),
        scene = "Trenches sunk behind thick belts of barbed wire, with a spoil bank and two shelled farm ruins on the ground between.",
        logic = "A wire belt (Dangerous ground) runs in front of every trench section, so a raid always means a Risky Success Roll or a long way round through the gaps: the Trench Raider and Risk It All deeds pull against each other. The ruins and the observation post overlook the belts for Death From Above; the spoil bank in the middle is the one safe rest on the way across.",
        madeFor = setOf("IX"),
    )

    // ------------------------------------------------------------------ more tables for Scenario XII (Great War): no Morale, points for kills, so tables that bring the two sides into the fight

    /** Scenario XII: a ruined cathedral. */
    val cathedral = MapLayout(
        "cathedral", "Cathedral Ruins", W, H,
        listOf(
            central(TerrainPieces.colonnade(13, "Nave colonnade"), W, H),
            P(TerrainPieces.ruinedBuilding("Chapter house"), 4, 3),
            P(TerrainPieces.ruinedBuilding("Cloister"), 5, 28),
            P(TerrainPieces.cornerRuin("Transept"), 14, 8),
            P(TerrainPieces.mesa(6, 4, 6, "Choir loft"), 4, 14),
            P(TerrainPieces.ruinWallV(6, "Aisle wall"), 15, 22),
            P(TerrainPieces.pillar(), 13, 15),
            P(TerrainPieces.debris(), 10, 12),
            P(TerrainPieces.rocks(), 10, 17),
            P(TerrainPieces.landmark(1, "Altar"), 11, 19),
            P(TerrainPieces.barrels(), 3, 24),
            P(TerrainPieces.crates(2), 16, 2),
            P(TerrainPieces.sandbagsV(4), 19, 3),
            P(TerrainPieces.wreck("Fallen bell"), 17, 27),
            P(TerrainPieces.craterField(5, 4), 16, 30),
        ),
        "A pillared nave across the middle, two roofless halls, a transept and a 6\" choir loft.", levels = listOf(3, 6),
        scene = "A cathedral flattened by the guns: the nave's pillars still stand across the middle, with the roofless chapter house and cloister either side.",
        logic = "The colonnade fills the centre, so the straight way across is the most dangerous: pillars break every long shot and force the two lines into close fights among them. The halls and the transept on each flank are covered lanes round it, the choir loft is the single raised firing position, and the altar and wall pieces between the halls are choke points that bring flanking forces into contact.",
        madeFor = setOf("XII"),
    )

    /** Scenario XII: a rim of ridges round a chasm of hellfire. */
    val hellmouth = MapLayout(
        "hellmouth", "Hellmouth Rim", W, H,
        listOf(
            central(TerrainPieces.lavaPool(9, 7), W, H),
            P(TerrainPieces.ridge(11, "Brimstone rim"), 5, 10),
            P(TerrainPieces.ridge(9, "Brimstone rim"), 6, 25),
            P(TerrainPieces.hill(9, 9, 3, "Slag heap"), 4, 15),
            P(TerrainPieces.mesa(5, 3, 5, "Sulphur shelf"), 16, 2),
            P(TerrainPieces.lavaPool(6, 4), 5, 31),
            P(TerrainPieces.craterField(7, 5), 13, 30),
            P(TerrainPieces.ruinWallV(5), 14, 4),
            P(TerrainPieces.sandbagsV(4), 16, 22),
            P(TerrainPieces.wireField(5, 3), 3, 4),
            P(TerrainPieces.wreck(), 12, 35),
            P(TerrainPieces.crateStack(), 11, 6),
            P(TerrainPieces.barrels(), 3, 26),
            P(TerrainPieces.rocks(), 13, 18),
            P(TerrainPieces.debris(), 18, 9),
        ),
        "A lava chasm in the middle ringed by ridges, a slag heap, a sulphur shelf and wire: levels at 3\", 4\" and 5\".", levels = listOf(3, 4, 5),
        scene = "A chasm of hellfire opened in the middle of the field, its rim broken into ridges, slag heaps and sulphur shelves.",
        logic = "The Impassable chasm in the centre cannot be crossed, so both warbands must go round it and meet on the rim, where the ridges give the best firing positions and the slag heap and the shelf are the only ground to climb. Flyers can still cut across it. The crater fields and wreck cover on the outer flanks give a slower, covered way past the rim for a force that wants to flank.",
        madeFor = setOf("XII"),
    )

    // ------------------------------------------------------------------ more tables for plain skirmishes: balanced, with cover at every range

    /** Skirmish: an abandoned quarry. */
    val quarry = MapLayout(
        "quarry", "Quarry Works", W, H,
        listOf(
            P(TerrainPieces.mesa(6, 4, 6, "Quarry shelf"), 4, 3),
            P(TerrainPieces.mesa(7, 5, 3, "Spoil terrace"), 12, 2),
            P(TerrainPieces.hill(9, 9, 3, "Slag mound"), 10, 14),
            P(TerrainPieces.ruinedBuilding("Weigh house"), 4, 29),
            P(TerrainPieces.wreck("Mine cart"), 4, 23),
            P(TerrainPieces.wreck("Mine cart"), 8, 23),
            P(TerrainPieces.rocks("Boulders"), 3, 12),
            P(TerrainPieces.ruinWallV(4), 15, 10),
            P(TerrainPieces.sandbagsV(5), 16, 23),
            P(TerrainPieces.barrels(), 15, 29),
            P(TerrainPieces.crates(2), 17, 31),
            P(TerrainPieces.crateStack(), 14, 33),
            P(TerrainPieces.pillar(), 19, 25),
            P(TerrainPieces.craterField(5, 4), 5, 18),
        ),
        "Two shelves (6\" and 3\"), a slag mound, a weigh house with a 3\" floor, a line of mine carts and boulders.", levels = listOf(3, 6),
        scene = "An abandoned quarry works: cut rock shelves, spoil heaps, a roofless weigh house and a row of derailed mine carts.",
        logic = "Short fights on the rock: the two shelves give shooters a height to hold at each end, the slag mound blocks the long lane through the middle, the weigh house is the one building to fight over. Mine carts and boulders make a staggered line of cover across the open ground, so a charge always has something to run to.",
        madeFor = setOf("skirmish"),
    )

    /** Skirmish: a farmstead. */
    val farmstead = MapLayout(
        "farmstead", "Farmstead", W, H,
        listOf(
            P(TerrainPieces.ruinedBuilding("Barn"), 5, 4),
            P(TerrainPieces.cornerRuin("Farmhouse"), 5, 20),
            P(TerrainPieces.hill(9, 9, 3, "Hay field rise"), 11, 14),
            P(TerrainPieces.mesa(6, 4, 6, "Silo base"), 4, 28),
            P(TerrainPieces.lowWall(8, "Field boundary"), 14, 4),
            P(TerrainPieces.lowWallV(8, "Field boundary"), 14, 5),
            P(TerrainPieces.lowWall(6, "Garden hedge"), 11, 26),
            P(TerrainPieces.lowWallV(6, "Garden hedge"), 17, 24),
            P(TerrainPieces.stream(8, 2, 5), 13, 28),
            P(TerrainPieces.barrels(), 3, 16),
            P(TerrainPieces.crates(2), 7, 12),
            P(TerrainPieces.rocks(), 19, 5),
            P(TerrainPieces.wreck("Hay cart"), 8, 15),
            P(TerrainPieces.crateStack("Feed sacks"), 11, 24),
            P(TerrainPieces.pillar("Gatepost"), 19, 12),
            P(TerrainPieces.debris(), 4, 12),
        ),
        "A barn and a farmhouse with 3\" floors, a hay field rise, a silo base, hedged fields and a ditch.", levels = listOf(3, 6),
        scene = "A farmstead at the edge of the line: barn, farmhouse and silo, with hedged fields and an irrigation ditch between them.",
        logic = "The buildings sit at the corners so each side can hold one; the hedges join barn, farmhouse and gardens into covered routes that never block sight, so cover is plentiful but shooting lanes stay open. The ditch (with a bridge and a ford) and the hay rise cut the middle into short lanes.",
        madeFor = setOf("skirmish"),
    )

    /** The hand-built tables, kept as they were. */
    val handBuilt = listOf(
        noMansLand, artilleryPark, chapelCrossroads, drownedMeadows,
        trenchLine, redoubt, wireGardens,
        highlands, cathedral, hellmouth,
        village, marsh, quarry, farmstead,
    )

    /** The generated Claim No Man's Land tables: profile, seed and name. Each is rebuilt from its seed, so the quality report is the same every time. */
    class Preset(val id: String, val name: String, val profile: MapProfile, val seed: Long)
    val generatedPresets: List<Preset> = listOf(
        Preset("nml-broken-halls", "No Man's Land: Broken Halls", MapProfile.LEGACY_43x37, 1),
        Preset("nml-cinder-rise", "No Man's Land: Cinder Rise", MapProfile.LEGACY_43x37.copy(majorPairs = 6..8), 2),
        Preset("nml-wire-and-rubble", "No Man's Land: Wire and Rubble", MapProfile.LEGACY_43x37.copy(hazardPairs = 2..3), 3),
        Preset("nml-sunken-lane", "No Man's Land: Sunken Lane", MapProfile.LEGACY_43x37.copy(trenchCorridors = 1), 4),
        Preset("nml-smokescreen", "No Man's Land: Smokescreen", MapProfile.LEGACY_43x37.copy(smokeClouds = 2), 5),
    )

    private val generatedCache = java.util.concurrent.ConcurrentHashMap<String, MapGenSuccess>()

    /** The accepted result for a preset (generated on first use, then kept). */
    fun generate(pr: Preset): MapGenSuccess = generatedCache.getOrPut(pr.id) {
        when (val r = MapGenerator.generate(pr.profile, pr.seed)) {
            is MapGenSuccess -> MapGenSuccess(r.profile, r.seed, r.attempts, relabel(r.layout, pr), r.report)
            is MapGenFailure -> error("preset ${pr.id} could not be generated: $r")
        }
    }
    private fun relabel(l: MapLayout, pr: Preset) = MapLayout(pr.id, pr.name, l.w, l.h, l.placements, l.blurb, l.levels, l.scene, l.logic, l.madeFor, l.fixedTournamentLayout, l.profileId, l.seed, l.objectives)

    /** The table Claim No Man's Land is played on unless another is picked. */
    val defaultNoMansLand: MapLayout by lazy { generate(generatedPresets.first()).layout }

    val generated: List<MapLayout> by lazy { generatedPresets.map { generate(it).layout } }

    val all: List<MapLayout> by lazy { generated + handBuilt }
    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The objective markers of a table: those of its objective pieces, else the plain points the layout lists (empty when it has none). */
    fun objectivesOf(l: MapLayout): List<Pos> = board(l).objectiveFeatures.sortedBy { it.id }.map { it.objectiveMarker!! }.ifEmpty { l.objectives }

    /** The tables built for a scenario (game mode), best known first. */
    fun madeFor(scenarioId: String): List<MapLayout> = all.filter { scenarioId in it.madeFor }

    /** The objectives of Scenario I: the middle of the table and one in each quarter. Point-symmetric. */
    val noMansLandObjectives get() = noMansLand.objectives

    fun board(l: MapLayout): Board {
        val n = l.w * l.h
        val t = Array(n) { Terrain.OPEN }; val ht = IntArray(n); val ob = IntArray(n); val lk = Array(n) { Look.NONE }
        val owner = IntArray(n) { -1 }
        val smoke = HashSet<Pos>()
        val ladders = HashSet<Pos>()   // MOVE-5
        val sections = ArrayList<List<Pos>>()
        class Draft(val id: String, val piece: Piece, val pairId: String?, val marker: Pos?, val onTopOf: String?) { val cells = LinkedHashSet<Pos>(); var fixed = false }
        val drafts = ArrayList<Draft>()
        fun paint(p: Piece, ox: Int, oy: Int, id: String, pairId: String?, marker: Pos?, onTopOf: String?) {
            val d = Draft(id, p, pairId, marker, onTopOf)
            val base = onTopOf?.let { b -> drafts.indexOfFirst { it.id == b }.also { require(it >= 0) { "${l.id}: $id stands on $b, which is not placed before it" } } }
            val idx = drafts.size
            drafts += d
            val isSmoke = p.featureKind == FeatureKind.SMOKE
            for ((pos, c) in p.cells) {
                val x = ox + pos.x; val y = oy + pos.y
                require(x in 0 until l.w && y in 0 until l.h) { "${l.id}: ${p.name} leaves the table at $x,$y" }
                require(x in ZONE until l.w - ZONE) { "${l.id}: ${p.name} enters a deployment zone at $x,$y" }
                val i = y * l.w + x
                if (isSmoke) { smoke += Pos(x, y); d.cells += Pos(x, y); continue }
                if (base != null) {
                    require(owner[i] == base || owner[i] < 0) { "${l.id}: ${p.name} overlaps another piece than $onTopOf at $x,$y" }
                    if (c == Cell(Terrain.OPEN)) continue          // a plain-ground filler cell leaves the piece underneath as it is
                    t[i] = c.t; ht[i] = ht[i] + c.h; ob[i] = c.ob; lk[i] = c.look
                    if (c.ladder) ladders += Pos(x, y) else ladders -= Pos(x, y)
                    owner[i] = idx; d.cells += Pos(x, y)
                    drafts[base].fixed = true
                } else {
                    require(owner[i] < 0) { "${l.id}: ${p.name} overlaps another piece at $x,$y" }
                    owner[i] = idx; d.cells += Pos(x, y)
                    t[i] = c.t; ht[i] = c.h; ob[i] = c.ob; lk[i] = c.look
                    if (c.ladder) ladders += Pos(x, y)
                }
            }
            if (marker != null) {
                require(marker in d.cells) { "${l.id}: the objective marker $marker is not on ${p.name}" }
                require(t[marker.y * l.w + marker.x] != Terrain.WALL) { "${l.id}: the objective marker $marker is inside a wall" }
                d.fixed = true
            }
            p.sectionRow?.let { r -> sections += (0 until p.w).map { Pos(ox + it, oy + r) } }
        }
        for ((k, pl) in l.placements.withIndex()) {
            val base = pl.id ?: "f${k + 1}"
            if (pl.central || pl.single) {
                if (pl.central) require(pl.piece.isPointSymmetric) { "${l.id}: ${pl.piece.name} is not symmetric" }
                paint(pl.piece, pl.x, pl.y, base, null, pl.objective, pl.onTopOf)
            } else {
                paint(pl.piece, pl.x, pl.y, "$base-a", base, pl.objective, pl.onTopOf?.let { "$it-a".takeIf { _ -> l.placements.any { q -> q.id == it && !q.central && !q.single } } ?: it })
                val twinMarker = pl.objective?.let { Pos(l.w - 1 - it.x, l.h - 1 - it.y) }
                paint(pl.piece.rotated180(), l.w - pl.piece.w - pl.x, l.h - pl.piece.h - pl.y, "$base-b", base, twinMarker, pl.onTopOf?.let { "$it-b".takeIf { _ -> l.placements.any { q -> q.id == it && !q.central && !q.single } } ?: it })
            }
        }
        // setup order: the objective pieces first (the rulebook's first five pieces cover the objectives), then the large pieces, smoke last; players alternate
        val order = drafts.indices.sortedWith(compareBy<Int>(
            { if (drafts[it].marker != null) 0 else if (drafts[it].piece.featureKind == FeatureKind.SMOKE) 2 else 1 },
            { if (drafts[it].marker != null) 0 else -drafts[it].cells.size }, { drafts[it].id },
        ))
        val rank = IntArray(drafts.size); order.forEachIndexed { r, i -> rank[i] = r + 1 }
        val features = drafts.mapIndexed { i, d ->
            val maxH = d.cells.maxOfOrNull { c -> ht[c.y * l.w + c.x] + ob[c.y * l.w + c.x] } ?: 0
            TerrainFeature(d.id, d.piece.featureKind, d.piece.name, d.cells, d.marker, d.fixed || d.marker != null, d.onTopOf, d.pairId, rank[i], (rank[i] - 1) % 2, maxH)
        }
        return Board(l.w, l.h, t.toList(), ht.toList(), sections, ob.toList(), lk.toList(), features, smoke, ladders = ladders)
    }

    /** The terrain setup of a table as an alternating placement plan: the five objective pieces first, then the rest. */
    fun setupPlan(b: Board): List<SetupStep> = b.features.sortedBy { it.setupOrder }.map { SetupStep(it.setupOrder, it.id, it.placedBy) }
}
