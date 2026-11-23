# Prompt log

Every meaningful use of an AI tool is recorded here (brief section 5). Be honest: rejected and fixed
answers earn marks when the reason is explained.

Phase 1 needs at least 5 entries, including 2 where the first answer was wrong and the prompt was improved.
Phase 2 needs at least 5 new entries, including at least 5 AI suggestions that were rejected or fixed.

| Date | Author | Stage | Tool and model | Prompt | Summary of answer | Verdict (accepted / fixed / rejected) and why |
|---|---|---|---|---|---|---|
| 2026-11-23 | Ahmed Zakaria | Requirements | Gemini | Act as a Senior Business Analyst. Write functional requirements FR-1 to FR-7 for PayLink covering customer registration, verification upgrade, wallet balance/history, top-up, ledger, and biller catalog using Given/When/Then format. | Generated 7 user stories with Given/When/Then acceptance criteria, priorities, and basic wallet operations. | Fixed: The initial output updated the wallet balance directly on top-up and missed that balances must be computed from append-only ledger entries (FR-5) and the 5,000 vs 30,000 EGP daily limits. I refined the prompt and fixed FR-1, FR-2, FR-4, and FR-5. |
| 2026-11-23 | Ahmed Zakaria | Requirements | Gemini | Review the PayLink project brief for ambiguities in account verification, wallet top-ups, disabling active billers, and agent wallets, and propose clear decisions in a Markdown table. | Identified 6 edge-case ambiguities (KYC approval flow, top-up limits/fees, in-flight payments when disabling a biller, append-only refund entries, multi-service billers, and agent wallets) with concrete decisions. | Accepted: All 6 decisions align with the business rules in section 2.6 and clarify how FR-1 to FR-7 interact with the ledger and audit log. |
| 2026-11-23 | Mostafa Essam | Requirements | Claude Opus 5.5 | Act as a business analyst. Using brief sections 2.4-2.7 and the Given/When/Then template in docs/requirements.md, write user stories FR-8 to FR-15 (inquiry, pay, idempotency, life cycle, holds, timeouts, TopUpNet callbacks, multiple billers) with priorities and exact EGP values, covering the related hard cases. | 8 stories with 2-4 Given/When/Then criteria each, using the brief's state names and business-rule values; covers hard cases 1, 2, 3, 4, 6 and 8. | Accepted: the amounts, limits, timeouts and retry times match brief section 2.6, only the transitions in section 2.5 are allowed, and an Unknown payment is never refunded directly. |
