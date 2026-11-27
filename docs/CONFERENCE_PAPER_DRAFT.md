# Dependency-Aware Trip Readiness and Recovery (DTRR): A Deterministic-AI Hybrid Architecture for Travel Preparation Accountability

**Status: technical draft, not submitted, not peer reviewed.** No literature review has been completed (see `RESEARCH_PLAN.md`), so no novelty claim is made. All experimental results come from a synthetic benchmark whose ground truth is defined by the same author as the method; they are not evidence of real-world accuracy. Author, affiliation and venue: to be determined.

**Keywords:** trip planning, readiness scoring, critical path method, task dependencies, accountability, retrieval-augmented generation, modular monolith.

---

## Abstract

Travellers prepare for a trip by completing interdependent tasks (identity checks, tickets, accommodation, insurance) under deadlines and a limited budget. Completion percentages and deadline reminders hide the failure that matters most: a task whose deadline has not passed but which can no longer be finished in time because its own lead time, or that of its prerequisites, no longer fits before departure. We describe DTRR (Dependency-Aware Trip Readiness and Recovery), a *proposed* approach implemented as a deterministic engine inside a Spring Boot modular monolith. DTRR (i) validates the task graph as a DAG, (ii) runs a critical-path forward/backward pass to compute per-task float, (iii) combines completion, critical-path health, lead-time slack and budget coverage into a transparent 0–100 readiness score with hard-blocker caps, and (iv) generates recovery actions that are filtered by deterministic date and budget feasibility checks. A stateless Python sidecar provides retrieval-augmented question answering and destination recommendation, but never writes data or changes tasks or money. Departure is gated by a server-side rule requiring every mandatory task to be completed and, for high-priority tasks, supported by a user-supplied verification reference. On a 60-scenario synthetic benchmark, DTRR flagged all 45 at-risk trips with no false positives (F1 = 1.00), against F1 = 0.12 for a checklist baseline and no detections for a deadline-only baseline. Because scenario ground truth is assigned by construction by the method's author, these figures show that the implementation matches its specification and that the baselines lack the information to see these risks; they do not show real-world accuracy. Score weights and thresholds are uncalibrated design choices.

## 1. Introduction and Problem Statement

Trip preparation is a small project-management problem solved with consumer tools that are not built for it. Typical itinerary apps and checklists record *whether* an item is done. They rarely record that a visa takes 15 days, that a hotel booking cannot be confirmed before the ticket exists, or that both must happen before a departure that is now 18 days away. The consequence is *silent infeasibility*: the trip is already unrecoverable on the day the plan is last viewed, yet every deadline is still in the future and the checklist looks healthy.

We address three questions, stated as design goals rather than hypotheses:

1. **Detection.** Can dependency and lead-time information expose at-risk trips earlier than completion-percentage and deadline-only signals?
2. **Recovery.** Can the system propose corrective actions that are verifiably feasible given the days and money remaining?
3. **Trustworthy AI use.** Can language-model and retrieval components be added to a planning product without letting them decide anything that affects money or task state?

**Contributions (as engineering contributions, not claims of novelty).**

- A deterministic readiness and recovery engine built from standard components (topological ordering, critical path method, weighted scoring) and exposed with a full per-factor breakdown.
- A hybrid architecture in which AI output is advisory, validated at the boundary and applied only through the normal deterministic path after explicit user confirmation, and in which core features keep working when the AI service is down.
- A verifiable-completion and departure-gate rule that turns "I'm ready" into a checkable server-side state.
- A reproducible 60-scenario synthetic benchmark with the limitations of its ground truth stated explicitly.

## 2. System Architecture

### 2.1 Modular monolith plus stateless AI sidecar

The system has two deployable services and one database (Figure 1). We deliberately avoid microservices, message brokers and caches: the domain is small, transactions span trips, tasks and budgets, and a single deployable simplifies correctness and review.

```
Browser (React + TypeScript)
   │  HTTPS, JWT
   ▼
Spring Boot 4 / Java 21  ──────────────►  MySQL (Flyway-managed schema)
 controller → service → repository          system of record
   │  internal token, strict JSON
   ▼
FastAPI (Python)  — stateless sidecar
 context extraction · destination recommender · RAG Q&A · readiness explainer
```

*Figure 1. Authority and data flow.*

