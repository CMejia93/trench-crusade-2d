package tc.engine.sim

import tc.engine.data.GameData

/**
 * One bundled data set and one dice-odds cache for every test class that runs in the same JVM. Loading and parsing the data, and working the same attack odds
 * out again, is a large part of what the whole-game tests spend. Both are read-only apart from the cache filling up, which is thread-safe.
 */
object TestShared {
    val data: GameData by lazy { GameData.loadBundled() }
    val cache: OddsCache by lazy { OddsCache(data) }
}
