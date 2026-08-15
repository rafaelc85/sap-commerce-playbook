/*
 * HAC Groovy - safe bulk cleanup of corrupted cart data.
 *
 * Pattern: detect with FlexibleSearch (see ../flexiblesearch/data-integrity.md),
 * dry-run first, fix in small batches, log every PK you touch.
 *
 * Covers two real-world cases:
 *  1. Carts/entries whose price FK points at a deleted row
 *     -> null the reference and mark the cart stale (calculated=false),
 *        so the next legitimate flow recalculates it cleanly.
 *  2. Orphaned entries whose cart is gone
 *     -> remove them; when a remove-interceptor blocks the removal (common
 *        with accelerator/extension-pack interceptors), disable ONLY the
 *        REMOVE interceptors for this session-scoped operation.
 *
 * Run in HAC > Console > Scripting Languages (Groovy), commit mode OFF first.
 */
import de.hybris.platform.core.model.order.CartModel
import de.hybris.platform.servicelayer.interceptor.impl.InterceptorExecutionPolicy
import de.hybris.platform.servicelayer.search.FlexibleSearchQuery

def DRY_RUN = true   // flip to false only after reviewing the dry-run output

def flexibleSearchService = spring.getBean("flexibleSearchService")
def modelService = spring.getBean("modelService")
def sessionService = spring.getBean("sessionService")

// --- Case 1: carts with dangling price reference -------------------------
def dangling = flexibleSearchService.search(new FlexibleSearchQuery('''
    SELECT {c.pk} FROM {Cart AS c}
    WHERE {c.price} IS NOT NULL
      AND NOT EXISTS ({{ SELECT {p.pk} FROM {AbstractOrderPrice AS p}
                         WHERE {p.pk} = {c.price} }})
''')).result

println "Carts with dangling price FK: ${dangling.size()}"
dangling.each { CartModel cart ->
    println " - ${cart.code} (${cart.pk})"
    if (!DRY_RUN) {
        cart.setPrice(null)
        cart.setCalculated(Boolean.FALSE)   // stale -> next flow recalculates
        modelService.save(cart)
    }
}

// --- Case 2: orphaned entries, remove-interceptor in the way -------------
def orphans = flexibleSearchService.search(new FlexibleSearchQuery('''
    SELECT {e.pk} FROM {CartEntry AS e}
    WHERE NOT EXISTS ({{ SELECT {c.pk} FROM {Cart AS c} WHERE {c.pk} = {e.order} }})
''')).result

println "Orphaned entries: ${orphans.size()}"
if (!DRY_RUN && !orphans.isEmpty()) {
    // Disable only REMOVE interceptors, only inside this session closure.
    def disabledTypes = Set.of(InterceptorExecutionPolicy.InterceptorType.REMOVE)
    sessionService.executeInLocalViewWithParams(
            [(InterceptorExecutionPolicy.DISABLED_INTERCEPTOR_TYPES): disabledTypes]) {
        orphans.each { entry ->
            println " removing ${entry.pk}"
            modelService.remove(entry)
        }
    }
}

println DRY_RUN ? "DRY RUN - nothing changed." : "Done."
