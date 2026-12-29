# APP-55: Library, the game's PDFs as a gallery to read or download (plan)

Written against commit 4c0ce41 (2026-12-13, Team account). No code changed. Lane: UI (`app/` only, no engine change). Runs on the personal account: `[CODE]`, Claude Code on the PC, about 1 day across phases 1 to 3. The phone check is APP-56 (reserved for 07).

## Goal
A **Library** button on the main menu opens a gallery of the game's PDFs: Rulebook V1.1, Quickstart rules, the 10 faction and Mercenaries compendiums, and later FAQs or campaign books. Each book shows as a cover card. The player can read it in the app, save a copy to the phone, or share it.

## What the code has today (at 4c0ce41)
- Navigation is a string `screen` in `MainActivity.onCreate` (`"menu"`, `"guide"`, `"options"`, `"calc"` ...), with a `BackHandler` that returns to `"menu"`. `MenuScreen` holds the Play and Simulators groups, then full-width "Quickstart rules" (`GuideScreen`, `Guide.kt`) and "Options" buttons.
- `minSdk 26`, `compileSdk`/`targetSdk 36`, Compose BOM 2024.12.01, material3. The app has **no `INTERNET` permission** and no `FileProvider`. The calculator is a local asset in a `WebView`.
- Storage pattern: `RosterStore`/`Settings` use private `SharedPreferences`.
- **The PDFs are not in the repo.** `rules/` (gitignored, on the PC only) holds just the Markdown text of the 14 books (Rulebook, Quickstart, Prussia, New Antioch, Sultanate, Court, Heretic Legions, Naval Raiders, Procession, Black Grail, Trench Pilgrims, Mercenaries). CLAUDE.md says never to commit the PDFs.
- `rule-info.json` already cites pages inline as text ("p.11"). There is no structured page field.

## Decision for Christian first: where the PDFs come from
| Option | How | For | Against |
|---|---|---|---|
| A. Bundled | PDFs in `app/src/main/assets/library/` | Offline from install | The APK grows by every PDF, and it also goes to Google Drive (BUILD-9). It means committing the PDFs, which CLAUDE.md forbids, and redistributing the publisher's files. |
| B. Import | Player picks the PDFs on the phone (`ACTION_OPEN_DOCUMENT`). The app copies them to `filesDir/library/`. | No new permission, nothing committed, no licence question | Player must have the PDFs on the phone first |
| C. Download | Catalog holds each book's official download link. The app fetches it on the first open. | Small APK, one tap | Adds `INTERNET` permission. Breaks if the links move. Downloads must be checked against the publisher's terms. |

**Recommendation: B first (phases 1 to 3), then C as phase 4 if Christian approves it and the official links are stable.** A is ruled out by the repo rule unless Christian changes it.

## Design

### Catalog (`app/src/main/assets/library/catalog.json`, committed, no PDFs)
One entry per book: `id`, `title`, `group` (Core | Faction | Mercenaries | Extra), `version` ("1.1"), `faction` (engine faction id, for the Theme colour), `fileHints` (lowercase name fragments for matching an imported file, e.g. `["court", "seven-headed"]`), and optionally `url` (phase 4) and `sha256` (to flag a different printing).
The 14 books match the `rules/*.md` set, so the catalog can be generated once from `rules/INDEX.md` names.

### `LibraryStore.kt` (new, same style as `RosterStore`)
- `books(ctx)`: the catalog merged with the files in `filesDir/library/`. State per book: Missing, Present, or Unknown version (sha differs).
- `import(ctx, uris)`: copies each picked file and matches it to a book by `fileHints`. A file that matches no book still appears as an "Extra" card using its own file name, so house rules and FAQs work too.
- `delete`, `lastPage`/`setLastPage` (private prefs `library`).
- Copies run on `Dispatchers.IO`. A PDF that `PdfRenderer` cannot open (encrypted or damaged) is refused with a message.

