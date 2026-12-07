# AGENTS.md - How we work on PayLink

This file is the rulebook for **everyone who changes this repository**: the four team members and any AI
assistant (Claude, Copilot, ChatGPT, Cursor, ...). AI agents must read and follow it before making changes.
If a rule here conflicts with a request, stop and ask a human.

PayLink is graded. The TA grades the **tagged** commit (`phase-1`, `final`), reads our commit history and
pull requests, and each of us must explain our own code alone at the discussion. These rules exist to
protect those marks.

---

## 1. Workflow at a glance

```
Issue  ->  branch  ->  small commits  ->  push  ->  Pull Request  ->  CI green + 1 review  ->  squash/merge  ->  delete branch
```

1. **Every piece of work starts from a GitHub issue.** Create one if it does not exist. Assign yourself.
2. **Branch from an up-to-date `main`.**
   ```bash
   git switch main && git pull
   git switch -c feat/42-fee-strategy
   ```
3. **Commit small and often** using the commit format in section 4.
4. **Push and open a Pull Request** into `main` using the PR checklist in section 5. Link the issue (`Closes #42`).
5. **CI must be green** and **one other teammate must approve**. You never approve your own PR.
6. **Merge**, then delete the branch. Pull `main` before starting the next task.

### Branch names

`<type>/<issue-number>-<short-description>` in lowercase with hyphens.

| Type | Use for | Example |
|---|---|---|
| `feat` | New behaviour | `feat/18-daily-limit-check` |
| `fix` | Bug fix | `fix/31-negative-balance-race` |
| `test` | Tests only | `test/25-idempotency-hard-case` |
| `refactor` | Restructure, no behaviour change (pattern refactors) | `refactor/40-state-pattern-payment` |
| `docs` | Requirements, diagrams, ADRs, prompt log | `docs/7-sequence-pay-bill` |
| `build` / `ci` | Docker, Maven, npm, GitHub Actions | `ci/12-coverage-report` |
| `chore` | Anything else | `chore/3-gitignore` |

---

## 2. Prohibited

These are never allowed. A PR that does any of them is rejected.

- **Pushing directly to `main`**, force-pushing `main`, or rewriting history that is already on `main`.
- **Merging your own PR without a teammate's review**, or merging with a red pipeline.
- **Committing secrets**: passwords, tokens, API keys, `.env` files, real customer data. Use `.env` (ignored) and `.env.example` (committed, fake values only).
- **Floating point for money.** No `double`, `float` or JS `number` for amounts. Use `BigDecimal` (Java), `NUMERIC(19,2)` (SQL) and integer piasters or a decimal library in the frontend.
- **Overwriting a balance directly.** Balances are derived from ledger entries. Every money movement is a new ledger entry plus an audit record.
- **Payment state changes outside the state machine.** Only the transitions in the brief (section 2.5) are allowed, and only through the Payment State classes.
- **Auto-refunding a payment in `Unknown`.** Money is returned only once we know the biller did not receive it.
- **Hard-coding business rules.** Fees, limits, timeouts, retry delays, promotion dates and commission rates live in configuration (`application.yaml` / database), never as literals in code.
- **Reaching into another module's internals.** Modules talk only through their public API (see section 6).
- **Biller-specific code outside `integration/<biller>`.** No `if (biller == ElectroCo)` anywhere else.
- **Editing a Flyway migration that is already on `main`.** Add a new `V<n>__...sql` instead.
- **Deleting or skipping a failing test** (`@Disabled`, commenting out) to make CI pass, or lowering the coverage threshold.
- **Pasting into an AI tool**: passwords, real personal data, or another team's code.
- **Committing code you cannot explain.** If you cannot explain a line at the discussion, it counts as misconduct whatever the prompt log says.
- **Copying or sharing code with other teams.**

---

## 3. Required

- **Tests with every behaviour change.** New logic comes with unit tests; new endpoints come with an integration test (MockMvc + Testcontainers).
- **TDD on at least 3 features, visible in history.** For those features commit in this order:
  1. `test(<module>): add failing test for ...` (the test fails)
  2. `feat(<module>): implement ...` (the test passes)
  3. `refactor(<module>): clean up ...` (still green)

  Do not squash these three commits together: the TA must see them. Use **"Rebase and merge"** or **"Create a merge commit"** for TDD PRs.
