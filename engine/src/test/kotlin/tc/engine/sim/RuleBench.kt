package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.AttackContext
import tc.engine.rules.RangeBand
import tc.engine.rules.Resolver

/** TEST-22: the small table the one-rule tests share: models set on open ground, the first one Activated. */
internal fun bench(vararg ms: Triple<Int, String, Pos>, chooser: BloodChooser = NoChoice, board: Board = Board(40, 12, List(480) { Terrain.OPEN }), activate: Boolean = true): GameState {
    val data = TestShared.data
    val g = GameState(data, board, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
    g.choosers[0] = chooser; g.choosers[1] = chooser
    g.startTurn(SeededRng(1))
    if (activate) g.beginActivation(g.models[0])
    return g
}

internal fun at(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, Pos(x, y))

/** An attack outside any game, between two model keys. */
internal fun odds(att: String, weapon: String, def: String, cover: Boolean = false, range: RangeBand = RangeBand.SHORT) =
    Resolver.resolve(TestShared.data, AttackContext(att, weapon, def, range = range, targetInCover = cover, targetActivated = true, enforceLoadout = false)).spec

/** One attack of model 0 on model 1 with these dice; the rest are 4s. */
internal fun GameState.hit(weapon: String, vararg dice: Int) =
    resolveAttack(models[0], data.weapon(weapon), models[1], ScriptedRng(dice.toList() + List(40) { 4 }))

internal fun GameState.casts(spell: String) = legalActions().filterIsInstance<Action.Cast>().filter { it.spell == spell }
