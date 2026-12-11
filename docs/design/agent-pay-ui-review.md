# Agent Pay UI Kit Review

Member C's `/agent/pay` page reuses the baseline shared UI instead of introducing a second visual system.

| Shared component | Use on Agent Pay |
|---|---|
| `PageHeader` | Page title and description |
| `Money` | Bill amount, fee, total and commission |
| `StatusBadge` | Final payment status on the receipt |
| `EmptyState` | Billers API error state |
| `LoadingState` | Billers API loading state |
| shadcn `Button`, `Card`, `Input` | Customer details, bill review and receipt |

The page is routed behind the `AGENT` role guard. The MSW handlers provide the inquiry and payment APIs while the backend payment endpoint is owned by Member B. Fee calculations use `decimal.js`: 2.50 EGP for electricity and water, 1.5% (minimum 1.00 EGP) for mobile top-up, and 2.00/4.00 EGP for NetCo up to/above 200 EGP. The mock receipt calculates 40% of the service fee as agent commission and exposes it only for `COMPLETED` payments.

No shared UI primitive was changed by this task; the page composes the established components and states.
