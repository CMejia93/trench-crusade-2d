package tc.engine.play

import kotlinx.serialization.Serializable
import tc.engine.campaign.MatchReport
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Pt

/**
 * APP-106: what a screen asks the game while the player aims, drags or plans, as data, so it can cross a wire. A screen builds one with [Ask] and passes it
 * to [GameDriver.query]; the functions of [InteractiveSession] that answer each are named beside it.
 */
@Serializable sealed interface Query {
    /** [InteractiveSession.dragTo] over the cells of the open prompt. */
    @Serializable data class DragTo(val x: Float, val y: Float, val retreat: Boolean = false, val dash: Boolean = false, val fine: Boolean = true) : Query
    /** [InteractiveSession.deploySnap]. */
    @Serializable data class DeploySnap(val model: Int, val x: Float, val y: Float, val up: Int = 0) : Query
    /** [InteractiveSession.batterySnap]. */
    @Serializable data class BatterySnap(val x: Float, val y: Float) : Query
    /** [InteractiveSession.routeFor], [InteractiveSession.routeTests] and [InteractiveSession.routeNotes] together. */
    @Serializable data class Route(val to: Pos, val retreat: Boolean = false, val dash: Boolean = false) : Query
    /** [InteractiveSession.pathPreview] and, with [remaining], [InteractiveSession.remainingField]. */
    @Serializable data class Path(val points: List<Pt>, val dash: Boolean = false, val remaining: Boolean = false) : Query
    /** [InteractiveSession.preview]. */
    @Serializable data class ModelPreview(val model: Int) : Query
    /** [InteractiveSession.pointWeapons]. */
    @Serializable data object PointWeapons : Query
    /** [InteractiveSession.previewPoint]; send its action to take it. */
    @Serializable data class PointAim(val id: String, val at: Pos, val sin: Int = 1) : Query
    /** [InteractiveSession.pointWays]. */
    @Serializable data class PointWays(val ids: List<String>, val at: Pos) : Query
    /** [InteractiveSession.coverFrom]. */
    @Serializable data class Cover(val model: Int, val at: Pos? = null) : Query
    /** BUILD-1: what a campaign must know of the finished match ([MatchReport.of]). [forces]: the campaign's models that play, [names]: the warbands, both by side. */
    @Serializable data class Report(val forces: List<List<Int>>, val names: List<String>) : Query
}

/** APP-106: the answer to a [Query], one kind for each shape of answer. */
@Serializable sealed interface Reply {
    @Serializable data class Snap(val snap: DragSnap?) : Reply
    /** [cells] null: no route. */
    @Serializable data class Route(val cells: List<Pos>?, val cost: Int, val tests: List<TestView>, val notes: List<String>) : Reply
    @Serializable data class Path(val path: PathView?, val remaining: List<List<Pt>>) : Reply
    @Serializable data class ModelPreview(val preview: Preview?) : Reply
    @Serializable data class PointWeapons(val list: List<PointAction>) : Reply
    @Serializable data class PointAim(val preview: PointPreview) : Reply
    @Serializable data class PointWays(val aim: PointAims) : Reply
    @Serializable data class Cover(val marks: List<CoverMark>) : Reply
    /** By side; empty while the match is not over. */
    @Serializable data class Report(val reports: List<MatchReport>) : Reply
}

/** A [query] and how to [read] its reply as what the screen wants. */
class Ask<R> private constructor(val query: Query, internal val read: (Reply) -> R) {
    companion object {
        private fun snap(q: Query): Ask<DragSnap?> = Ask(q) { (it as Reply.Snap).snap }
        fun dragTo(x: Float, y: Float, retreat: Boolean = false, dash: Boolean = false, fine: Boolean = true): Ask<DragSnap?> = snap(Query.DragTo(x, y, retreat, dash, fine))
        fun deploySnap(m: ModelState, x: Float, y: Float, up: Int = 0): Ask<DragSnap?> = snap(Query.DeploySnap(m.id, x, y, up))
        fun batterySnap(x: Float, y: Float): Ask<DragSnap?> = snap(Query.BatterySnap(x, y))
        fun route(to: Pos, retreat: Boolean = false, dash: Boolean = false): Ask<Reply.Route> = Ask(Query.Route(to, retreat, dash)) { it as Reply.Route }
        fun path(points: List<Pt>, dash: Boolean = false, remaining: Boolean = false): Ask<Reply.Path> = Ask(Query.Path(points, dash, remaining)) { it as Reply.Path }
        fun preview(m: ModelState): Ask<Preview?> = Ask(Query.ModelPreview(m.id)) { (it as Reply.ModelPreview).preview }
        fun pointWeapons(): Ask<List<PointAction>> = Ask(Query.PointWeapons) { (it as Reply.PointWeapons).list }
        fun pointAim(id: String, at: Pos, sin: Int = 1): Ask<PointPreview> = Ask(Query.PointAim(id, at, sin)) { (it as Reply.PointAim).preview }
        fun pointWays(ids: List<String>, at: Pos): Ask<PointAims> = Ask(Query.PointWays(ids, at)) { (it as Reply.PointWays).aim }
        fun cover(modelId: Int, at: Pos? = null): Ask<List<CoverMark>> = Ask(Query.Cover(modelId, at)) { (it as Reply.Cover).marks }
        fun report(forces: List<List<Int>>, names: List<String>): Ask<List<MatchReport>> = Ask(Query.Report(forces, names)) { (it as Reply.Report).reports }
    }
}
