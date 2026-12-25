# Cafe POS answers

The amounts below are in BDT. The pricing tests print the intermediate amounts in poisha, so 4,703 in the test output means 47.03 BDT.

## Q1. What did each order cost?

For 20 November 2026, the six orders came to **4,914 BDT**. The cash and card columns show how each bill was settled.

| Order | Dhaka time | Payable | Cash | Card |
| --- | --- | ---: | ---: | ---: |
| O1 | 08:40 | 347 | 347 | 0 |
| O2 | 15:10 | 876 | 0 | 876 |
| O3 | 16:59 | 988 | 488 | 500 |
| O4 | 17:00 | 1,213 | 0 | 1,213 |
| O5 | 11:20 | 520 | 520 | 0 |
| O6 | 15:45 | 970 | 970 | 0 |
| **Total** | | **4,914** | **2,325** | **2,589** |

One minute makes a difference here. O3 still gets Happy Hour on the Iced Teas. O4 starts at 17:00, when the offer has already ended.

## Q2. How much came in by cash and card?

**Cash came to 2,325 BDT and card came to 2,589 BDT.** O3 is the only split bill. The customer paid 500 by card, leaving 988 − 500 = 488 in cash. Adding both columns gives the same 4,914 BDT as the six receipts.

## Q3. Which item sold the most?

**Croissant, 9 units.** O1 had one, O4 had two and O6 had six. Two of the six in O6 were free. The customer still took home six, so all six count in the sales report.

## Q4. How did O3 come to 988 BDT?

| Calculation | BDT |
| --- | ---: |
| 3 Large Iced Teas at 120 + 30 each | 450.00 |
| 2 Chicken Sandwiches at 320 each | 640.00 |
| Gross | 1,090.00 |
| P1, no bakery items | 0.00 |
| P2, 10% of the 450 beverage line | −45.00 |
| Subtotal | 1,045.00 |
| DEVS10, 10% of 1,045 | −104.50 |
| Amount subject to VAT | 940.50 |
| VAT after rounding to poisha | 47.03 |
| Amount before whole-taka rounding | 987.53 |
| **Payable** | **988** |

Both discounts were available at the order level. The coupon saved 104.50, under its 120 cap and more than the 80 threshold discount. Only the coupon applied.

The Happy Hour and coupon percentages already gave exact poisha. VAT is where rounding mattered. The engine takes 5% of 94,050 poisha, which gives 4,702.5 poisha. Half-up rounding gives 4,703 poisha. Adding that to 94,050 gives 98,753 poisha. The last step rounds 987.53 BDT to 988 BDT.

## Q5. What happens to the 1,077 BDT card payment?

| Elapsed time | What happens |
| --- | --- |
| 0 seconds | The app saves the order and an unresolved attempt for 107,700 poisha in Room. It calls `charge` once with the saved reference. The Java terminal records approval immediately. Because the amount ends in 77, it skips the callback. |
| Seconds 1 through 14 | Each second passes with no callback. The app is still waiting on the same request. There is no polling or second debit. |
| 15 seconds | The wait times out. The adapter calls `queryStatus` once with the original reference and gets `APPROVED`. The app updates the existing attempt. With the bill fully covered, Room saves the receipt and queues the sale for upload. |

**One charge, one status lookup.** The terminal already took the money at second zero. Calling `charge` again with the same reference could take it twice. The lookup returns only the status, so there is no authorization code to save on this path.

## Q6. What changes if TC-06 gets one more Brownie?

The new payable is **1,216 BDT**, up from 1,094 BDT. The time stays at 15:30 and the coupon is still DEVS10.

The original basket had two Croissants and two Brownies. Adding a Brownie takes the bakery count from four to five. Both baskets have just one complete group of three. A Brownie is still the cheapest bakery item, so P1 stays at 120 BDT. A second free item would require six bakery units.

| Calculation | BDT |
| --- | ---: |
| 2 configured Lattes, 2 Croissants and 3 Brownies | 1,480.00 |
| One free Brownie | −120.00 |
| Happy Hour on the same 820 BDT Latte line | −82.00 |
| Subtotal | 1,278.00 |
| DEVS10 reaches its cap | −120.00 |
| Discounted subtotal | 1,158.00 |
| VAT at 5% | 57.90 |
| Before final rounding | 1,215.90 |
| **Payable** | **1,216** |

The coupon would have saved 127.80 without the cap. The extra Brownie raises the coupon saving by only 4.20, from 115.80 to 120.

## Reproduce the results

Run this from the project root. Look for Q1 through Q6 in the test output.

```sh
./gradlew :app:testDebugUnitTest \
  --tests '*AppendixBTest' \
  --tests '*LegacyTerminalAdapterTest.timeoutQueriesOnceAtExactlyFifteenSeconds' \
  --tests '*OrderPricingTest.extraBrownieOnTc06' \
  --rerun --info
```

[AppendixBTest](app/src/test/java/com/monjur/cafepos/data/report/AppendixBTest.kt) prices the six orders and checks O3. [LegacyTerminalAdapterTest](app/src/test/java/com/monjur/cafepos/platform/LegacyTerminalAdapterTest.kt) uses virtual time for Q5. [CardPaymentTest](app/src/androidTest/java/com/monjur/cafepos/CardPaymentTest.kt) also checks the supplied Java terminal on Android. [OrderPricingTest](app/src/test/java/com/monjur/cafepos/domain/pricing/OrderPricingTest.kt) changes the Brownie quantity in the original TC-06 cart for Q6.
