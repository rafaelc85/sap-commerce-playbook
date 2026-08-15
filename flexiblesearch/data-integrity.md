# FlexibleSearch — data integrity checks

Queries for finding corrupted commerce data before it turns into runtime exceptions. Run in HAC → Console → FlexibleSearch. All read-only.

## Carts pointing at a price row that no longer exists

Destructive recalculation (delete + recreate of price rows) can be interrupted mid-flight, leaving carts with dangling price references. These typically surface later as `YNoSuchEntityException` during conversion.

```sql
SELECT {c.pk}, {c.code}, {c.modifiedtime}
FROM {Cart AS c}
WHERE {c.price} IS NOT NULL
  AND NOT EXISTS ({{
      SELECT {p.pk} FROM {AbstractOrderPrice AS p}
      WHERE {p.pk} = {c.price}
  }})
```

Same check at entry level:

```sql
SELECT {e.pk}, {e.order}, {e.entryNumber}
FROM {CartEntry AS e}
WHERE {e.price} IS NOT NULL
  AND NOT EXISTS ({{
      SELECT {p.pk} FROM {AbstractOrderPrice AS p}
      WHERE {p.pk} = {e.price}
  }})
```

> Adjust the price attribute/type names to your solution (e.g. telco/utilities accelerators keep prices in their own `AbstractOrderPrice` hierarchy).

## Orphaned cart entries (cart deleted, entries left behind)

```sql
SELECT {e.pk}, {e.creationtime}
FROM {CartEntry AS e}
WHERE NOT EXISTS ({{
    SELECT {c.pk} FROM {Cart AS c} WHERE {c.pk} = {e.order}
}})
```

## Stale carts that the removal job should have collected

Sanity-check `cartRemovalJob` is actually completing in production (`cartRemovalAge` default is often 60 days):

```sql
SELECT COUNT({c.pk})
FROM {Cart AS c}
WHERE {c.modifiedtime} < ?ageLimit
```

## Promotion results referencing missing promotions

```sql
SELECT {pr.pk}, {pr.order}
FROM {PromotionResult AS pr}
WHERE NOT EXISTS ({{
    SELECT {p.pk} FROM {AbstractPromotion AS p} WHERE {p.pk} = {pr.promotion}
}})
```

## Tips

- Always `SELECT` PKs + a timestamp first and eyeball volumes before writing any fix script.
- Keep the detection query next to the cleanup script in version control — you will run both again.
- After cleanup, restart/roll the API pods if the platform cache may hold PKs of removed items.