### Gallery (`Library.kt`: `LibraryScreen`)
- Top bar: "< Menu", title, and an **Import PDFs** button (multi-select `OpenMultipleDocuments("application/pdf")`).
- Group chips (All / Core / Factions / Mercenaries / Extra) and a title search field.
- `LazyVerticalGrid(GridCells.Adaptive(150.dp))` of cards in the app's `panel()` style: cover, title, version badge. Present books show their cover and open on tap. Missing books show a placeholder in the faction colour, labelled "Not on this phone: Import", and tapping one opens the picker.
- Covers come from `PdfRenderer` page 1, rendered once to `cacheDir/library-covers/<id>.png` off the main thread.
- A long press opens a menu: Save a copy…, Share, Open in another app, Remove from library.

### Reader (`PdfReader.kt`: `PdfReaderScreen`)
- `PdfRenderer` over a `ParcelFileDescriptor` (available on all supported API levels). Pages go in a `LazyColumn`, rendered at screen width on IO, with an LRU bitmap cache of about 6 pages so the 400-page Rulebook stays within memory.
- Pinch-zoom and pan (`transformable`), a "page n / N" indicator, jump-to-page, and reopening at the last page read.
- `PdfRenderer` has no text search, so the top bar has **Open in…**, which hands the file to the phone's PDF app.
- Later, optionally: the Jetpack `androidx.pdf` viewer adds search and text selection. Check its stability and minSdk at build time, and do not adopt it while it is alpha.

### Save, share, open elsewhere
- **Save a copy…**: `CreateDocument("application/pdf")` with the book's file name, then copy the bytes. No storage permission is needed.
- **Share / Open in…**: `ACTION_SEND` / `ACTION_VIEW` with a `FileProvider` URI and `FLAG_GRANT_READ_URI_PERMISSION`. This needs a new `<provider>` in `AndroidManifest.xml` and `res/xml/file_paths.xml` exposing `files/library/` only.

### Navigation
- `MenuScreen`: a "Library" button under "Quickstart rules", in the same style (`TacticalButton`, `P.gold`, not filled).
- `MainActivity`: `screen == "library" -> LibraryScreen(onBack = { screen = "menu" }, onOpen = { readerBook = it; screen = "reader" })` and `screen == "reader" -> PdfReaderScreen(readerBook) { screen = "library" }`. The `BackHandler` sends `"reader"` back to `"library"`, not to the menu.

## Phases
1. **Catalog, store, gallery, import.** Commit, then the PC app compile.
2. **Reader.** Zoom, page indicator, resume, Open in…. Compile.
3. **Save a copy, Share, Remove.** FileProvider. Compile, then the phone check APP-56.
4. **(Only if approved) Download.** `INTERNET` permission, a URL per catalog entry, progress on the card, and a sha check that flags a new printing.
5. **(Later) "View in book".** Rule and item info (`InfoUi.kt`) opens the book at the page. This needs a structured `book`+`page` field in `rule-info.json`/`item-info.json` (today the page is inline text "p.11"), and `ModelProfileTest`-style coverage. It is an engine data change, so plan it separately.

## Tests and checks
- Robolectric or JVM tests for `LibraryStore`: catalog parse, file-to-book matching from `fileHints`, unknown file becomes Extra, delete.
- PC app compile after each phase. No engine test changes.
- Phone check APP-56 (for 07): import the 14 PDFs, check covers and groups, scroll through the Rulebook for memory and speed, zoom, resume at the last page, Save a copy to Downloads, Share to Drive or Gmail, Open in another app, Remove, and back navigation (reader → library → menu).

## Open questions for Christian
1. Source: B only, or B + C (download)? If C, which links count as official?
2. Should FAQs, errata and campaign PDFs get catalog entries now, or arrive as "Extra" through import?
3. Phase 5 (rule → book page): wanted? It needs a data change across `rule-info.json`/`item-info.json`.

