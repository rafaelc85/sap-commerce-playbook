# SAP Commerce pitfalls — field notes

Hard-won rules from production incidents on high-traffic SAP Commerce Cloud (CCv2) storefronts. Each entry: the trap, why it bites, the rule.

## 1. Reads that write (the cart recalculation race)

**Trap:** listing endpoints that recalculate (`getCarts` with `recalculate=true`). Recalculation is destructive — promotion results and price rows are deleted and recreated.

**Why it bites:** front ends duplicate calls (double-render, retries, gateways). Two identical GETs running in parallel means two writers deleting the rows the other is converting → `JaloObjectNoLongerValidException` → intermittent 4xx/5xx that "cannot be reproduced". The pattern is nearly deterministic under parallel load, yet looks random in monitoring.

**Rules:**
- A read endpoint must never perform destructive writes.
- Where recalculation is unavoidable, gate it on `calculated == false` (idempotent for duplicates) and make failures degrade, not propagate.
- Add client-side single-flight/dedupe for cart GETs; audit every retry layer (front end, app, gateway).

## 2. Global feature flags in site-agnostic beans

**Trap:** a feature-flag service without a site dimension gating beans that sit in shared calculation chains (RAO populators, discount strategies, calculation services).

**Why it bites:** the flag flips for the new site, but the beans run for *all* sites — promotion evaluation on the untouched site becomes unstable between recalculations, and the incident report points at the wrong channel.

**Rules:**
- Any bean reachable from a shared chain guards on the site of the **order being processed** (never the session — sessions lie inside jobs and mixed OCC calls).
- Rollout checklists must list which shared beans a flag activates.

## 3. Swallowed exceptions in recalculation flows

**Trap:** `try { recalculate(cart) } catch (Exception e) { LOG.warn(...) }` inside a flow that already persisted partial state.

**Why it bites:** it manufactures half-recalculated carts that are *persisted* — corrupted data that outlives the request and breaks later, far from the cause.

**Rule:** multi-step mutations (reset prices → recalculate → save) run inside a transaction (`TransactionTemplate`); a failure rolls back rather than persisting an intermediate state. Log-and-continue is only acceptable when the state is still consistent.

## 4. Remove-interceptors vs. data cleanup

**Trap:** cleanup scripts fail because an accelerator/extension-pack remove-interceptor vetoes the removal of the very rows you are trying to purge.

**Rule:** for session-scoped surgical cleanup, disable only `InterceptorType.REMOVE` via `InterceptorExecutionPolicy.DISABLED_INTERCEPTOR_TYPES` inside `executeInLocalViewWithParams` — never globally, never for SAVE/VALIDATE.

## 5. Cluster caches remember deleted PKs

**Trap:** after fixing corrupted rows, errors continue on *some* requests only.

**Why it bites:** each node's entity cache may still hold PKs of removed items; whichever replica serves the request decides whether it fails.

**Rule:** after structural data cleanup, do a rolling restart of the API pods (CCv2) or invalidate the affected caches cluster-wide.

## 6. Metrics that mix incidents

**Trap:** counting all HTTP 400s as "the cart bug" during an incident.

**Why it bites:** unrelated failures (e.g. JWT signature errors after an IdP key rotation) inflate the metric, hide the real trend, and make the fix look ineffective.

**Rule:** slice error metrics by exception class and endpoint before drawing conclusions; verify a suspicious 4xx spike isn't a co-occurring, unrelated incident.

## 7. Verify the janitors actually run

**Trap:** assuming `cartRemovalJob` (and friends) are doing their job in production.

**Rule:** check completion status and volumes periodically; a silently failing maintenance job turns into millions of stale rows that amplify every other cart-related issue.
