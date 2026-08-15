# SAP Commerce Playbook

A field guide for **SAP Commerce (Hybris)** support and development on high-traffic storefronts: FlexibleSearch integrity checks, safe HAC Groovy cleanup scripts, ImpEx recipes, and postmortem-grade pitfall notes. Everything here comes from real production work on SAP Commerce Cloud (CCv2) B2C platforms — anonymized and generalized.

> By [Rafael Coutinho](https://github.com/rafaelc85) — senior SAP Commerce / Java backend developer. Companion repo: [sap-commerce-resilience-patterns](https://github.com/rafaelc85/sap-commerce-resilience-patterns) (extension-style reference code for the cart/promotion patterns).

## Contents

| Section | What's inside |
|---|---|
| [`flexiblesearch/data-integrity.md`](flexiblesearch/data-integrity.md) | Read-only queries that find corrupted commerce data (dangling price FKs, orphaned entries, stale carts, broken promotion results) before it becomes runtime exceptions |
| [`groovy/safe-bulk-cleanup.groovy`](groovy/safe-bulk-cleanup.groovy) | HAC cleanup script with dry-run mode, batch logging, and scoped remove-interceptor bypass |
| [`impex/recipes.md`](impex/recipes.md) | Idempotent ImpEx fragments: site/store wiring, catalog-aware updates, incident-response snippets |
| [`docs/pitfalls.md`](docs/pitfalls.md) | The rules that come out of postmortems: reads that write, global flags leaking across sites, swallowed exceptions, cluster cache ghosts, and more |

## The one rule to take away

> **A read endpoint must never perform destructive writes.** When recalculation on read is unavoidable, it must be idempotent (`calculated == false` gate) and concurrency-tolerant (degrade, don't 400). Most "random" cart errors on Hybris storefronts trace back to violating this.
