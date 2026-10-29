# RESEARCH PLAN

Status: **proposal only.** No literature review has been done, no experiments have been run, and no results exist. Nothing here is a novelty claim.

## Research problem

Travel preparation involves many interdependent tasks (visas, bookings, vaccinations, payments, documents) with deadlines and a limited budget. Travellers often discover too late that one overdue or blocked item makes the trip infeasible. Simple checklists and completion percentages do not show *which* unfinished items actually threaten departure, nor what can still be done about it.

## Proposed direction: Dependency-Aware Trip Readiness and Recovery (DTRR)

DTRR is a *proposed* approach to be investigated, comprising:

1. **Transparent readiness calculation** — a readiness measure whose derivation the user can inspect (not a black-box score).
2. **Dependency-aware blocker detection** — using the task dependency graph, deadlines and lead times to identify tasks that are critical to departure and currently at risk or blocked.
3. **Feasible recovery recommendations** — candidate actions (reschedule, substitute, expedite, drop an optional item, reallocate budget) filtered by deterministic feasibility checks against dates and budget.

All calculations are deterministic and reproducible. AI, if used, may help draft or explain suggestions but never decides readiness or feasibility (see `CLAUDE.md`).

## Tentative research question

*Does a dependency-aware, transparent readiness and recovery method identify departure-critical blockers earlier or more accurately than checklist-completion and deadline-only baselines, and do its recovery suggestions prove feasible?*

(Draft wording; to be refined after the literature review.)

## Related-work investigation (to do)

Review before any novelty claim. Candidate areas:

- Project scheduling: critical path method, PERT, resource-constrained project scheduling, schedule-risk analysis.
- Task dependency modelling and constraint satisfaction / replanning.
- Personal task management, habit/commitment and accountability research (e.g. implementation intentions, commitment devices).
- Travel planning and itinerary recommendation systems; trip-planning assistants.
- Readiness/risk scoring in other domains (project health, deployment readiness).
- LLM-based planning assistants and their reliability limits; retrieval-augmented generation for advisory content.
- Comparable products: travel planners and checklist/task apps (to be surveyed by feature comparison).

Method: structured search of ACM DL, IEEE Xplore, Scopus/Google Scholar with documented queries and inclusion criteria; record findings in a comparison table. **Output: a documented gap analysis. If prior work already covers DTRR's contributions, the research claim must be narrowed or reframed.**

## Baseline comparison

Candidate baselines (to be finalised):

- **B1:** checklist completion percentage.
- **B2:** deadline-only risk (days to deadline, ignoring dependencies).
- **B3:** critical-path-style analysis without budget/recovery reasoning.
- **B4 (optional):** an LLM-only advisor, if appropriate and ethically/practically feasible.

## Evaluation approach (tentative)

Data: no real user data exists. Options to decide: synthetic trip scenarios with known ground-truth blockers; scripted scenarios reviewed by domain-aware participants; a small user study (requires ethics/approval from the institution — to confirm). Synthetic results must be labelled as synthetic and not presented as real-world evidence.

Candidate metrics:

- Blocker detection precision/recall against scenario ground truth.
- Lead time: how early a blocker is flagged relative to the point of infeasibility.
- Recovery feasibility rate: share of recommendations that pass independent feasibility verification.
- Readiness-score validity: correlation with ground-truth feasibility of departing on time.
- Explainability/usability: user-rated clarity and trust (if a user study is run).
- Computation time and scale on larger task graphs.

## Limitations (anticipated)

- Quality depends on users entering accurate tasks, lead times and dependencies.
- Task lead times and recovery options are estimates; real-world processes (e.g. visa processing) are uncertain.
- Synthetic evaluation may not reflect real behaviour; a small user study limits generalisability.
- Scope limited to deterministic modelling; AI components are advisory and evaluated separately, if at all.
- Novelty is unestablished until the literature review is complete.

## Milestones

1. Literature and comparable-system review; gap analysis.
2. Formalise readiness, blocker and recovery definitions.
3. Implement deterministic engine with tests.
4. Build scenario set and baselines.
5. Run evaluation; report results honestly, including negative findings.
