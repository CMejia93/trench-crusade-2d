package tc.app

import tc.engine.i18n.NameKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr

// APP-64: small phrases that many screens put into their sentences, each with its own singular and plural.

internal fun sinMarkers(n: Int) = Tr.n("ui.n.sin", n)
internal fun bloodMarkers(n: Int) = Tr.n("ui.n.blood", n)
internal fun enemies(n: Int) = Tr.n("ui.n.enemy", n)

/** [label], marked as the choice the game suggests when [on]. */
internal fun suggested(label: String, on: Boolean) = if (on) Tr.t("ui.suggested", "label" to label) else label

/** The AI style's name on the screen; [tc.engine.sim.Personality.name] is its id. */
internal fun styleName(p: tc.engine.sim.Personality) = Tr.t("ui.style.${p.name}")

/** What the map shows over a struck model for an attack's result id (`Motion.Strike.result`: "MISS", "OUT OF ACTION", ...). */
internal fun resultText(id: String) = Tr.t("ui.result." + id.replace(' ', '_')).let { if (it.startsWith("ui.")) id else it }

// Names a text mentions by itself rather than taking them from the game: they go into the text through a placeholder (tc.engine.i18n.Names).
internal fun ruleName(english: String) = Names.show(NameKind.RULE, Names.idOf(english), english)
internal fun weaponName(english: String) = Names.show(NameKind.WEAPON, Names.idOf(english), english)
internal fun modelName(english: String) = Names.show(NameKind.MODEL, Names.idOf(english), english)
