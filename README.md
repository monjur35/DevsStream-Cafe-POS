# Cafe POS

An offline cafe checkout app for Android, built with Kotlin and Jetpack Compose. A cashier can customise an item, take cash or card, split a bill and check the day's sales. Room keeps the sale on the device. Uploads can wait until the connection comes back.

The menu API, order server and card terminal are all simulated inside the app. No backend setup, API key or payment account is needed. The terminal never moves real money.

**Time spent on the project — 28 hours.**

[Decisions and checkpoints](decision.md) · [Answers and calculations](answers.md)

## Install the debug APK

The prebuilt APK is in [`apk/CafePOS-debug.apk`](apk/CafePOS-debug.apk). Use Android 13 or newer for checkout. To install it from the repository root with a device connected, run

```sh
adb install -r apk/CafePOS-debug.apk
```

## Run it locally

1. Open the project root in Android Studio and let Gradle sync. Install Android SDK Platform 37.1 and Platform Tools through SDK Manager. The project includes the Gradle wrapper. The command-line build was tested with JDK 25.
2. Start an emulator or connect an Android device with USB debugging enabled. **Use API 33 or newer for checkout.** The app installs from API 24, but the current clock implementation needs API 33 to get its first trusted time sample.
3. Run the `app` configuration in Android Studio, or use the commands below from the project root.

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Start with a connection so Android can provide network time. If the first catalog request fails, tap **Retry**. Once the time sample is saved, try going offline and completing a sale. The app can reuse the sample across restarts on the same device boot.

## Try a sale

Pick a Latte, select Regular and tap **Add to order**. Add the same Latte again. **View order** should show one line with a quantity of two. A different size or set of extras gets its own line.

Tap **Review total** and choose a payment method.

- **Cash** shows how much is missing or how much change to give back. On a 231 BDT bill, entering 250 records 231 in cash and shows 19 in change.
- **Card** charges the outstanding balance. Wait for the result before starting another payment.
- **Split** takes the card portion first. On a 1,094 BDT bill, charge 600 to the card, then enter 500 cash. The receipt shows 600 card, 494 cash and 6 change.

The app checks the price again before taking the first payment. This matters if Happy Hour ends while the cashier is reviewing the bill. Once a payment starts, the order keeps the prices from that checkout.

### Try the terminal edge cases

Use **Split** on a bill above 177 BDT. Try each amount on a separate order. The supplied Java terminal uses the last two whole-taka digits to choose its response.

| Card amount | Expected result |
| ---: | --- |
| 100 BDT | Approval after about two seconds |
| 113 BDT | Decline after about one second. The balance stays due. |
| 155 BDT | Two approval callbacks. Only one payment is recorded. |
| 177 BDT | No callback. After 15 seconds the app checks the original reference and finds the approval. |

## Check sales and uploads

**Sales → Today** shows orders completed on the current Dhaka business day. Use **Choose date** for a different day. Cash and card totals use approved amounts applied to each bill. Free bakery items still count toward units sold.

**Sales → View Appendix B sample · 20 Nov 2026** opens the six example orders. Expect 4,914 BDT across six receipts, split into 2,325 cash and 2,589 card. Croissant leads with nine units. The sample runs in a separate in-memory Room database. Its six receipts stay unsynced and never affect the live receipt counter or upload queue.

The POS home screen shows pending and failed uploads. WorkManager waits for connectivity, then sends the oldest pending sale first. The fake server delays requests by 300–2,000 ms. It simulates a connection failure on 20% of calls and an HTTP 500 after saving on another 10%.

After five failures, the sale stays visible as **Failed** and later sales can go through. Open **Review uploads** and tap **Retry** to give that sale a fresh set of attempts. The same client order ID goes back to the server. The customer has already paid.

## How the code fits together

The app uses MVVM with a single Android application module. Packages separate the business rules from storage, Android services and screens.

| Package | What lives there |
| --- | --- |
| [presentation](app/src/main/java/com/monjur/cafepos/presentation) | Compose screens, ViewModels and UI state grouped by feature |
| [domain](app/src/main/java/com/monjur/cafepos/domain) | Item validation, pricing, checkout, reporting contracts and upload rules |
| [data](app/src/main/java/com/monjur/cafepos/data) | Room tables and queries, repositories, catalog cache, sample orders and fake APIs |
| [platform](app/src/main/java/com/monjur/cafepos/platform) | Android clock and network adapters, Java terminal wrapper and WorkManager integration |
| [di](app/src/main/java/com/monjur/cafepos/di) | Hilt modules that supply the implementations and shared instances |

Hilt shares the live database, terminal adapter and fake order server for the lifetime of the process. The application supplies a custom worker factory so WorkManager can create an upload worker with the same synchronization use case.

The following files cover the main steps of a sale.

- [CafeCatalog](app/src/main/java/com/monjur/cafepos/data/api/CafeCatalog.kt) defines the menu, option limits and promotions. [OrderPricing](app/src/main/java/com/monjur/cafepos/domain/pricing/OrderPricing.kt) applies them using integer poisha. Percentage calculations round half up to a poisha. Only the final payable rounds to whole BDT.
- [RoomOrderLedger](app/src/main/java/com/monjur/cafepos/data/order/RoomOrderLedger.kt) saves the order and card reference before calling the terminal. The last approved payment and receipt commit together. The daily report reads those saved prices and payments through Room Flow.
- [SyncOrders](app/src/main/java/com/monjur/cafepos/domain/sync/SyncOrders.kt) handles the upload queue. A repeated POST can safely return the original server number. Repeating a card charge can debit the customer twice, so card recovery only queries status.

## Tests

Run the JVM suite from the project root.

```sh
./gradlew test
```

For the Android suite, use a disposable emulator with a clean cart. The rotation test adds, edits and removes a cart item. The command below installs both APKs and runs the full instrumentation suite.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.monjur.cafepos.test/androidx.test.runner.AndroidJUnitRunner
```

You can also run the Android suite with `./gradlew :app:connectedDebugAndroidTest`. The [answer checks](answers.md#reproduce-the-results) print Q1–Q6 without an emulator.

## Known limitations

- **Trusted time.** The fake server adds 150 seconds to Android network time. The app advances the saved sample using elapsed time. A reboot requires another sample. On API 24–32 there is no automatic first sample, so checkout stays blocked. The menu and saved reports are still accessible.
- **Process death.** Room survives a restart. The fake server and terminal keep their maps in memory. A fresh server can forget a previous upload. The lost-response test keeps the fake server alive while reopening Room to model a separate backend.
- **Unknown card status.** A fresh terminal may return `NOT_FOUND` for a real prior approval. The app preserves the unresolved reference and blocks further payments on that order. There is no manual reconciliation screen yet.
- **Cash history.** The receipt dialog shows cash handed over and change. Only the applied cash amount is stored, so the original change cannot be reconstructed later.
