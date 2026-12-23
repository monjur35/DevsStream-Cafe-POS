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

### D3 — When are the order ID and card reference saved?

The first saved cart gets a client order ID that survives restarts and upload retries. Each new card attempt gets a separate reference.
Before calling the terminal, commit the order, its lines, the intended card amount and the reference to Room. After a crash, look up that reference before doing anything else.
An unanswered lookup leaves the attempt unresolved. Room cannot prove whether the terminal took the money.

### D5 — Which prices survive a menu update?

Editable carts use the latest menu and are priced again at review. Checkout freezes the catalog version, names, choices, unit prices, discounts, VAT and payable.
If the Latte price changes while three sales are waiting to upload, each receipt and upload uses its saved sale figures. Only new quotes use the new price.

### D6 — What do we store?

Room keeps an editable cart, orders, numbered lines, payment attempts and one receipt counter per Dhaka business date. Matching products, sizes and modifier quantities share one cart line before pricing. Different configurations stay separate.
The paid order, lines, payments and daily receipt allocation commit together. Unique IDs protect against duplicate orders, card references and receipts.
The upload JSON carries the client ID, receipt, server timestamp, catalog version, line selections and prices, discounts by ID, totals and applied tenders. All money is integer poisha.
The replaceable menu and time sample stay in the existing JSON cache. Sale history remains independent of that file.


### C1 — Why store money in poisha, and how does VAT round?

A Double stores 1,094.31 BDT as a nearby binary value. Small errors can put a percentage calculation on the wrong side of a rounding boundary. A Long stores the same amount exactly as 109,431 poisha.

47.025 BDT × 100 = 4,702.5 poisha. That's exactly halfway between 4,702 and 4,703, so half-up rounding gives 4,703 poisha, or 47.03 BDT.
Each percentage calculation rounds to the nearest poisha. Only the final payable rounds to whole BDT.



### C4 — The phone says 19 November and the café is offline. Which day gets the sale?

The phone's date alone can't tell us. The sale belongs to the date in Dhaka at the estimated server time.
For example, if the last server reading was 23:58 on 19 November and five minutes have passed, it's 00:03 on 20 November in Dhaka. The sale belongs to 20 November, even if the phone still shows the 19th.

Without a valid time sample the cashier can edit the cart, but checkout waits for a reliable business date.