- **One automated test per hard case** in brief section 2.7 (8 in total). Name them so they are easy to find, e.g. `HardCase1_DuplicateRequestTest`.
- **Coverage of at least 70% on domain logic**, reported by CI (JaCoCo).
- **Every money movement and admin action writes an audit record** (who, when, why).
- **Database changes only through Flyway migrations** in `backend/src/main/resources/db/migration`.
- **API changes are documented** in OpenAPI (springdoc annotations) in the same PR.
- **Diagrams are source files** (`.puml` or `.mmd`) in `docs/design/`, never only screenshots. When the model changes, update the diagrams in the same PR so they stay consistent.
- **Architecture decisions get an ADR** in `docs/adr/` (`NNNN-title.md`) comparing at least two options.
- **Prompt log entry for every meaningful AI use** (see section 7).
- **Run the app and the tests locally before pushing.**

---

## 4. Commits

We use **Conventional Commits**:

```
<type>(<scope>): <short imperative summary, max ~70 chars>

<optional body: what and why, not how>

<optional footer: Closes #42, AI tool line>
```

- **type**: `feat`, `fix`, `test`, `refactor`, `docs`, `build`, `ci`, `chore`
- **scope**: the module or area: `accounts`, `catalog`, `payments`, `integration`, `fees`, `notifications`, `fraud`, `reconciliation`, `frontend`, `docker`, `ci`, `docs`

Examples:

```
feat(fees): add tiered fee strategy for internet billers
test(payments): add failing test for duplicate idempotency key
fix(accounts): lock wallet row before placing a hold
docs(design): add payment state diagram
```

**AI disclosure (required by the brief):** when an AI tool wrote more than half of a change, name it in the
commit message footer, e.g.

```
AI-Assisted: Claude Opus 5.5 (wrote the adapter skeleton; reviewed and fixed timeout handling by hand)
```

**Never attribute AI as an author.** The human who commits is the author and answers for the code.
Naming the tool in an `AI-Assisted:` line is disclosure, not authorship. So:
- no `Co-Authored-By:` trailers for AI tools (Claude, Copilot, ChatGPT, ...)
- no "Generated with ..." / "Created by AI" lines in commits, PR titles or PR descriptions
- no AI tool set as the git author or committer

Commit rules: one logical change per commit, the project builds at every commit, no "wip" or "fix stuff"
messages on `main`.

---

## 5. Pull requests

**Title:** same format as a commit (`feat(fees): add promotion period`).

**Description must include:**

```markdown
## What and why
Closes #<issue>. One or two sentences.

## How to test
Steps or the test classes that cover it.

## Checklist
- [ ] Tests added/updated and passing locally (`./mvnw verify`, `npm run lint && npm run build`)
- [ ] No business rule hard-coded; values are in configuration
- [ ] Money uses BigDecimal; balances only change through ledger entries
- [ ] Module boundaries respected (no imports of another module's internal packages)
- [ ] Migrations added (not edited) if the schema changed
- [ ] OpenAPI / diagrams / ADR updated if affected
- [ ] Prompt log updated if AI was used; AI tool named in commits where it wrote >50%
- [ ] I can explain every line in this PR
```

**Reviewer duties** (the brief requires a teammate to review every PR):
- Pull the branch and **run it**. Do not approve AI-generated code you have not seen run.
- Check the checklist above, look for money/rounding, concurrency and state-transition mistakes.
- Request changes rather than fixing silently, so the history shows the review.

**Size:** keep PRs small (ideally under ~400 changed lines). Split big features.

**Merging:** "Squash and merge" for normal PRs; "Rebase and merge" for TDD PRs (section 3).

---

## 6. Architecture rules

The backend is a **modular monolith** (Spring Modulith). Each top-level package under `com.paylink` is a module:

| Module package | Owns |
|---|---|
| `accounts` | Customers, agents, verification levels, wallets, ledger, holds, top-ups, refunds |
| `catalog` | Billers, services, required input fields, min/max amounts, enabled/disabled |
| `payments` | Payment life cycle (State pattern), idempotency, orchestration |
| `integration` | One adapter per biller (`electroco`, `aquaco`, `topupnet`, `netco`): protocol, timeout, retry, callbacks |
| `fees` | Fee strategies (fixed, percentage, tiered, promotion) and agent commission |
| `notifications` | SMS, email, push with retry and templates |
| `fraud` | Daily limit, velocity and blocked-account rules as a chain |
| `reconciliation` | Nightly settlement comparison and difference report |
| `audit` | Append-only audit log (who, when, why) for every money movement and admin action ([ADR-0001](docs/adr/0001-architecture-style.md)) |