Rules that follow from this layout:

- The browser talks to Spring Boot only. FastAPI never connects to MySQL and holds no authoritative state.
- Spring Boot owns identity (BCrypt-hashed passwords, short-lived JWTs), per-user authorization on every resource, validation and error handling.
- All business rules that affect money or task state (budget arithmetic with `BigDecimal` and an explicit currency, deadlines, dependencies, task state, readiness, blocker detection, accountability) are deterministic and unit tested inside Spring Boot.

### 2.2 The AI sidecar and its trust boundary

The sidecar offers four capabilities: (a) reducing free text to a strict `TravelContext` schema; (b) a two-stage destination recommender (attribute scoring over a shortlist, then semantic similarity) that returns the top three destinations with a per-factor breakdown; (c) retrieval-augmented question answering over a curated knowledge base, with refusal when retrieval support is insufficient; (d) a readiness explainer that narrates numbers computed elsewhere. The current build runs with a local rule-based language model and TF-IDF embeddings with a NumPy cosine search; an external OpenAI-compatible provider is optional, and a FAISS backend exists behind the same interface.

Because user text reaches the sidecar, it is treated as untrusted. Requests and responses use strict Pydantic models (`extra=forbid`); model output is schema-validated before use; out-of-domain and instruction-injection questions are refused with no sources; and nothing returned by the sidecar is executed. Spring Boot passes recommendations to the user as suggestions. A failure or timeout yields a degraded, deterministic response rather than an error in a core feature.

### 2.3 Verifiable completion and departure gate

Completing a mandatory task of priority HIGH or CRITICAL requires a non-blank `verificationReference` (a booking ID, PNR, policy number or short note), stored with a UTC `verifiedAt` stamp; otherwise the API returns `400 VERIFICATION_REFERENCE_REQUIRED`. Prerequisite completion is checked first (`409 PREREQUISITES_INCOMPLETE`). Moving a trip to `READY` or `IN_PROGRESS` returns `409 DEPARTURE_GATE_BLOCKED`, with the blocking task titles in the error details, while any mandatory task is incomplete, blocked, overdue, or completed without the required proof. A started trip can only be completed or cancelled. The reference is *not validated against any external system*; it is an accountability prompt, not proof of a booking.

## 3. The DTRR Model

Let a trip have departure date $D$ and evaluation date $t_0$ (today). Let $T$ be the set of tasks. Each task $i$ has a deadline $d_i$, an estimated lead time $\ell_i \in \mathbb{N}$ (days), a priority $p_i \in \{\text{LOW, MEDIUM, HIGH, CRITICAL}\}$, an estimated cost $c_i \ge 0$, a mandatory flag $m_i$, and a state; let $R \subseteq T$ be the resolved tasks and $U = T \setminus R$ the unresolved ones. Let $E \subseteq T \times T$ be dependency edges $(j, i)$ meaning "$j$ must finish before $i$ starts".

### 3.1 Graph validity

$G = (T, E)$ must be a DAG. Adding an edge $(j, i)$ is rejected if $i$ already reaches $j$ in $G$, including the self-loop $j = i$; the error returns a cycle path (e.g. `[5, 1, 2, 3, 5]`). Validation is a reachability search over the graph, linear in $|T| + |E|$ per insertion. Given a DAG, a topological order $\pi$ is computed once and reused by every later pass. Dependencies may be *constraining* or not: only edges whose prerequisite is unresolved constrain scheduling.

### 3.2 Critical-path schedule and float

For unresolved tasks, in topological order,

$$ES_i = \max\Big(t_0,\ \max_{j \in \mathrm{pre}(i)\cap U} EF_j\Big), \qquad EF_i = ES_i + \ell_i.$$

In reverse topological order, the latest finish is bounded by the earlier of the task's own deadline and the departure date, and by the latest start of every constrained dependent $k$:

$$LF_i = \min\Big(d_i,\ D,\ \min_{k \in \mathrm{dep}(i)\cap U} \big(LF_k - \ell_k\big)\Big).$$

The **float** (lead-time slack) is

$$\phi_i = LF_i - EF_i \quad(\text{in days}).$$

