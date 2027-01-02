package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Dress
import tc.engine.sim.FeatureKind
import tc.engine.sim.Look
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainPieces.StatueFigure

/** APP-271: what stands or lies on a cell, for the rangefinder: keys of the text catalogs, those of the map builder's pieces (`piece.`) where one fits. */
object TerrainNames {
    const val GROUND = "terrain.ground"
    private const val OBSTACLE = "terrain.obstacle"
    private const val RAISED = "terrain.raised"
    private const val DECK = "terrain.deck"

    /** The name of an obstacle that looks like [l]. */
    fun of(l: Look): String = when (l) {
        Look.NONE -> OBSTACLE
        Look.BARREL -> "piece.barrels"; Look.CRATES -> "piece.crates"; Look.ROCKS -> "piece.rocks"; Look.DEBRIS -> "piece.debris"; Look.HEDGE -> "piece.hedge"
        Look.SANDBAGS -> "piece.sandbags"; Look.STONE_WALL -> "terrain.stone-wall"; Look.PILLAR -> "piece.pillar"; Look.CRATE_STACK -> "piece.crate-stack"; Look.WRECK -> "piece.wreck"
        Look.PLANKS -> "piece.barricade"; Look.FENCE -> "piece.fence"; Look.LEDGE, Look.MASONRY -> "piece.masonry-wall"; Look.BUNKS -> "terrain.bunks"; Look.BEAMS -> "piece.fallen-beams"
        Look.CART -> "piece.wrecked-cart"; Look.AMMO -> "piece.ammo-boxes"; Look.SHELLS -> "piece.spent-shells"; Look.TANK -> "piece.wrecked-tank"; Look.TRUCK -> "piece.wrecked-transport"
        Look.GUN -> "piece.wrecked-gun"; Look.WAGON -> "piece.wagon-on-side"; Look.BOILER -> "piece.boiler"; Look.TRUNK -> "piece.shattered-trunk"; Look.TANK_TRAP -> "piece.tank-traps"
    }

    /** The name of ground, or of a cell nobody enters, that is [t] and nothing more is known of. */
    fun of(t: Terrain): String = when (t) {
        Terrain.OPEN -> GROUND
        Terrain.COVER, Terrain.BLOCKER -> OBSTACLE
        Terrain.WALL -> "terrain.wall"
        Terrain.DIFFICULT -> "terrain.difficult"
        Terrain.DANGEROUS -> "terrain.dangerous"
        Terrain.TRENCH -> "piece.trench"
    }

    /** APP-299: an obstacle that looks like [l] in a piece drawn as [d]. */
    private fun of(l: Look, d: Dress?): String = when (l) {
        Look.TANK -> when (d) { Dress.LIGHT_TANK -> "piece.light-tank"; Dress.HEAVY_TANK -> "piece.heavy-tank"; Dress.TANK_HUNTER -> "piece.tank-hunter"; Dress.LANDSHIP_WRECK -> "piece.landship"; else -> of(l) }
        Look.TRUCK -> if (d == Dress.LORRY) "piece.wrecked-lorry" else of(l)
        Look.GUN -> when (d) { Dress.MACHINE_GUN, Dress.MACHINE_GUN_PIT -> "piece.wrecked-machine-gun"; Dress.MORTAR, Dress.MORTAR_PIT -> "piece.wrecked-mortar"; Dress.GREAT_GUN, Dress.GREAT_GUN_PIT -> "piece.wrecked-siege-gun"; else -> of(l) }
        Look.BOILER -> when (d) { Dress.FURNACE -> "piece.furnace"; Dress.ENGINE -> "piece.steam-engine"; Dress.PIPES -> "piece.pipes"; else -> of(l) }
        Look.AMMO -> when (d) { Dress.ROUNDS, Dress.ROUNDS_OPEN -> "piece.cartridge-boxes"; Dress.GRENADES, Dress.GRENADES_OPEN -> "piece.grenade-boxes"; Dress.SHELL_BOXES, Dress.SHELL_BOXES_OPEN -> "piece.shell-boxes"; else -> of(l) }
        else -> of(l)
    }

