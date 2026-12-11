package tc.engine.sim

import tc.engine.dice.Rng

/** Counts the dice an action consumes, so tests can check pool sizes (Bloodbath = 3 dice, +INJURY DICE, falls ...). */
internal class CountingRng(private val inner: Rng) : Rng {
    var n = 0
    override fun nextInt(bound: Int): Int { n++; return inner.nextInt(bound) }
}
