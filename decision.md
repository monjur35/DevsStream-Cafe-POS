# Cafe POS decisions and checkpoints
### D1 — How does the clock keep working offline?

The fake server adds 150 seconds to Android's network time. The app saves that timestamp alongside the device's elapsed time and boot count.
While offline, the app adds only the time elapsed since that sample. Changing the phone's date doesn't affect the calculation.
After an app restart, the saved sample is usable if the boot count still matches and elapsed time hasn't gone backwards. A reboot requires a fresh sample.
The menu stays available without a sample. Automatic time setup still needs a solution on API 24–32.


### D2 — What can the cashier do at each stage?

The cashier can edit a draft. Starting checkout locks the quote. A partial payment leaves the balance due, and an unresolved card attempt blocks further payment until its status is known.
A decline releases the unpaid balance. Once the full amount is recorded, the cashier gets a receipt and the sale stays paid even when offline.

For cash, I record only the amount owed. If the bill is 231 BDT and the customer hands over 250 BDT, the cashier sees 19 BDT change. The payment stays at 231 BDT so the till and the uploaded sale agree. The cash received and change appear on the confirmation screen only. A retry uses the same payment ID and returns the existing receipt.

Upload starts as PENDING. Acknowledgement changes it to SYNCED. After five failures the cashier can retry a FAILED upload without taking payment again.

#### Upload order and retry

Room assigns a sequence when checkout starts. I send paid orders in that order, even if two timestamps match. I keep the oldest pending sale at the front during backoff. The fifth failed submission moves it to FAILED so one bad sale cannot hold up the rest of the shift.

Retry gives that sale five fresh attempts with its original sequence, receipt and client order ID. It never repeats a payment. A duplicate acknowledgement is enough to save the server number and mark the sale SYNCED. Waiting offline or cancelling a worker does not count as a failed submission.

### D3 — When are the order ID and card reference saved?

The first saved cart gets a client order ID that survives restarts and upload retries. Each new card attempt gets a separate reference.
Before calling the terminal, commit the order, its lines, the intended card amount and the reference to Room. After a crash, look up that reference before doing anything else.
An unanswered lookup leaves the attempt unresolved. Room cannot prove whether the terminal took the money.

### D4 — Which payment comes first, and what if the card is declined?

I take the card first. For a 1,094 BDT bill I charge 600 BDT to the card, then collect the remaining 494 BDT. If the customer hands over 500 BDT, I return 6 BDT and record 494 BDT in cash.

Before confirmation the cashier can go back to the cart. Once checkout starts, prices stay locked. A decline leaves earlier approved payments in place. If cash was already recorded, it still counts toward the bill. If the cashier is holding unrecorded cash, they should return it or count it once when confirming cash. The cashier can collect the outstanding amount in cash or start a new card attempt after a confirmed decline.

Closing the screen cannot cancel a debit. While the result is uncertain, the cashier can only check the saved reference. If the terminal cannot confirm it, the cashier must reconcile it with the payment provider before proceeding. No automatic refund or replacement charge is attempted.

### D5 — Which prices survive a menu update?

Editable carts use the latest menu and are priced again at review. Checkout freezes the catalog version, names, choices, unit prices, discounts, VAT and payable.
If the Latte price changes while three sales are waiting to upload, each receipt and upload uses its saved sale figures. Only new quotes use the new price.

### D6 — What do we store?

Room keeps an editable cart, orders, numbered lines, payment attempts and one receipt counter per Dhaka business date. Matching products, sizes and modifier quantities share one cart line before pricing. Different configurations stay separate.
The paid order, lines, payments and daily receipt allocation commit together. Unique IDs protect against duplicate orders, card references and receipts.
The upload JSON carries the client ID, receipt, server timestamp, catalog version, line selections and prices, discounts by ID, totals and applied tenders. All money is integer poisha.
The replaceable menu and time sample stay in the existing JSON cache. Sale history remains independent of that file.


#### Which orders count toward daily sales?

I use the Dhaka date saved when the receipt is issued. A split order counts once, even if its first payment was yesterday. Only approved amounts count toward cash and card. Change goes back to the customer. Both PENDING and FAILED receipts count as unsynced until the server acknowledges them.

I group sizes and extras under the product ID and count every unit handed over, including free bakery items. A tie goes to the first product ID in ascending order. If the product has several saved names that day, I display the alphabetically first saved name.

Appendix B runs in its own in-memory Room database using catalog version 1. Opening it again reuses the same six orders. They stay pending because the sample database has no upload worker. They never affect live sales, receipts or the terminal.

### C1 — Why store money in poisha, and how does VAT round?

A Double stores 1,094.31 BDT as a nearby binary value. Small errors can put a percentage calculation on the wrong side of a rounding boundary. A Long stores the same amount exactly as 109,431 poisha.

47.025 BDT × 100 = 4,702.5 poisha. That's exactly halfway between 4,702 and 4,703, so half-up rounding gives 4,703 poisha, or 47.03 BDT.
Each percentage calculation rounds to the nearest poisha. Only the final payable rounds to whole BDT.



### C2 — What if the terminal callback is unreliable?

1. **Once.** The first answer ends the wait. An approval counts toward the bill. A decline leaves the same amount due and the cashier can choose another tender.
2. **Twice.** Both callbacks refer to one attempt. Only the first answer reaches checkout, so a second approval cannot add another payment or print another receipt.
3. **Never.** After 15 seconds I check the saved reference with queryStatus. For 1,077 BDT the terminal has already taken the money, so the lookup confirms the payment. If the terminal has no record or the lookup fails, I leave the attempt unresolved and block further payments.
4. **After cancellation.** The late callback has no waiting cashier screen to update. Cancelling the wait cannot reverse a debit. The saved reference lets us check the outcome later, even if the screen closed before Room recorded the answer.

Calling charge again can take the money twice, even with the same reference. Only the status check is safe to repeat. A fresh simulated terminal loses its in-memory records, so NOT_FOUND after a restart still needs reconciliation.

### C3 — What if the app closes after the server saves the sale?

1. The server has saved the sale, but Room still shows a paid order with a PENDING upload. The app never received the server order number.
2. On the next launch the upload worker picks up that pending order when the network is available. It rebuilds the request from the saved sale using the original client order ID, prices and payments.
3. The server recognises the ID and returns the original order number with duplicate set to true. There is still one sale on the server.
4. The worker saves that number and marks the upload SYNCED together. The local receipt stays the same and the cashier never charges the customer again.

This assumes the server kept its records. The in-app fake loses its map when Android kills the whole process. I can reproduce the lost response by keeping the fake alive and reopening Room. After a real process kill a fresh fake can return duplicate false and issue a new number.

### C4 — The phone says 19 November and the café is offline. Which day gets the sale?

The phone's date alone can't tell us. The sale belongs to the date in Dhaka at the estimated server time.
For example, if the last server reading was 23:58 on 19 November and five minutes have passed, it's 00:03 on 20 November in Dhaka. The sale belongs to 20 November, even if the phone still shows the 19th.

Without a valid time sample the cashier can edit the cart, but checkout waits for a reliable business date.
