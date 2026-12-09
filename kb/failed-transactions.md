---
doc_id: failed-transactions
title: Failed transaction handling
version: "1.0"
effective_date: "2026-01-01"
---

# Failed payment

Nova Mobile marks a payment as failed when the receiver does not accept it.
Nova Mobile does not take the amount for a failed payment.
A failed payment stays in the history with the status Failed.
The customer can open the payment and read the reason.

# Reversal

Nova Mobile returns a reserved amount within 30 minutes.
The customer sees the return as a reversal in the history.
Nova Mobile sends a message when the reversal is complete.
The customer starts a new payment when the reason is corrected.
Nova Mobile does not charge a fee for the failed attempt.
