# ImpEx recipes

Small, battle-tested ImpEx fragments. Values are illustrative — adapt catalog ids and uids.

## Idempotent base site + store wiring

```impex
$productCatalog = myProductCatalog
$contentCatalog = myContentCatalog

INSERT_UPDATE BaseSite; uid[unique = true]; stores(uid); defaultLanguage(isocode)
                      ; mysite            ; mystore     ; en

INSERT_UPDATE BaseStore; uid[unique = true]; catalogs(id)                    ; currencies(isocode); defaultCurrency(isocode)
                       ; mystore           ; $productCatalog,$contentCatalog ; USD,BRL            ; USD
```

`INSERT_UPDATE` + `[unique = true]` keys make the script safe to re-run — the golden rule for anything that lands in `essentialdata`/`projectdata`.

## Disabling a cronjob everywhere (incident response)

```impex
UPDATE CronJob; code[unique = true]; active
              ; someAggressiveJob  ; false
```

## Catalog-aware product update (avoid the "wrong catalog version" classic)

```impex
$catalogVersion = catalogversion(catalog(id[default = myProductCatalog]), version[default = Staged])[unique = true, default = myProductCatalog:Staged]

UPDATE Product; code[unique = true]; $catalogVersion; approvalStatus(code)
              ; SKU-1001          ;                ; approved
```

Forgetting the catalog-version qualifier and updating Online instead of Staged (or creating duplicates) is one of the most common ImpEx mistakes in support tickets.

## User group + permission seed

```impex
INSERT_UPDATE UserGroup; uid[unique = true]; groups(uid)
                       ; supportagentgroup ; employeegroup

INSERT_UPDATE Employee; uid[unique = true]; groups(uid)       ; loginDisabled
                      ; support.agent     ; supportagentgroup ; false
```

## Tips

- Header abbreviations (`$catalogVersion`) belong at the top of the file, once.
- Prefer many small task-scoped files over one giant script — reviewable and individually re-runnable.
- In CCv2, anything manual you ran through HAC ImpEx must also land in a versioned patch/update script, or the next environment build erases the fix.
