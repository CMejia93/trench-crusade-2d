# Spanish glossary (APP-64)

Status: **DRAFT, waiting for Christian's approval.** No Spanish goes into the app before it is approved (gate after phase L0 of `docs/plans/2026-12-15-app-64-english-spanish.md`). The questions for Christian are in section 7.

## 1. Tone
- Neutral Latin American Spanish, informal `tú` ("Elige", "Toca", "Tu modelo"). Never `vosotros`, `usted` or `vos`.
- Labels and buttons are short: a verb or a noun, no article ("Guardar", "Opciones"). Spanish runs 20 to 30% longer, so shorten the sentence before shrinking the type.
- Sentence case, as Spanish does ("Nueva partida", not "Nueva Partida"). English game terms keep their capitals.
- Opening marks always: `¿…?`, `¡…!`.
- Rules text is precise, not pretty: every condition, limit and exception of the English is in the Spanish. Where the English is unclear, the Spanish is unclear in the same way.

## 2. Stays in English
### 2a. CAPS keywords: never translated, never re-cased
ACTION, AGONISING, AMMUNITION, ARMOUR PIERCING, ARTIFICIAL, ASSAULT, AUTOMATIC, BLACK GRAIL, BLAST, BLESSED, BLESSING MARKER, BLOCK, BLOOD MARKER, BLOODBATH, CLEAVE, CONSUMABLE, COVER, CRITICAL, CUMBERSOME, DANGEROUS TERRAIN, DEADLY, DEMONIC, DEPLOYABLE, DICE, DIFFICULT TERRAIN, ELITE, FEAR, FIRE, FIRETEAM, FLAMETHROWER, FLYING, FUMBLE, GAS, GOLEM, HEAVY, HELD, HERETIC, IGNORE (ARMOUR, COVER, DEFENDED OBSTACLE, ELEVATED, LONG RANGE), IMPASSABLE TERRAIN, IMPERVIOUS, INFECTION MARKER, INFILTRATOR, INJURY DICE, INJURY MODIFIER, INNATE, LEADER, LIMITED POTENTIAL, MERCENARY, MINED, NEGATE (anything), NEW ANTIOCH, PILGRIM, PISTOL, REGENERATE, RELOAD, RISKY, SCATTER, SHOTGUN, SHRAPNEL, SIN MARKER, SKIRMISHER, STRONG, SULTANATE, TOUGH, UNPROMOTABLE, and any other word the books print in capitals.

### 2b. Capitalised game terms
The "use" column sets the Spanish article and how the word is used, so every text says it the same way.

| Term | Use in Spanish |
|---|---|
| Activation, Activate | la Activation; the verb is "activar" ("activa a tu Yeoman") |
| Turn | el Turn (Turn 3) |
| Initiative | la Initiative |
| Success Roll, Risky Success Roll | la Success Roll (as "la tirada"); "una Risky Success Roll" |
| Injury Roll, Injury Table | la Injury Roll, la Injury Table |
| Morale Check | el Morale Check |
| Success, Critical Success, Failure | un Success, un Critical Success, un Failure |
| No Effect, Minor Hit, Down, Out of Action | "queda Down", "queda Out of Action", "sufre un Minor Hit" |
| Shaken | "queda Shaken" |
| Blood / Blessing / Sin / Infection Marker | el Blood Marker, los Blood Markers (English plural) |
| Move, Dash, Charge, Retreat, Shoot, Fight, Aim, Cast Spell (the ACTIONs) | el Dash, la Charge; "hace un Dash" |
| Charge Bonus, Diving Charge, Free Strike | el Charge Bonus, la Diving Charge, el Free Strike |
| Ranged Attack, Melee Attack | el Ranged Attack, el Melee Attack |
| Ranged Weapon, Melee Weapon, 1-Handed, 2-Handed, Off-Hand | el Ranged Weapon, "2-Handed" |
| Battlekit, Armoury, Armour, Shield, Headgear, Grenade, Equipment (the categories) | el Battlekit, la Armoury, la Armour, el Shield |
| Line of Sight, Defended Obstacle | la Line of Sight, el Defended Obstacle |
| Movement, Ranged, Melee, Armour (the Characteristics) | "su Movement" |
| Keyword, Ability, Goetic Spell, Goetic Power | el Keyword, la Ability, el Goetic Spell |
| Warband | la Warband, las Warbands |
| Glory, Ducats, Threshold Value | Glory (☼), ducats (◈), el Threshold Value |
| Victory Points (VP), Glorious Deed | los VP, el Glorious Deed |
| Fireteam, Bloodbath Roll | el Fireteam, la Bloodbath Roll |

