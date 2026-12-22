# Book text audit: the `rules/` Markdown copies against the V1.1 PDFs (2026-12-19)

Written against ebe176b (main, 2026-12-19; the Team planning project, secondary planner). No code changed. For this task only, Christian allowed reading the PDFs in `TrenchCrusade_Documentos\V1.1` as text (pdftotext, PyMuPDF) and rendering pages; nothing from the PDFs or the `rules/` files is copied here, only page numbers, item and rule names, and prices. The `rules/` files checked are the PC copies dated 2026-12-10 (12 books, `INDEX.md`, `README.md`). **Update, same day:** Christian approved rebuilding the files in this conversation; they were rebuilt and re-checked (see "Rebuild" at the end). The faults below describe the 2026-12-10 files, kept in `rules/backup-2026-12-10/`. Doc corrections: DOCS-12 (finding).

## Verdict
- **Nothing is missing at page level.** All 12 books have every `=== PDF page N ===` marker, in order, with no gaps, extras or duplicates, and each count matches its PDF (Rulebook 98, Quickstart 4, Prussia 75, Heretic Legions 16, Naval Raiders 79, Mercenaries 14, Procession 89, Court 42, Black Grail 18, New Antioch 18, Sultanate 26, Trench Pilgrims 17). No rules page is much shorter than its PDF page. The only short pages are the miniatures assembly guides (part-number labels), the Rulebook's side menus and running headers (removed on purpose), and the scenario map labels.
- **Prices and profiles are right where they are printed.** All 787 priced table rows (the Rulebook's contents page aside) and every model profile value match the PDF row. The exceptions: 15 of those rows are Glory prices whose ☼ the PDF draws as a picture, so the text shows a bare number; one price outside the tables is split in two (Court p.40); and some sample-list prices and subtotals are lost.
- **The real fault is order.** On 20 pages, a profile table or a rule sits under the wrong item heading or section heading. Two-column pages are read across both columns, so a column's tail lands under the next heading. Read naively, these pages give an item another item's profile or rule (worst: Court p.8, Heretic Legions p.16, New Antioch p.8 and p.15, Sultanate p.8 and p.18, Rulebook p.67 and p.79-80). The engine data and the item cards were checked for every case and are right: the audits read the PDF pages.
- **INDEX.md:** every heading it lists is on the page it names. It misses 47 battlekit, spell and ability entries, which the text sets as bold lines instead of headings, and some of its headings are garbled or are not headings at all.

## How it was checked
Scripts in the conversation's scratch folder, outside the repo, over pdftotext and PyMuPDF output:
1. Markers against the PDF page count.
2. Per page: word and 3-word-sequence coverage of the PDF text by the Markdown; numbers on the PDF page missing from the Markdown page.
3. Every Markdown table row with a price against the same row in the PDF, rebuilt from word positions; currency symbols counted per book; drawn icons found next to numbers.
4. Every model profile box (Movement to Base) in both directions, values and order.
5. Heading order against the PDF's column order, then the rule names under each heading against the PDF heading they sit under. A text-only check flagged rules naming another item of the page but not their own. Every hit was confirmed on the PDF (column order or a rendered page); false hits were dropped.
6. Every `INDEX.md` heading against its page in the Markdown and in the PDF, and PDF headings and item entries missing from the index.

## What the docs said, and what is true
| Where | Claim | Finding |
|---|---|---|
| 02 "Known gaps" (Saint Methodius p.17), `trench-pilgrims-audit-v1.1.md` "Book inconsistencies" | Holy Diesel Engine printed without its rule heading; Advanced Design printed after the Wrathful Cherub Face | **A conversion fault, not the book.** The PDF prints the Engine's profile and Advanced Design directly under its heading (left column); the Markdown moved them after the Wrathful Cherub Face (right column). The reading the audit took was right. |
| 02 (Heretic Legions), `heretic-legions-audit-v1.1.md` PDF checks | Knights of Avarice p.16 garbled; Gas Bombs keywords after IGNORE ELEVATED | **Garbled: confirmed, worse than noted.** Three items carry each other's rules (below). The Gas Bombs' printed Keywords are faithful (nothing after IGNORE ELEVATED), and Choking Gas, which the old text had put under another item, is their rule. |
| `heretic-legions-audit-v1.1.md` | Death Commando's Stealth Generator missing from the Markdown table | **Confirmed** (p.9): only in the page's plain-text fallback. |
| `heretic-legions-audit-v1.1.md` | Blasphemous Staff 2 ☼ (p.6 table) vs 2 👑 (p.7) | The book's own inconsistency; the text is faithful. |
| 02 (Naval Raiders p.25) | Leviathan Bell paragraph starts with the Abyssal Armour sentence | The book's own copy error; the text is faithful. |
| 02 (Black Grail p.8) | Grail Devotee "paid in 👑 instead of 👑" (symbol lost) | The PDF prints 👑 twice; the text is faithful. |
| `2026-12-19-plans-audit.md` (APP-146) | Two Brazen Bull phrases are not in the text | **Wrong:** both are in the text and the PDF, on Sultanate p.16 (the Brazen Bull's entry). |
| `2026-12-19-plans-audit.md` (APP-66), APP-158 (finding) | Court p.13 table garbled; Court p.9 has the Torture ACTION | Both confirmed: p.9 is fine; on p.13 the Bow of Lethe's Fell Arrows rule is cut across three table cells. |
| APP-155 Outcome, APP-158 | extraction faults in item cards | The cards checked here (24 items next to moved rules) carry the right rules. |
| `README.md` in `rules/`, `agent-reference.md` "Source of truth" | profile boxes "often garbled"; drop capitals lose their first letter | Profile values are all present and in order; 32 boxes pack several values into one cell with `<br>`. Lost first letters come mostly from the pdftotext fallback text, not the Markdown (3 rule names, below). Neither doc warns of moved rules, the real risk. |

The open plans that quote faulty pages (SIM-37 (backlog) and the done SCENARIOS-4 plan for Rulebook p.79-80) list the right Glorious Deeds; no plan in 03 was misled.

## Faulty pages per book
"Moved" means a profile table or rule sits under another heading than in the PDF. "Not a heading" means a bold line where the PDF has an item heading, so `INDEX.md` misses it. "Cells" means words or values cut across table cells; the content is there but needs care.

**Trench Crusade Digital Rulebook V1.1**
- p.4 (contents): headings and page numbers garbled (small caps split, numbers in table cells). Use `INDEX.md`.
- p.10 (and Quickstart p.3): the Injury Roll and Result modifier list sits under "MELEE ATTACK MODIFIERS"; its own heading is empty just above.
- p.15: the example Profile and Battlekit Profile (an annotated picture) is garbled, and its plain-text fallback runs words together. The rules on the page are fine.
- p.39 moved: the Blessed Icon's profile and Talisman rule sit after the Reinforced Armour.
- p.54 cells: Trauma table row 36 (Robbed).
- p.67 moved: the Altar of Torment's profile and its three rules (Pain Engine, Wrack with Pain, Submit) sit under the Armour of the Fly, below a false heading made from a table row.
- p.69 moved: the Cup of Filth's profile and Drink from the Cup sit after the Demonic Aura Grenade.
- p.73 moved: the Salvage Golem's profile and Helpful Servitor sit after The Mark of Cain; the Smokescreen's profile is a false heading.
- p.79 moved: four of Scenario I's six Glorious Deeds (Lord of War, Resist and Bite, Suicidal Bravery, Victory or Death) sit under Infiltrators, Game Length and Victory Conditions.
- p.80 moved: five of Scenario II's six Glorious Deeds (High Risk High Reward, Kill their Leaders, Linebreaker, Sharpshooter under Marks & Assets; Victory or Death under Game Length).
- p.87 cells: the Dragon's Battlekit line.
- p.79-98: the distances printed on the scenario maps (24", 6", 10" and the like) are not in the text; read them on the PDF map.
- `INDEX.md`: false headings made from table rows on p.10, p.67-73 and p.88; garbled small caps on p.2, 4, 6, 12, 24, 33 and others.

**Trench Crusade quickstart rules:** p.3 as Rulebook p.10. Otherwise fine.

**Free State of Prussia**
- p.14: Field Shrine (2) and Troop Flag (1) lost the drawn ☼: the prices read as bare numbers.
- p.12-14: names run together in the armoury tables (e.g. HeavyFlamethrower, FragGrenades, HolySmoke); a stray letter after Shotgun on p.12.
- p.15-17 not headings: Heavy Ballistic Shield, Machine Armour, Tank-Splitter Sword.
- p.39, p.41 (sample lists): one model subtotal missing on each (70, 95).
- `INDEX.md`: p.4, p.35 and p.75 headings garbled.

**Heretic Legions**
- p.9: the Death Commando's Stealth Generator ability missing from the profile table (only in the plain-text fallback); the Chorister's Unholy Hymns cut across cells and missing its first letter.
- p.11 cells: the Anointed Heavy Infantry's Battlekit line (no fallback).
- p.13: Loping Dash missing its first letter; the War Wolf's lines in cells (fallback present).
- p.14 moved: the five Trench Ghosts special rules (Enemies of All, Lost Souls, Slow and Creeping, Undead Horror, Semi-corporeal) sit after the Tank Palanquin, not under "Trench Ghosts Special Rules". Not headings: Sarcophagus Mine, Tank Palanquin.
- p.16 moved (all three items): the Coin Hammer carries the Gas Bombs' Choking Gas; the Standard of Mammon carries the Coin Hammer's profile and Rune of Mammon; the Gas Bombs carry the Standard's lore, profile and Kneel Before Me.

**Heretic Naval Raiders**
- p.12-15: the drawn ☼ lost on Anti-Materiel Rifle (3), Automatic Rifle (2), Blasphemous Staff (2, table and p.15 heading), Hellblade (1), Troop Flag (1); names run together.
- p.16, p.18 not headings: Hull Drill, Sacrificial Blade, Tartarus Claws, Wrecker's Torch.
- p.27 cells: the Heretic Raider Legionnaire's profile row.
- p.42, p.45 (sample lists): subtotals missing (72; 118 and 79).

**Mercenaries**
- p.11 cells: the Scripture Guardian's Slow ability (no fallback).
- p.13: Barbed Embrace missing its first letter (fallback present).

**Procession of the Sacred Affliction**
- p.12, p.14-15: the drawn ☼ lost on Sniper Rifle (2), Submachine Gun (2), Bells of Warding (2, table and p.15 heading), Field Shrine (2), Holy Relic (2), Troop Flag (1); a stray letter after Shotgun.
- p.16-17 not headings: Blessed Millstone, Great Flail/Scourge, Penitent's Phylactery.
- p.48-52 (sample lists): prices cut off from their items and model subtotals missing; on p.52 the first Leper-Pilgrim's three item prices are missing (p.51 has a fallback).

**The Court of the Seven-Headed Serpent**
- p.8 moved (five items): the Malebranche Sword carries the Fiendbound Gatling Gun's profile and Excruciate; the Iron Maiden Flail carries the Malebranche Sword's lore and profile; the Flail's own profile and Crushed Inside sit after the Ophidian Rifle; the end of Crushed Inside sits under the Gatling Gun.
- p.9 not headings: Black Heart, Raining Blood.
- p.11: the Sorcerer's profile packed into two cells; its "6 /Flying" lacks the inch mark in the PDF too.
- p.13 cells: the Bow of Lethe's Fell Arrows rule (no fallback).
- p.14-15 cells: the Pit Locust's and Yoke Fiend's profile and ability lines (fallback on p.14 only).
- p.17: the empty "Goetic Powers" heading sits before "Special Rules" (content in order).
- p.18, 22, 26, 30, 34, 37, 41: the armoury section headings inside the tables lost their first letter (Armour, Shields, Campaign Glory Item) and merged into the next item's cell; on p.18 the Cloak of the Morningstar row is broken.
- p.19 moved: the Laurels of the Supreme's All are Beneath Me sits after the Petals of Blood Roses. Not a heading: Lightbringer Rifle.
- p.40: Entropy's Arrow's price split into "1" and "5" (15 👑).
- Not headings, p.25-40: Exquisite Pain, Forbidden Pleasures, Lance of Asmoday, Coveted Position, What is Yours is Mine, Uncaring Gluttony, Jawed Bascinet, Ostentatious Ornamentation, Lanx Ciborum Exquisitorum, Blind Rage, Charge of Hatred, Undo Creation, Lesser Mark of Cain, Spear of Apollyon, Dispassionate Gaze, Daemonium Meridianum.

**The Cult of the Black Grail**
- p.18 moved: the Broken Crown's profile and Locus of Despair sit after the Urn of the Bitter Ashes. Not a heading: Urn of the Bitter Ashes.
- p.9 not a heading: Putrid Shotgun.
- p.6-7: headings out of the PDF's column order (Placing Infection Markers; Equipment); content checked as attached.

**The Principality of New Antioch**
- p.8 moved: the Machine Armour's profile and Bulky sit under the Heavy Ballistic Shield, whose own profile is merged into one row with Standfast. Neither item is a heading.
- p.13 cells: the Mechanized Heavy Infantry's Battlekit line (fallback present).
- p.15 moved: the Tabot carries the Shotel's profile and Bypass Shield; the Tabot's Virtuous Rewards sits after the Holy Water of Lalibela. Not a heading: Anfarro.
- p.16 moved: the special rules Lector and Specialist Force sit under "Armoury & Battlekit". Not a heading: Supreme Pontiff's Crucifix.
- p.18 moved: the special rule Dum-Dum Ammunition sits after the Lochaber Axe.

**The Sultanate of the Iron Wall**
- p.8 moved: the Assassin's Dagger's profile and Slashing Attack sit under the Alchemical Ammunition.
- p.9-10 not headings: Halberd-Gun, Takwin Anqā Bird.
- p.12-13 cells: the Jabirean Alchemist's and Sultanate Assassin's lines (fallback on p.12 only).
- p.18 moved: the Hashashin Leaf carries the Bow of Alamut's lore, profile and Temporal Slipstream. Not headings: Bow of Alamut, Golden Khanjar.
- p.20-21 not headings: Explosive Charges, Sultanate Grand Cannon.
- p.26 moved: the Elixir of Al-Khidr's Fountain of Life sits after the Fire Shield. Not headings: Elixir of Al-Khidr, Fire Shield.

**Trench Pilgrims**
- p.14 moved: the Cavalcade's special rules Favour of the Lord, Heaven Awaits and Only the Righteous sit after the Sacrificial Lamb. Not headings: Hyssop Weave, Sacrificial Lamb.
- p.17 moved: the Holy Diesel Engine's profile and Advanced Design sit after the Wrathful Cherub Face.

**All compendia:** 32 model profile boxes pack two to four values into one cell; the values and their order are right.

## Rebuild (2026-12-19, Christian approved it in this conversation)
DOCS-11, raised by this audit, was done the same day and never went to 03. All 12 books, `INDEX.md` and `README.md` in `rules/` on the PC were rebuilt from the PDF text; nothing was committed (`rules/` is git-ignored). The old files are in `rules/backup-2026-12-10/`. The converter (`convert_book.py`) and the index builder (`make_index.py`) are in `rules/_build/` (outside git) for the next PDF version; `rules/README.md` describes the format.

**Method:** PyMuPDF text, OCR off. Each page is cut into zones: full-width bands, then the left column, then the right column, and a column split is used only where both sides hold real text. Running headers, page numbers, side menus and navigation bars are dropped. Headings come from font size and bold lines; bold item lines `Name | cost | …` become `#####` headings, and their wrapped second lines are joined. Profile boxes are written as five-column tables. Weapon and armoury tables come from PyMuPDF's table finder, which is rejected where it garbles (repeated or split cells), and any line a table lost is written after it. Drawn Glory suns become ☼, footnote marks become `<sup>`, and drop capitals are put back on their words.

**Checks on the new files** (same scripts as above; old → new):
| Check | 2026-12-10 files | Rebuilt files |
|---|---|---|
| Page markers against PDF page counts | all 12 right | all 12 right |
| Rules or profiles under another item's heading (compendia) | 20 pages | 0 |
| Scenario I and II Glorious Deeds outside their heading | 9 deeds | 0 |
| Glory prices without ☼ | 15 | 0 |
| Split prices (Court p.40) | 1 | 0 |
| Numbers on a PDF page missing from its text, outside menus and the p.15 illustration | sample-list prices and subtotals, map labels, assembly-guide labels | 0 |
| Pages needing the plain-text fallback | 22 | 0 |
| Profile boxes with values packed into one cell | 33 | 0 (86 boxes, all values right) |
| Bulleted rule names missing their first letter | 3 | 0 (401 checked) |
| Item entries missing from `INDEX.md` | 47 | 0 (163 entries) |
| Words cut across table cells | 22 | 1 |
| Priced table rows matching the PDF row | 787 of 787 | 681 of 681 (sample lists are now text lines, all prices present) |

**Left:**
- Court p.18: the Cloak of the Morningstar's wrapped second line ("Morningstar … only, Limit: 1") shares a table row with the Reinforced Armour. Both prices are right.
- Some wrapped names in armoury tables stay split by `<br>` (e.g. Incendiary Ammunition).
- The Rulebook p.15 example illustration has no callout labels.
- The Bow of Lethe (Court p.13) and some other boxes on shaded panels are text lines, not tables.
- Headings set in small caps are written in capitals.

## Next
- **DOCS-12 (finding):** correct the doc claims in the table above (02, the Trench Pilgrims and Heretic Legions audit docs, the plans audit) and `agent-reference.md` "Source of truth", which still describes the 2026-12-10 files. Do it once Christian asks for those files to be edited.
- The faults listed under "Faulty pages per book" are gone from `rules/`. Anything quoted from the old files on those pages (audit docs, item cards) was already checked against the PDF (data and cards are right).
