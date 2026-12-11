## What and why

Closes #<issue-number>

Describe the change and the reason for it in one or two sentences.

## How to test

- [ ] `cd backend && ./mvnw verify`
- [ ] `cd frontend && npm run lint && npm run build`
- [ ] `docker compose build`
- [ ] Add any focused test classes or manual steps used for this change.

## Checklist

- [ ] Tests added or updated and passing locally.
- [ ] No business rule is hard-coded; values are in configuration.
- [ ] Money uses `BigDecimal`; balances only change through ledger entries.
- [ ] Module boundaries are respected; no imports of another module's internal packages.
- [ ] Migrations are added, not edited, if the schema changed.
- [ ] OpenAPI, diagrams, and ADRs are updated if affected.
- [ ] Prompt log is updated if AI was used; AI tool is named in commits where it wrote more than half.
- [ ] I can explain every line in this PR.
