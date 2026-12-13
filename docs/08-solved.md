# Solved log: finished plan items

**What goes here.** One entry for every backlog item whose plan is fully implemented. When the last phase of an item in `03-backlog.md` is done, the thread that finished it closes it out in three steps, in the same end-of-task doc write:
1. **Update the plan.** Add a section `## Outcome (YYYY-MM-DD)` at the end of the plan in `docs/plans/` (repo), committed with the last code commit or in the docs-only commit: **Intent** (what the plan set out to do and why, in the user's terms), **Applied solution** (what was built and where, the commits and the tests, and where it differs from the plan and why), **Left out** (anything dropped or deferred, with its 06 finding ID), **Phone test** (its 07 ID, if any). The rest of the plan stays as written.
2. **Remove the item from 03.**
3. **Add an entry here**, newest first, in the format below.

An item done only in part stays in 03 with "Done: ... Left: ..." on its line; it comes here only when nothing in its plan is left. If a plan covers several items, each gets its own entry and the plan gets one Outcome section naming them all. Bug fixes done outside a plan still go to `docs/fixed-bugs.md` only.

**Format.** `- **ID** [TAG] (done YYYY-MM-DD; commits): intent in one sentence. Applied: the solution in one or two sentences. Plan: docs/plans/<file> (Outcome). Phone test: ID or none.`

## Solved

- **SIM-8** [THREAD] (done 2026-12-13; SIM-8 commit): the AI places Infiltrators where they threaten the enemy and stay safe, and a human Defenders warband gets Rapid Redeployment. Applied: a threat-versus-safety cell score in `Deployment.aiInfiltrate`; a Rapid Redeployment card that reopens the Deploy screen. Plan: docs/plans/2026-12-13-sim-8-special-deployment.md (Outcome). Phone test: SIM-8.
