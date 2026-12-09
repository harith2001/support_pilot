---
doc_id: double-charge
title: Duplicate charge handling
version: "1.0"
effective_date: "2026-01-01"
---

# Duplicate charge

Nova Mobile treats two payments as duplicates when the amount, the merchant, and the time match.
The time match is 120 seconds or less.
The customer reports the duplicate in the Nova Mobile app.
Nova Mobile places a hold on the second payment during the review.

# Refund time

Nova Mobile returns a confirmed duplicate within five business days.
Nova Mobile sends the refund to the same wallet.
Nova Mobile sends a message when the refund is complete.
The customer keeps the receipt until the refund arrives.
Nova Mobile does not return a fee that belongs to a valid first payment.