    /** A piece drawn as [d] whose cells do not say what it is; null when they do. */
    private fun of(d: Dress?): String? = when (d) {
        Dress.WAGON -> "piece.railway-wagon"; Dress.WATER_TOWER -> "piece.water-tower"; Dress.CHIMNEY -> "piece.chimney-stump"; Dress.COAL -> "piece.coal-heap"; Dress.CRANE -> "piece.quay-crane"
        Dress.BARGE -> "piece.barge"; Dress.FOUNTAIN -> "piece.fountain"; Dress.WINDMILL -> "piece.windmill-stump"; Dress.PILLBOX -> "piece.pillbox"; Dress.FELLED_TREE -> "piece.felled-tree"
        Dress.LANDSHIP -> "piece.landship"; Dress.SPOIL -> "piece.spoil-heap"; Dress.STRONGPOINT -> "piece.strongpoint"; Dress.CROSS -> "terrain.cross"; Dress.SHRINE -> "piece.shrine"
        Dress.SILO -> "piece.silo"; Dress.BLAST_FURNACE -> "piece.blast-furnace"
        else -> null
    }

    /** What stands on [c]; [side]: it was met from the side, so on a bare cell it is the edge of higher ground, a deck, or the part of a building that stands over it. */
    fun of(board: Board, c: Pos, side: Boolean = false): String {
        val f = board.featureAt(c); val t = board.at(c)
        if (board.hasPiece(c)) return if (c in board.guns) "prompt.gun_battery" else "terrain.altar"
        if (t == Terrain.WALL) return when (f?.kind) {
            FeatureKind.LAVA -> "piece.lava"
            FeatureKind.TOWER -> "piece.tower"
            FeatureKind.LANDMARK -> when (StatueFigure.of(f.kind, f.name)) {
                StatueFigure.SAINT -> "piece.statue-saint"; StatueFigure.ANGEL -> "piece.statue-angel"; StatueFigure.HORSEMAN -> "piece.statue-horseman"
                null -> of(f.dress) ?: "terrain.landmark"
            }
            else -> of(f?.dress) ?: of(t)
        }
        if (board.obstacleAt(c) > 0) return if (f?.dress == Dress.GRAVES && board.lookAt(c) == Look.STONE_WALL) "terrain.graves" else board.lookAt(c).let { if (it == Look.NONE) of(f?.dress) else null } ?: of(board.lookAt(c), f?.dress)
        if (!side) return ground(board, c)
        return of(f?.dress) ?: when {
            c.up != 0 || board.deckOver(c) != null -> DECK
            board.underLintel(c) || f?.kind == FeatureKind.RUINED_BUILDING || f?.kind == FeatureKind.RUINED_CORNER || f?.kind == FeatureKind.TOWER -> "piece.masonry-wall"
            listOf(0 to 1, 1 to 0, 0 to -1, -1 to 0).any { (dx, dy) -> c.step(dx, dy).let { board.inBounds(it) && board.groundAt(it) < board.groundAt(c) } } -> RAISED
            else -> OBSTACLE
        }
    }

    /** The ground of [c] and what lies flat on it, whatever stands there. */
    fun ground(board: Board, c: Pos): String {
        val f = board.featureAt(c); val t = board.at(c)
        board.elements[c]?.let { return "terrain.element" }
        return when {
            c in board.fire -> "terrain.fire"
            t == Terrain.TRENCH -> if (f?.dress == Dress.CANAL) "piece.canal" else of(t)
            t == Terrain.DIFFICULT || t == Terrain.DANGEROUS -> when {
                f?.dress == Dress.ICHOR_PIT -> "piece.ichor-pit"
                f?.kind == FeatureKind.STREAM -> "piece.stream"
                f?.kind == FeatureKind.SWAMP -> "piece.swamp"
                f?.kind == FeatureKind.BARBED_WIRE -> "piece.wire"
                f?.kind == FeatureKind.CRATER_FIELD -> "piece.craters"
                f?.kind == FeatureKind.LAVA -> "piece.lava"
                else -> of(t)
            }
            c.up != 0 -> of(f?.dress) ?: DECK
            else -> GROUND
        }
    }
}
