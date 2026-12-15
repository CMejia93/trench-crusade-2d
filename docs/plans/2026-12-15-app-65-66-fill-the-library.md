# APP-65 / APP-66: fill the Library with the V1.1 books (plan)

Written against commit 7a9067b (2026-12-15, Team account). No code changed. Asked by Christian: "use the PDFs in `C:\Users\Crist\OneDrive\Documentos\TrenchCrusade_Documentos\V1.1` to fill the app library".

| Item | Lane | Model | Size | What |
|---|---|---|---|---|
| Step 0 | Christian, phone | none | 5 min | Import the 12 PDFs with the Library that shipped in APP-55. No code. |
| APP-65 | [CODE] | [Sonnet] | 40-60 min (APP-55, a bigger UI item, took 26 min active) | Import a whole folder at once, skip unchanged re-imports, and an adb push script for test phones. |
| APP-66 | [THREAD] | [Opus] | 4-6 h over 3 phases | "View in book": every rule, item and model info card gets a book + page link that opens the Library reader at that page. |

## What is there today (7a9067b)
- APP-55 is done (d366ece): Main menu > Library, `Library.kt`, `LibraryStore.kt`, `PdfReader.kt`, `assets/library/catalog.json` (12 books). Import is `OpenMultipleDocuments`; each file is copied to `filesDir/library/<book id>.pdf` and matched by `fileHints` (longest hint in the normalised name wins). No internet permission. APP-55b (download) stays gated as before.
- **The folder's 12 PDFs already match the catalog exactly.** Checked by running `LibraryStore.match`'s logic on the names: Free-State-of-Prussia → prussia, Heretic-Legions → heretic-legions, Heretic-Naval-Raiders → naval-raiders, Mercenaries → mercenaries, Procession-of-the-Sacred-Affliction → sacred-affliction, The-Court-of-the-Seven-Headed-Serpent → court, The-Cult-of-the-Black-Grail → black-grail, The-Principality-of-New-Antioch → new-antioch, The-Sultanate-of-the-Iron-Wall → sultanate, Trench-Crusade-Digital-Rulebook_V1.1 → rulebook, Trench-Crusade-quickstart-rules → quickstart, Trench-Pilgrims → trench-pilgrims. None falls into Extra.
- The folder also has `text/` (the Markdown made on 2026-12-10, `=== PDF page N ===` markers = PDF page numbers). Those files hold the books' text: never in the repo, never in the APK.
- Total PDF size is about 245 MB (Rulebook 16 MB; the largest compendium, Sultanate, 29 MB). Page counts from the text files: Rulebook 98, Quickstart 4, Prussia 75, Heretic Legions 16, Naval Raiders 79, Mercenaries 14, Procession 89, Court 42, Black Grail 18, New Antioch 18, Sultanate 26, Trench Pilgrims 17. (07's APP-56 step 3 says "jump to 200": the Rulebook has 98 pages, so APP-65 changes it to 50.)
- Info cards: `ItemInfoDialog` in `InfoUi.kt` (called from `Builder.kt:202` and `Sidebar.kt:1098`) shows `ItemInfo.rows(...)`. Page citations exist only inline in the text ("Court p.11", "(p.19)"): about 260 hits in `rule-info.json`, 196 in `item-info.json`, 174 in `model-info.json`, some without a book name. There is no structured field.

## Why not bundle the PDFs in the APK
Considered and rejected again: about 245 MB more per APK, every build copied to Google Drive (BUILD-9), and the publisher's files would be redistributed. A Gradle step that copies them from a local folder at build time would avoid committing them, but not the size or the redistribution. Import stays the way in, and APP-55b stays the gated download option.

## Step 0 (Christian, now, no code)
1. On the phone, open the OneDrive app, go to Documentos > TrenchCrusade_Documentos > V1.1, and mark the 12 PDFs "Available offline" (or Save to Downloads). Skip the `text` folder.
2. In the app: Main menu > Library > Import PDFs, pick all 12 (from OneDrive or Downloads). Expect 12 covers, nothing under Extra.
3. This is step 1 of phone check APP-56: carry on with its steps 2 to 4 and report the result, because APP-66 waits for it.

## APP-65 [CODE] [Sonnet]: import a folder, skip duplicates, push script
F1. **Import a folder.** In `Library.kt`, next to "Import PDFs", add "Import folder" (`ActivityResultContracts.OpenDocumentTree()`). `LibraryStore.importTree(ctx, treeUri)` lists the folder's direct children with `DocumentsContract.buildChildDocumentsUriUsingTree`, keeps those whose MIME type is `application/pdf` or whose name ends `.pdf` (case-insensitive), does not walk sub-folders (so `text/` is ignored), and passes them to the existing `import`. No persistable permission is kept.
F2. **Re-import of the same file.** In `add`, if `<id>.pdf` exists and has the same byte length and the same SHA-256 as the incoming copy, drop the copy and keep the last page read and the cover. Today a re-import always resets the page.
F3. **Result message.** After any import, one snackbar: "12 books, 0 extra, 0 unreadable" style, with the unreadable names listed as before.
F4. **Test phones (adb).** `tools/push_library.py --dir <folder> [--serial S]`: runs `adb push` of each `*.pdf` in the folder (not sub-folders) to `/sdcard/Android/data/<applicationId>/files/library-inbox/`. On opening the Library, `LibraryStore.drainInbox(ctx)` (IO thread) runs each inbox file through `add` and deletes it. `getExternalFilesDir` needs no permission. The script never copies into the repo and prints which books it pushed. Read the applicationId from `app/build.gradle.kts`; do not hard-code it twice.
F5. Fix 07's APP-56 step 3 ("jump to 200" → "jump to 50") and add "Import folder" to its step 1.

Tests: extend `LibraryStoreTest`: the 12 real file names map to the 12 ids (the list above as a fixture, names only), an identical re-import keeps `page:<id>`, a changed file resets it, `drainInbox` imports and empties the folder, non-PDF names in a tree are skipped. Then the PC app compile. No engine change.

## APP-66 [THREAD] [Opus]: "View in book" (APP-55 phase 5)
🔒 waits for phone check APP-56 (the reader must be confirmed on the phone before it is used as a link target).

**Data (V1).** Add an optional `"src": {"book": "<catalog id>", "page": <PDF page>}` to entries in `rule-info.json`, `item-info.json` and `model-info.json`, written by script with the round-trip format (`indent=1`, `ensure_ascii=False`, trailing newline). Page = PDF page (what `PdfRenderer` and the text files count), not the printed folio. Only the page number goes in the repo, never book text.
- `tools/book_refs.py --text <dir of the .md files>` (the folder stays outside the repo; pass it as an argument). For each entry: pick the book (the faction of the model or item from `tools/data.py` tags; core rules → rulebook; an inline "Court p.11" wins), then search that book's `INDEX.md` headings and then page text for the entry's name. Writes the certain ones (one heading match, or an inline citation that agrees with the search) and prints the rest as a review list.
- The thread resolves the review list by reading only those pages (`tools/book.py --dir`, or the text files), and checks a sample of 20 against the PDFs, as the text README asks.
- Where an inline "p.N" and `src.page` disagree, treat it as a finding: one of them is wrong. Fix it if the PDF settles it.

**Tests (V2).** `BookRefTest` in `:engine`: every `src.book` is one of the 12 catalog ids (a constant list in the test, kept in step with `catalog.json` by a second check in `LibraryStoreTest`); `1 <= page <= ` that book's page count (the table above); every entry that is an `ABILITY`, `POWER`, `SPELL`, weapon, armour, equipment or model has a `src`, except those in an explicit allow-list with a reason (for example, made-up helper entries). Cite the books in the test as the project requires.

**App (V3).**
- `ItemInfo.rows` gains a "Source" row ("Court p.11"); `ItemInfoDialog` shows it as a button.
- Tap: if the book is in the Library, open the reader at that page in a full-screen `Dialog` on top of the current screen, so a game or a roster in progress is not left (the reader is not a `screen` switch here). `PdfReaderScreen` gets `startPage: Int? = null`; when given, it overrides the last page read and does not save it.
- If the book is missing: "Not in your Library: Import" opens the Library's import, then returns.
- Phone check APP-67 (for 07): open info for 3 items from 3 factions in the Builder and 2 in a game; each opens on the right page; back returns to the card with the game unchanged.

**Open questions for Christian** (answer before V1, or the thread uses the defaults):
1. Coverage: every entry (default), or only abilities and weapons first?
2. Should the "Source" row also appear on the model sheet (APP-53) and the roll explanations? Default: info cards only; the rest as a follow-up finding.

## Order and why
1. Step 0 now: it fills the Library today and runs phone check APP-56 at the same time.
2. APP-65 next: small, makes refilling (new phone, reinstall, a new book version) one tap, and the adb push makes test phones quick.
3. APP-66 after APP-56 passes: the real payoff of a full Library, but it is a long data job that reads the books, so Opus.

## Execution log (APP-65)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-66)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
