# Demo script

This script takes about 3 minutes.
The demo record is this script.
This repository does not contain a video URL.
Use a configured model for the two examples.
An empty LLM_API_KEY starts the stub model.

## 0:00 Login

Open the web UI.
The page shows Demo login.
Select Kamala.
The UI calls POST /api/auth/demo-login for C-1002.

## 0:30 Duplicate charge

Send this message: I think I was charged twice for my bill yesterday.
The chat shows Looking up transactions.
The assistant describes the two bill payments.

## 1:20 Approval

The card shows the server summary.
The card shows Confirm and Reject.
The card shows the expiry countdown.
The input stays disabled.
Select Confirm.
The UI calls POST /api/approvals/{id}/confirm.
The assistant reply appears in the chat.

## 2:00 Lost phone

Reload the page.
Select Ruwan.
The UI calls POST /api/auth/demo-login for C-1003.
Send this message: I lost my phone, block my SIM.
The card shows the server summary.
Select Confirm.
Open the citation chip when the assistant cites a section.
The page scrolls to the heading whose text equals that section.

## 2:40 Dev panel

Open Dev.
The panel lists the last turn.
Each row shows the step name, the latency, the tokens, and the cost.
