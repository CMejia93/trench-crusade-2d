package tc.engine.play

import java.io.DataOutputStream
import java.io.File
import kotlin.test.Test
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.PieceCatalog
import tc.engine.sim.Placement

/** APP-299: writes the 3D mesh of pieces to the folder PIECE_MESH names, for a picture drawn outside the app; PIECE_IDS: which, all of the catalogue when it is not set. Does nothing without them. */
class PieceMeshDump {
    @Test fun writesTheMeshesAskedFor() {
        val dir = System.getenv("PIECE_MESH")?.let(::File) ?: return
        dir.mkdirs(); val ids = System.getenv("PIECE_IDS")?.split(',')
        fun write(name: String, m: TableMesh) = DataOutputStream(File(dir, "$name.mesh").outputStream().buffered()).use { o ->
            o.writeInt(m.vertexCount); o.writeInt(m.indices.size)
            for (a in listOf(m.positions, m.normals, m.colors, m.surfaces)) for (v in a) o.writeFloat(v)
            for (i in m.indices) o.writeInt(i)
        }
        for (e in PieceCatalog.entries) if (ids == null || e.id in ids) {
            val p = e.piece() ?: continue
            val b = runCatching { Maps.board(MapLayout("p", "P", p.w + 2, p.h + 2, listOf(Placement(p, 1, 1, single = true)), zone = 0)) }.getOrNull() ?: continue
            write(e.id, TableMeshes.build(b))
        }
        // one size of a piece: "silo:6x3"
        for (i in ids.orEmpty()) if (':' in i) { val p = PieceCatalog.entry(i.substringBefore(':'))!!.piece(i.substringAfter(':'))!!; write(i.replace(':', '-'), TableMeshes.build(Maps.board(MapLayout("p", "P", p.w + 2, p.h + 2, listOf(Placement(p, 1, 1, single = true)), zone = 0)))) }
        if (ids == null || "battery" in ids) write("battery", TableMeshes.build(tc.engine.sim.Board(4, 4, List(16) { tc.engine.sim.Terrain.OPEN }, List(16) { 0 }, guns = setOf(1, 2).flatMap { x -> listOf(tc.engine.sim.Pos(x, 1), tc.engine.sim.Pos(x, 2)) }.toSet())))
    }
}