A task is *infeasible* when $\phi_i < 0$: even if work starts today, it cannot finish by the date the plan requires. This is exactly the silent infeasibility of Section 1, because $d_i$ may still be in the future. A task is *on the critical path* if $\phi_i \le \theta_c$ ($\theta_c = 3$ days by default) and *blocks downstream* if it has constrained dependents. Simplifications: work already in progress does not shorten lead time, independent tasks are assumed parallelizable by the traveller, and weekends and holidays are ignored.

### 3.3 Readiness score

Let $M_U = \{i \in U : m_i\}$ be the unresolved mandatory tasks and $K \subseteq M_U$ those that are critical-path or downstream-blocking. Four factors, each in $[0,1]$:

- **Completion** $f_1 = \dfrac{\sum_{i \in R,\, m_i} w(p_i)}{\sum_{i:\, m_i} w(p_i)}$ with $w = (1, 2, 3, 4)$ for LOW…CRITICAL (1 if no mandatory tasks).
- **Critical-path health** $f_2 = \dfrac{|\{i \in K : \phi_i \ge 0\}|}{|K|}$ (1 if $K = \emptyset$).
- **Lead-time slack** $f_3 = \dfrac{1}{|M_U|}\sum_{i \in M_U} \mathrm{clamp}_{[0,1]}\!\big(\phi_i / H\big)$ with horizon $H = 7$ days (1 if $M_U = \emptyset$).
- **Budget coverage** $f_4 = \mathrm{clamp}_{[0,1]}\!\big(\max(0, B_{cap} - B_{spent} - B_{reserve}) / \sum_{i \in U} c_i\big)$ (1 if there is no cap or nothing left to pay).

The raw score is

$$S_0 = 100\,\sum_{k=1}^{4} \omega_k f_k, \qquad (\omega_1, \omega_2, \omega_3, \omega_4) = (0.30,\ 0.30,\ 0.25,\ 0.15).$$

A *hard blocker* exists if some mandatory task is infeasible; a *shortfall* exists if remaining task costs exceed available funds. Caps stop a good average from hiding a failing trip:

$$S = \min\big(S_0,\ 49 \text{ if hard blocker},\ 79 \text{ if shortfall}\big),$$

rounded to one decimal. Bands are ON_TRACK ($S \ge 80$), AT_RISK ($50 \le S < 80$) and OFF_TRACK ($S < 50$). The trip is flagged *at risk* when a hard blocker or shortfall exists. Each factor is reported with its weight, value, contribution and a plain-language explanation. **The weights, horizon, float threshold, caps and band edges are initial design choices and have not been fitted or validated on data.**

### 3.4 Budget-feasible recovery

For an at-risk trip the planner generates candidate actions of four kinds, and judges each one *independently* against the same reserve:

1. **Expedite prerequisite.** Replace $\ell_j$ by $\lfloor \ell_j (1 - r)\rfloor$ with $r = 0.5$ at cost $\max(\kappa\, c_j,\ f_{min})$ with $\kappa = 0.5$ and $f_{min} = ₹500$ (the benchmark uses a notional minimum of 50). Feasible iff the cost $\le$ remaining reserve, the expedited task's new earliest finish $\le D$, and the recomputed schedule is *strictly better* (more feasible tasks or larger minimum float).
2. **Reschedule dependent.** Move $d_i$ to $EF_i$. Feasible iff $EF_i \le D$.
3. **Drop optional task.** Skip an optional task that is infeasible, or that costs money while the budget is short.
4. **Reallocate reserve.** Move reserve money to task funding when mandatory tasks are unfunded.

Every proposed action carries a feasibility verdict and, when rejected, a reason. Combining actions is left to the traveller, so reported feasibility is a per-action guarantee, not a joint plan. Applying an action is a separate, explicit user-confirmed call; the planner itself never mutates state. Currency is explicit; the INR rate card used to pre-fill budgets is a set of rounded planning assumptions, not sourced prices.

### 3.5 Complexity

The forward and backward passes and the score are $O(|T| + |E|)$. The benchmark's mean DTRR evaluation latency was 0.027 ms per scenario on one JVM after warm-up (indicative only).

## 4. Experimental Evaluation

### 4.1 Setup

We generated 60 synthetic trip scenarios from fixed seeds (15 per class) and ran three strategies on identical input:

- **B1 Checklist:** at risk iff completion percentage is below 50%.
- **B2 Deadline-only:** at risk iff some unresolved mandatory task is already past its deadline.
- **DTRR:** the engine of Section 3 with default parameters.

