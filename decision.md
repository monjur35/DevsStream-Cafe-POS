# Cafe POS decisions and checkpoints
### D1 — How does the clock keep working offline?

The fake server adds 150 seconds to Android's network time. The app saves that timestamp alongside the device's elapsed time and boot count.
While offline, the app adds only the time elapsed since that sample. Changing the phone's date doesn't affect the calculation.
After an app restart, the saved sample is usable if the boot count still matches and elapsed time hasn't gone backwards. A reboot requires a fresh sample.
The menu stays available without a sample. Automatic time setup still needs a solution on API 24–32.


### D6 — What do we store? (Partial)

The menu is small and refreshes as a whole, so a single JSON file keeps the catalog version, products, rules, promotions and optional server time sample together.
Products refer to shared modifier groups by ID. That lets both coffees use the same milk options without duplicating prices or limits.
The draft order payload keeps the catalog version, selected IDs, quantities and original unit prices in poisha. A later menu change shouldn't change what the customer paid.
The Room schema and final order JSON are still open.


### C1 — Why store money in poisha, and how does VAT round?

A Double stores 1,094.31 BDT as a nearby binary value. Small errors can put a percentage calculation on the wrong side of a rounding boundary. A Long stores the same amount exactly as 109,431 poisha.

47.025 BDT × 100 = 4,702.5 poisha. That's exactly halfway between 4,702 and 4,703, so half-up rounding gives 4,703 poisha, or 47.03 BDT.
Each percentage calculation rounds to the nearest poisha. Only the final payable rounds to whole BDT.



### C4 — The phone says 19 November and the café is offline. Which day gets the sale?

The phone's date alone can't tell us. The sale belongs to the date in Dhaka at the estimated server time.
For example, if the last server reading was 23:58 on 19 November and five minutes have passed, it's 00:03 on 20 November in Dhaka. The sale belongs to 20 November, even if the phone still shows the 19th.

Without a valid time sample, the app can't reliably assign a business day. How checkout handles that case is still undecided.
