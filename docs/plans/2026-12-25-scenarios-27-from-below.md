# SCENARIOS-27: VIII From Below (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. Numbers and readings: the SCENARIOS-22 plan.

**Lane, model, size:** [THREAD] [Opus]. 1.5-2.5 h active, one sitting.
**Order:** ⛓ waits for SCENARIOS-24 part 1 (the halved Force) and SCENARIOS-25 part 2 (carried markers).
**Collisions checked (75af02ec):** SCENARIOS-20/21: a 40" table with three pits. Otherwise none.

## Steps
1. Both sides halve their ducats or their models (p.91): `ForcePick` for each side.
2. Ichor Pit piece: 4" across, DIFFICULT TERRAIN, nothing else within 1" of it (validator check), not removable. Six samples in each.
3. Volatile Reaction, while the pit has samples: 1 BLOOD MARKER after each ACTION taken in contact with it; an Injury Roll for a model that ends its Activation in contact or is forced into it.
4. Tasks, none with a roll (p.91): Take Sample (one from a pit, or any number lying loose in contact), Trade Samples (with a friend in contact), Steal Samples (from a Down enemy in contact), Secure Samples (in contact with the table's outer edge in either zone; on a square table the book's "longest edge" is read as that one). A model taken Out drops its samples where it was. Carrying samples does not limit other ACTIONS, unlike a crate.
5. At the end 1 VP for each sample secured. Deeds: For Science, Ichor Frenzy, Sadistic Wretch, Splash Back, Vial Thief.
6. AI goals: a pit with samples when healthy enough for the markers; home with two or more, or when hurt; a Down carrier to rob. It weighs a second Take against the BLOOD MARKER.
7. App: the pit and its count, a count on the carrier, the four buttons; both languages.

## Tests
`FromBelowTest`, one test for each rule with its page; slow whole-game classes. App compile, `:app:testAndroidHostTest`, `:engine:compileKotlinWasmJs`. `PROTOCOL` up by one.
Smoke line (07, replacing one if A is full): take samples from a pit, hand some over, steal from a Down enemy, secure them.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