Classes: *Normal* (no risk), *HiddenPrerequisite* (a prerequisite chain whose summed lead times exceed the days available while every deadline is still in the future), *LateLeadTime* (a long-lead task started too late), and *BudgetConstrained* (remaining costs exceed funds). Ground truth ("trip at risk") is assigned **by construction** from the generator's parameters. The class balance is 15 negatives and 45 positives; precision, recall and F1 are for the positive "at risk" label. The scenario generator and all numbers below come from the repository's benchmark runner and are reproducible (`dtrr-benchmark-summary.csv`, `dtrr-benchmark-results.csv`).

*Early warning* is measured with task states frozen ("no further progress"): the evaluation date is swept from today to departure, and lead = (first date an unresolved mandatory task misses its deadline) − (first date the strategy flags the trip).

### 4.2 Results

**Table 1. Detection over all 60 scenarios (as produced by the benchmark).**

| Method | TP | FP | FN | TN | Precision | Recall | F1 | Accuracy |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| B1 Checklist | 3 | 2 | 42 | 13 | 0.6000 | 0.0667 | 0.1200 | 0.2667 |
| B2 Deadline-only | 0 | 0 | 45 | 15 | undefined (no positive predictions) | 0.0000 | undefined | 0.2500 |
| DTRR | 45 | 0 | 0 | 15 | 1.0000 | 1.0000 | 1.0000 | 1.0000 |

**Table 2. Early warning and recovery (all 60 scenarios).**

| Method | Mean lead (days) | Lead samples | Recovery feasibility (%) | Mean latency (ms) |
|---|---:|---:|---:|---:|
| B1 Checklist | 5.67 | 3 | 0.00 | 0.0004 |
| B2 Deadline-only | 0.00 | 45 | 0.00 | 0.0018 |
| DTRR | 7.67 | 45 | 97.78 | 0.0267 |

*Recovery feasibility* is the share of at-risk trips for which at least one proposed action is feasible and independently re-validated. B1 and B2 have no recovery planner, so their value is 0 by definition. For DTRR, 100.00% of the scenarios that have an expected recovery (budget-constrained class) were offered one. Critical-task flagging (DTRR only): precision 0.8760, recall 1.0000.

**Table 3. DTRR by scenario class.**

| Class (n = 15 each) | B1 recall | B2 recall | DTRR precision / recall / F1 | DTRR mean lead (days) | DTRR recovery feasibility (%) |
|---|---:|---:|---:|---:|---:|
| Normal | n/a (no positives) | n/a | no positives; 0 false positives | n/a | n/a |
| HiddenPrerequisite | 0.0000 | 0.0000 | 1.0000 / 1.0000 / 1.0000 | 9.00 | 93.33 |
| LateLeadTime | 0.0667 | 0.0000 | 1.0000 / 1.0000 / 1.0000 | 7.87 | 100.00 |
| BudgetConstrained | 0.1333 | 0.0000 | 1.0000 / 1.0000 / 1.0000 | 6.13 | 100.00 |

On the Normal class, B1 raised 2 false alarms (accuracy 0.8667); B2 and DTRR raised none.

### 4.3 Interpretation

The pattern is the expected one given the design of the scenarios. B2 sees nothing because in the hidden-prerequisite and late-lead-time classes no deadline has yet passed; B1 mostly misses at-risk trips because completion percentage is unrelated to feasibility, and it raises false alarms on healthy trips that simply have not started. DTRR detects all positives because the generator's ground truth *is* a statement about lead times, dependencies and funds, which DTRR's inputs include and the baselines' do not. These results therefore verify that the implementation matches its specification and that the baselines lack the information to see these risks. They do **not** estimate how DTRR would perform on real trips, with real users, real task lists and real lead-time uncertainty. A perfect F1 on self-defined ground truth should not be read as a performance claim.

## 5. Threats to Validity and Honest Limitations

**Construct and internal validity.**