## Proposed backlog items (for the personal account to move into 03)
- **APP-55** [CODE]: Library, phases 1 to 3 (catalog + gallery + import, reader, save/share). This plan.
- **APP-55b** [CODE]: Library phase 4, download on demand (only if approved).
- **APP-56** [PHONE]: Library phone check (for 07, list above).
- Follow-up for later: structured book/page refs in the info JSON, so rules link into the Library (phase 5).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). For APP-55b (phase 4): the app already has the `INTERNET` permission (BUILD-3c's update check), so phase 4 adds the URL per catalog entry, the progress and the sha check only. The gate (Christian approves downloading) stays.

## Execution log (APP-55)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:55:28-05:00 | 2026-12-15T05:21:50-05:00 | 26m | d366ece | done (Opus, tagged Sonnet) |

Started 2026-12-15T04:55:28-05:00 · Resolved 2026-12-15T05:21:50-05:00 · Elapsed 26m · Active 26m

## Outcome (2026-12-15): APP-55
- **Intent:** read the game's books inside the app.
- **Applied solution (d366ece):** Main menu > Library shows the books as covers. Import PDFs copies the player's own files in and matches each to its book by file name; anything else appears under Extra. The reader scrolls, zooms with a pinch, jumps to a page and opens where it was left. A long press offers Save a copy, Share, Open in another app and Remove.
- **Choices made while Christian was away:** import only, no download and no internet permission (download is APP-55b, backlog). The catalog has 12 books, not 14: `rules/` holds 12 plus an index and a readme. FAQs and errata arrive as Extra. No check for a different printing, because the official files' checksums are not known here.
- **Not checked here:** no PDF could be opened on the PC tests, so reading, zoom and speed rest on the phone check.
- **Tests:** `LibraryStoreTest` (names, import, damaged file, copy, remove, gallery opens). **Phone test:** APP-56 in 07.

## Execution log (APP-55b)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28 | 2026-12-28T22:57:22-05:00 | - | - | stopped at the source question (Sonnet); no code |

What was found (2026-12-28):
- The publisher's site, trenchcrusade.com, answered 403 to an automated fetch of its game, news and community licence pages; its terms were therefore not read. Its robots.txt answered. It was not tried another way.
- A web search (not opened) showed direct PDFs for the Rulebook and Quickstart under `trenchcrusade.com/app/uploads/<year>/<month>/`, so the links are likely to change with each printing. No compendium links were established.

Left to do: Christian picks the source. (a) Recommended: no in-app download; a button on the Library opens the official page (`https://www.trenchcrusade.com/the-game/`) in the phone's browser and the player imports the files as now. (b) In-app download, only with the publisher's permission or terms Christian has read that allow it, and the links copied by Christian from that page.

Session 2 (2026-12-28): Christian chose (b), download inside the app; they check the terms and give the links. The download is built (70b2d2cd): `LibraryDownload.kt`, optional `url` and `sha256` per entry of `catalog.json`, a progress bar on the card, "Other printing" when the checksum differs. App tests and the text tests pass; not tried on a phone.

Left to do: Christian's links (https, direct PDF) into `catalog.json`, with each file's `sha256` when the files are at hand; then try one download on a phone (the site refused this thread's automated reads, so it may refuse the app's too) and add the download steps to APP-56 (07).

Session 3 (2026-12-28): Christian asked for builds that ship with the PDFs and said the publisher has given permission. A PC build packs them when `local.properties` has `tc.booksDir=<folder>` (`androidApp/build.gradle.kts`); the Library takes them in once. CI builds and releases carry none: the repo is public and no PDF is committed. Never attach a PC build with books to a release.

Session 4 (2026-12-29): Christian asked that GitHub releases include the PDFs, knowing the download is public (this replaces session 3's "releases carry none"). `release.yml` packs them from the private repo `CMejia93/trench-crusade-books` once the `BOOKS_TOKEN` secret exists; Christian creates both with `tools/setup-release-books.ps1`. No PDF is in this repo.

Session 5 (2026-12-29): no git repo may hold the PDFs, so the private repo of session 4 is dropped (nothing was uploaded). `tools/release-with-books.ps1` makes the first release with books from the PC; `release.yml` then takes them from the newest release whose notes start "Books included."

Session 6 (2026-12-29): the signing password is not at hand, so the PC signs nothing: `tools/release-with-books.ps1` leaves the build in a draft release `books-seed` and `release.yml` signs and publishes.