### 2c. Names
Every model, weapon, item, rule, spell, faction, warband variant, scenario and map name, exactly as the data has it.

## 3. Ordinary words

| English | Spanish | | English | Spanish |
|---|---|---|---|---|
| hit (noun / verb) | impacto / impactar | | wound | herida |
| miss | fallo / fallar | | chance, odds | probabilidad |
| roll (noun / verb) | tirada / tirar | | re-roll | repetir la tirada |
| die, dice (the objects) | dado, dados | | total | total |
| cover (ordinary word) | cobertura | | range | alcance |
| long / short range | alcance largo / corto | | in the open | al descubierto |
| inches | `"` (6"), never "pulgadas" in labels | | away from | a … de |
| friendly / enemy | aliado / enemigo | | model | modelo |
| target | objetivo | | attacker / defender | atacante / defensor |
| side | bando | | opponent | rival |
| the AI | la IA | | match, game | partida |
| spend | gastar | | gain / lose / remove | ganar / perder / quitar |
| place | colocar | | pick, choose | elegir |
| weapon (ordinary word) | arma | | armour (ordinary word) | armadura |
| terrain | terreno | | wall / trench / wire | muro / trinchera / alambrada |
| climb / jump / fall | trepar / saltar / caer | | drop, ledge | caída, borde |
| charge (ordinary verb) | cargar contra | | shoot / fight (verbs) | disparar / luchar |
| evade | evadir | | free | gratis |
| cost | coste | | limit | límite |
| map, table | mapa, mesa | | cell | casilla |
| deploy | desplegar | | save / load | guardar / cargar |
| settings, options | opciones | | suggested | sugerido |
| tap / drag / hold | tocar / arrastrar / mantener pulsado | | not simulated | no simulado |
| within 6" | a 6" o menos | | more than 1" away | a más de 1" |
| up to | hasta | | at least | al menos |
| once per game | una vez por partida | | instead | en su lugar |
| can / must / cannot | puede / debe / no puede | | each / any | cada / cualquier |

## 4. Numbers
`58,3 %` (comma, and a space before %); dice, modifiers and inches as printed: `2D6`, `+1 DICE`, `-2 INJURY MODIFIER`, `6"`.

## 5. Rules for the templates (for whoever writes L1 to L3)
- Same placeholders in both languages, in any order (`I18nCatalogTest`).
- Names in placeholders have no gender: write round them ("{model} queda Down", not "{model} es derribado").
- Plurals: two keys (`….one`, `….many`), never "(s)" in Spanish.
- A colon after the rule's name stays in both languages ("Raining Blood: …"): the app shows such a label in full.
- The log's markers (`---`, `===`, two leading spaces) and model tags (`Yeoman#3(A)`) are added by the engine, never written in a template (`LogText`).
- Outcome and roll ids (`MISS`, `DOWN`, `RISKY DASH`, …) are compared by the code: never translate the id, only what is shown for it.

## 6. Samples

### Buttons
| English | Spanish |
|---|---|
| Play against the AI | Jugar contra la IA |
| Warband builder | Editor de Warbands |
| ▶ Activate Yeoman | ▶ Activar Yeoman |
| ⚡ Deploy rest | ⚡ Desplegar el resto |
| Let the game choose | Que elija el juego |

### Log lines
| English | Spanish |
|---|---|
| Turn 2: side A holds initiative | Turn 2: el bando A tiene la Initiative |
| Yeoman charges Janissary (move 6+4): reaches | Yeoman carga contra Janissary (Movement 6+4): llega |
| Yeoman fails a Risky roll in Dangerous terrain | Yeoman falla una tirada Risky en terreno Dangerous |
| Janissary's side spends 2 of Yeoman's Blood Markers: -2 to hit | El bando de Janissary gasta 2 Blood Markers de Yeoman: -2 para impactar |
| Janissary's TOUGH turns Out of Action into Down | El TOUGH de Janissary convierte Out of Action en Down |

### Prompts
| English | Spanish |
|---|---|
| Incoming attack: spend its Blood Markers? | Te atacan: ¿gastas sus Blood Markers? |
| You have the Initiative | Tienes la Initiative |
| Your shot strays: pick which of your models takes it | Tu disparo se desvía: elige cuál de tus modelos lo recibe |
| Tap a highlighted cell to evade to | Toca una casilla resaltada para evadir |
| Charger's chance to arrive: 58% if you stay, 33% if you evade. | Probabilidad de que llegue: 58 % si te quedas, 33 % si evades. |

### Card texts
| English | Spanish |
|---|---|
| **TOUGH.** Rulebook p.27. The first time a model with this Keyword suffers an Out of Action result on the Injury Table, it is treated as a Down result instead. | **TOUGH.** Rulebook p.27. La primera vez que un modelo con este Keyword sufre un resultado de Out of Action en la Injury Table, se trata como un resultado de Down en su lugar. |
| **Beacon of Corruption.** The Praetor gains 1 SIN MARKER every time it Activates. | **Beacon of Corruption.** El Praetor gana 1 SIN MARKER cada vez que se activa. |
| **Black Heart.** Goetic Spell, Cost 1 SIN MARKER, 5 ducats. ELITE only, up to 2 per warband. Any Court warband can take it. Cast it before a Success Roll or Risky Success Roll for the caster: add +1 DICE to the roll. | **Black Heart.** Goetic Spell, coste 1 SIN MARKER, 5 ducats. Solo ELITE, hasta 2 por Warband. Cualquier Warband de la Court puede tenerlo. Lánzalo antes de una Success Roll o Risky Success Roll del lanzador: suma +1 DICE a la tirada. |
| **Shadow-walker.** Spell, Cost 2 SIN MARKERS. Hunter of the Left-Hand Path only. Cast it before the Hunter takes a Retreat ACTION: enemy models cannot make free strikes against it. | **Shadow-walker.** Spell, coste 2 SIN MARKERS. Solo Hunter of the Left-Hand Path. Lánzalo antes de que el Hunter haga una Retreat ACTION: los modelos enemigos no pueden hacer Free Strikes contra él. |
| **Too Proud to Fall.** Goetic Spell, Cost 2 SIN MARKERS, 10 ducats. Praetors and Sorcerers only (Pride). Cast it right after the caster is taken Down: it ignores the Down result and stays standing, but still suffers the other effects of the roll (BLOOD MARKERS are placed, a used TOUGH stays used). | **Too Proud to Fall.** Goetic Spell, coste 2 SIN MARKERS, 10 ducats. Solo Praetors y Sorcerers (Pride). Lánzalo justo después de que el lanzador quede Down: ignora el resultado de Down y sigue en pie, pero sufre los demás efectos de la tirada (se colocan los BLOOD MARKERS y un TOUGH gastado sigue gastado). |

## 7. Questions for Christian
The draft above follows the first option of each.

1. **Turn:** stays "Turn" (as the plan says), or "turno"? It is the most frequent ordinary-looking word kept in English.
2. **Warband:** stays "la Warband", or "la banda"?
3. **ACTION buttons** (Move, Dash, Shoot, Fight, Charge, Retreat, Aim): stay in English, matching the books, with the sentences using Spanish verbs ("carga contra"); or Spanish buttons too (Mover, Disparar…)?
4. **Hit and miss on the dice results:** HIT → IMPACTO and MISS → FALLO, while the book's results (Success, Minor Hit, Down, Out of Action, No Effect) stay in English; or HIT and MISS in English too?
5. **Spanish:** neutral Latin American with `tú`, and "coste" (or "costo")?
6. **Articles for English words** (table 2b): "la Activation", "la Charge", "la Success Roll", "el Blood Marker". Does any sound wrong to you?