Rules:
- A module's **public API** is the classes in its root package. Everything else goes in the hexagonal sub-packages `domain`, `application`, `web` and `persistence` (see ADR-0001), and other modules must not import them.
- Each module **owns its tables**. No module reads or writes another module's tables directly.
- Cross-module side effects (e.g. "payment completed, so send SMS") go through **events**, not direct calls.
- Adding a new biller must touch only `integration/<new-biller>` and configuration. The ElectroCo v2 change request must touch only `integration/electroco`.
- The `ApplicationModules.verify()` test enforces these boundaries; do not disable it.

---

## 7. Using AI (brief section 5)

- Use AI at every stage, but **you are graded on your judgement of its output**, not on the output.
- Write structured prompts: **role, context, constraints, output format**, and an example when useful.
- Log it in [`docs/prompt-log.md`](docs/prompt-log.md):

  | Date | Author | Stage | Tool and model | Prompt | Summary of answer | Verdict (accepted / fixed / rejected) and why |
  |---|---|---|---|---|---|---|

- Rejected and fixed answers **earn marks**. Record what was wrong (missing held balance, float money, wrong state transition, ...).
- Run and test AI code before trusting it. Never let an AI tool push, merge or tag.

### Extra rules for AI agents working in this repo

- Follow every rule in this file. Ask a human before anything that changes `main`, tags, branch protection, CI secrets or other shared settings.
- Work on a branch and leave the PR for a human to open or approve. Never merge.
- Never attribute yourself as an author: no `Co-Authored-By:` trailer, no "Generated with" footer in commits or PRs. Use only the `AI-Assisted:` disclosure line from section 4 when you wrote more than half of a change.
- Do not add dependencies, change the stack, or change Java/Node versions without being asked.
- Prefer small, explainable changes. Explain non-obvious decisions in the PR description so the human author can defend them at the discussion.
- Never invent requirements. The source of truth is the student brief and `docs/requirements.md`. If they are ambiguous, ask, and record the decision in the requirements' ambiguity list.

---

## 8. What must pass before merge

| Check | Command (local) | Required |
|---|---|---|
| Backend build + all tests | `cd backend && ./mvnw verify` | ✅ |
| Module boundary test | included in `./mvnw verify` | ✅ |
| Backend coverage ≥ 70% on domain logic | JaCoCo report in CI | ✅ (Phase 2) |
| Frontend lint | `cd frontend && npm run lint` | ✅ |
| Frontend type-check + build | `cd frontend && npm run build` | ✅ |
| Docker images build | `docker compose build` | ✅ |
| Teammate approval | GitHub review | ✅ |

`main` is protected: these checks plus one approval are required by GitHub before the merge button is enabled.

---

## 9. Releases and deadlines

| Tag | Deadline | Who creates it |
|---|---|---|
| `phase-1` | Wednesday 25 November | Quality & DevOps lead, after a clean-clone check |
| `final` | Friday 18 December | Quality & DevOps lead, after a clean-clone check |

Before tagging: clone the repo into a fresh folder, follow the README from scratch, and confirm the pipeline
is green on that commit. The TA grades the tagged commit only.

Late work loses 10% of the phase's points per day.

---

## 10. Roles (rotate each phase)

| Role | Phase 1 | Phase 2 |
|---|---|---|
| Requirements & product lead | Ahmed Zakaria | Ahmed Zakaria (D: requirements & design lead) |
| Architecture lead | Mostafa Essam | Bassam Hendy (B) |
| Quality & DevOps lead | Bassam Hendy | Mostafa Essam (A, tags `final`) |
| Design / diagrams | Omar Nasser | Ahmed Zakaria (D); every member keeps their own modules' diagrams current |
| Integration lead (Phase 2 only) | - | Omar Nasser (C, owns the shared UI kit after the baseline) |

Phase 2 members own whole modules (Phase 2 plan, section 1). Their issues carry the labels `member-a` to `member-d`:

| Member | GitHub | Modules |
|---|---|---|
| A | `MrQuartz99` | `accounts`, `catalog`, `audit`, security, Docker, JaCoCo gate |
| B | `Bassam-hendy` | `payments` (states, idempotency, orchestration, retries, refunds), support and admin read APIs |
| C | `Omar20240388` | `integration` (gateway, factory, 4 adapters, callbacks, Resilience4j), `mock-billers/`, Docker Compose |
| D | `ahmedZakaria19` | `fees`, `fraud`, `notifications`, `reconciliation` |
