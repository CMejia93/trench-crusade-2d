package tc.engine.roster

/**
 * The ready-made warbands the app lists next to the saved ones (match setup, simulator, quick match), so there is always something to pick.
 * They are checked like any other warband. Moved here from the app (APP-14) so the quick match tests can use them; BUILDER-16's templates
 * will take their place.
 */
object Samples {
    val WARBANDS = listOf(
        Roster("Sample: Sultanate elite guard", mapOf("yuzbasi+janissary-veteran" to 1, "brazen-bull" to 1, "janissary+combat-helmet" to 1, "jabirean-alchemist" to 1, "sultanate-sapper" to 1), 700),
        Roster("Sample: Sultanate azeb horde", mapOf("yuzbasi" to 1, "lion-of-jabir" to 1, "azeb-skirmisher+light-skirmishers" to 6, "azeb-skirmisher+~jezzail+~trench-club+shotgun+trench-knife+standard-armour+gas-mask" to 1, "azeb-skirmisher+~jezzail+~trench-club+flamethrower+trench-knife" to 3), 700),
        Roster("Sample: Court infernal elite", mapOf("praetor" to 1, "desecrated-saint" to 1, "hell-knight+fear-upgrade+heavy-flamethrower" to 1, "sorcerer" to 1, "pit-locust" to 1), 700),
        Roster("Sample: Court rabble and fiends", mapOf("praetor" to 1, "yoke-fiend" to 5, "yoke-fiend+~trench-club+restraining-muzzle+shotgun" to 3, "wretched" to 4, "wretched+~trench-club+arquebus" to 3), 700),
        Roster("Sample: New Antioch elite squad", mapOf("lieutenant+combat-helmet" to 1, "sniper-priest" to 2, "trench-cleric+dup:pistol" to 1, "mech-infantry" to 3, "combat-medic" to 1), 700),
        Roster("Sample: New Antioch rifle line", mapOf("lieutenant+combat-helmet" to 1, "yeoman" to 4, "yeoman+mountaineer-kit" to 3, "shock-trooper" to 3, "combat-engineer" to 1, "combat-medic" to 1), 700),
    )
}