- *Synthetic, author-assigned ground truth.* Labels are produced by construction by the author of the method under test. The experiment is a specification test, not independent validation. Independent labelling (e.g. by domain-aware annotators) or real trip data would be needed.
- *Uncalibrated heuristics.* Factor weights (0.30/0.30/0.25/0.15), the 7-day slack horizon, the 3-day critical float, the 49/79 caps, the band edges, priority weights, the 50% expedite effect and cost, the B1 50% threshold, and the INR rate card are design choices. No sensitivity analysis or fitting has been done.
- *Class imbalance and small $n$.* 15 negatives against 45 positives; 60 scenarios from fixed seeds; no confidence intervals. Differences between per-class cells are not statistically tested.
- *Early-warning definition.* Lead is measured under a "no further progress" assumption and compares each method with the first missed deadline, which favours methods that look ahead; B2 has lead 0 by construction.
- *Baseline strength.* B1 and B2 are deliberately simple. The planned B3 (critical-path analysis without budget and recovery reasoning) and B4 (an LLM-only advisor) are not implemented, so the table does not show whether DTRR's gain comes from the critical-path analysis itself, which is classical, or from the additional budget and recovery logic.
- *Critical-flag precision* (0.876) shows the generator's ground truth and DTRR's definition of "critical" are not identical; we have not analysed the discrepancy.

**External validity.**

- No real users, no user study, no ethics review, no usability or trust measurement.
- Lead times are user- or template-supplied estimates; real processes (visas, rail quotas, permits) are uncertain and rule-dependent. The starter-task offsets and the permit keyword heuristic are unvalidated.
- Parallel work on independent tasks, weekends and holidays, and in-progress effort are simplified away.
- The knowledge base and destination dataset (18 Indian destinations) are hand-written and small; permit and booking-window statements may become outdated and are not authoritative. The recommender and RAG components have been exercised only through functional tests and smoke tests; their relevance quality is not evaluated here. A rule-based local model and TF-IDF retrieval were used; results with an external LLM are unknown. A regional-query filter is deterministic keyword matching.
- The verification reference is free text and is not checked against any booking system, so the departure gate guarantees only that the traveller supplied a note.

**Engineering scope.** The live end-to-end run (Section 6) exercised one user journey on a developer machine. Container packaging has not been built or run, there is no load testing, and no security review beyond the controls listed in Section 2.

## 6. Implementation Status

The repository contains Spring Boot, FastAPI and React components. A live end-to-end run against MySQL, Spring Boot, FastAPI and the Vite dev server passed 48 of 48 scripted HTTP checks covering authentication, recommendation, trip creation with a generated starter timeline, cycle rejection, verification and departure gating, grounded and refused question answering, cross-user isolation and frontend reachability. Backend unit and API tests (135 run, 1 skipped), AI-service tests and frontend tests also pass. These are functional checks, not performance or user evidence.

## 7. Conclusion and Future Work

DTRR combines classical ingredients (DAG validation, critical-path float, weighted scoring, feasibility filtering) into a transparent readiness and recovery engine for travel preparation, inside an architecture in which AI is advisory and every authoritative decision is deterministic and testable. On a synthetic benchmark the engine behaves as specified and outperforms two simple baselines that lack dependency and lead-time information; because ground truth is author-defined, this is a consistency result and not evidence of real-world accuracy. Whether the approach is novel is *unknown* pending a literature review of project scheduling, schedule-risk analysis, task-management and travel-planning systems.

Planned work, in order of importance: (1) the literature and comparable-system review and gap analysis; (2) independent ground truth, either third-party labelled scenarios or a small, ethically approved user study; (3) a B3 critical-path baseline and an optional LLM-only B4; (4) sensitivity analysis and calibration of weights and caps with held-out data; (5) joint, rather than per-action, recovery planning; (6) evaluation of the recommender and RAG components for relevance and groundedness; (7) hardening and deployment verification of the container packaging.

## Reproducibility

Benchmark: run the backend test suite (`./mvnw test` in `backend/`); the benchmark writes `target/dtrr-benchmark-results.csv` and `target/dtrr-benchmark-summary.csv` from fixed seeds. The numbers in Tables 1–3 are copied from the summary produced by the run on the date of this draft. Latency figures are single-machine, indicative only.

## References

To be determined. A structured literature search (ACM DL, IEEE Xplore, Scopus, Google Scholar) is planned in `RESEARCH_PLAN.md`; no citations have been collected, and none are invented here. Foundational topics to cite after the search include the critical path method, PERT and schedule-risk analysis, resource-constrained project scheduling, retrieval-augmented generation, and itinerary-recommendation systems.
