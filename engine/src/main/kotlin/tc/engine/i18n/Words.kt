package tc.engine.i18n

import tc.engine.dice.InjuryOutcome

/** Ordinary words the engine shows for its own enums (APP-64): the id stays the enum, only what is shown goes through [Tr]. */
fun InjuryOutcome.label(): String = Tr.t("word.outcome." + name.lowercase())
