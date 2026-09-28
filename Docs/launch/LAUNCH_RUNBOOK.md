# ChiefMunch launch runbook

Everything the code can't do for you: console setup, keys, and store forms.
Values the app expects are marked **exact** — change them in code too if you
change them here.

Order matters. Steps with waiting time are marked ⏱.

---

## 0. Decisions to make first

| Decision | Recommendation | Why |
|---|---|---|
| Plans | **Monthly $9.99 and Yearly $59.99 with a 7-day free trial on Yearly.** Drop the weekly plan. | Weekly plans ($3.99/wk ≈ $207/yr) are the pricing pattern the app's "no billing tricks" pitch criticizes. Judges for the HAMM award will notice. |
| Support email | A dedicated address (not your personal one) | Shown publicly on both store pages and optionally in the app. |
| Location feature | Keep | It's requested only when the user taps for restaurant context. Declare it (see Data safety). |

---

## 1. Deploy the Worker (AI proxy + legal pages)

The apps now send identity headers and expect `/privacy` and `/terms` to exist.

```bash
cd chiefmunch-email-worker
npm install
npx wrangler secret put REVENUECAT_SECRET_KEY   # after step 2 — the sk_... secret key
npx wrangler deploy
```

Check:
- `https://chiefmunch-email-worker.hectorta1989.workers.dev/privacy` and `/terms` load.
- Daily budgets are in `wrangler.toml` (`FREE_GLOBAL_DAILY_CALLS = 3000` is the hard cost cap). Change and redeploy anytime; no app update needed.

> Old debug builds installed before this change get **401** from the new Worker. Reinstall them.

---

## 2. RevenueCat

1. Create a project **ChiefMunch**.
2. **Entitlement** — identifier `plus` or `chiefmunch_pro`. Both apps and the Worker accept either (`RevenueCatConfig.entitlementIDs`, `BillingManager.ENTITLEMENT_IDS`, `ENTITLEMENT_IDS` in `metering.ts`); use one, not both, and attach every product to it.
3. **Apps** — add the Google Play app (package `com.hectorta.chiefmunch`) and the App Store app (bundle ID `com.hectorta.chiefmunch`).
4. **Products** (after the store products exist, steps 3.4 and 4.3) — import them and attach both to `plus`.
5. **Offering** — identifier `default`, mark it **Current**, add packages `$rc_annual` and `$rc_monthly` with the Play and App Store products. `$rc_lifetime` is supported by both apps if you ever sell a one-off; it shows as "Lifetime · $x once" rather than a per-period price.
6. **Paywall** — design one for the `default` offering (Paywalls editor). The apps render it automatically when RevenueCat is configured. Include price, billing period and trial terms (the templates do), and add Terms/Privacy links in the footer.
7. **Customer Center** — enable and configure it in the RevenueCat dashboard. Both apps open it from Settings → ChiefMunch Plus when subscribed.
8. **API keys** (Project settings → API keys):
   - Google public key `goog_...` → `android/local.properties`: `revenueCatGoogleKey=goog_...`
   - Apple public key `appl_...` → `ios/Config/Secrets.xcconfig` and GitHub secret `REVENUECAT_APPLE_API_KEY`
   - Secret key `sk_...` → Worker secret `REVENUECAT_SECRET_KEY` (step 1). **Never** put it in an app.
   - Test Store key `test_...` → already in `ios/Config/Debug.xcconfig`. Replace it if you recreate the project.

### 2.1 Test Store (before Apple and Google approve anything)

The RevenueCat Test Store simulates purchases with no store product setup, so the paywall, the entitlement gate and the Customer Center can all be exercised now:

- iOS debug builds use it automatically when there is no `appl_` key (`ios/Config/Debug.xcconfig` → `REVENUECAT_TEST_API_KEY`). The paywall footer says "Test Store — purchases here are simulated".
- **Debug builds only.** The SDK crashes on purpose if a `test_` key reaches a release build, TestFlight included, so it is never set in `Release.xcconfig`, and `RevenueCatConfig.apiKey` ignores `test_` keys in release regardless.
- UI tests pass `--ui-testing`, which skips the store entirely, so screenshots and smoke tests stay offline and deterministic.
- Test subscriptions renew on an accelerated clock (a month renews about every 5 minutes, up to 5 times, then cancels).
- In the dashboard, create Test Store products, attach them to the entitlement and add them to the `default` offering — otherwise the paywall loads with no plans.
- Android keeps its own debug test store (`BillingMode.DEBUG_TEST_STORE`); it does not need this key.

---

## 3. Google Play

### 3.1 App + production access
1. Play Console → Create app → name ChiefMunch, app, free, declarations.
2. Your account predates Nov 13, 2023, so the 12-tester closed test should not apply — confirm the **Production** track isn't locked before planning around it.

### 3.2 Build the bundle
```bash
cd android
# local.properties: revenueCatGoogleKey=goog_...   (optional) supportEmail=you@domain
./gradlew bundleRelease
# → app/build/outputs/bundle/release/app-release.aab (signed with keystore.properties)
```
Bump `versionCode` in `app/build.gradle.kts` for every upload after the first.

### 3.3 First upload ⏱
Upload the AAB to **Internal testing** first. RevenueCat can't validate Play purchases until a signed bundle has been uploaded.

### 3.4 Subscriptions
Monetize → Subscriptions → Create subscription:
- Product ID: `chiefmunch_plus` (Play IDs can't be changed later)
- Base plans: `yearly` (auto-renewing, 1 year, $59.99) with an offer `free-trial` (7-day free trial, new customers), and `monthly` (1 month, $9.99).
- Activate both base plans.

A Play merchant/payments profile must exist before this page works.

### 3.5 Service credentials for RevenueCat ⏱ up to 36 h
Follow RevenueCat → Apps → Google Play → Service credentials (Google Cloud service account with the Play Developer API, invited in Play Console with financial and order permissions). Start this early; RevenueCat shows "Invalid credentials" until Google propagates it.

### 3.6 Test a real purchase
Play Console → Settings → **License testing** → add your Google account. Install from the internal testing link, buy the monthly plan, and confirm in RevenueCat → Customers that `plus` is active. Then cancel from Settings → ChiefMunch Plus (Customer Center).

### 3.7 App content forms

**Privacy policy URL:** `https://chiefmunch-email-worker.hectorta1989.workers.dev/privacy`

**Ads:** No ads.

**App access:** All features available without login. Note for reviewers: "No account needed. Free tier gives 3 AI scans per day; Settings → ChiefMunch Plus shows the subscription."

**Data safety** (answers reflect what the code does as of this branch):

| Data type | Collected? | Shared? | Notes |
|---|---|---|---|
| Photos | Yes, processed ephemerally | No (service providers) | Meal photos sent to the AI provider to analyse; not stored. Required for AI scans. |
| Other user-generated content (text, voice transcripts, Coach messages) | Yes, ephemeral | No | Sent to AI provider; not stored. |
| Health info / Fitness info | Yes, ephemeral | No | Today's steps, sleep and active calories included in Coach questions. Optional. |
| Approximate + Precise location | Yes, ephemeral | No | Only when the user asks for restaurant context; used for geocoding. Optional. |
| Purchase history | Yes | No | RevenueCat, to verify the subscription. |
| Device or other IDs | Yes | No | Random app user ID for RevenueCat and usage limits. |
| Email logging (optional) | Yes | No | Forwarded receipt items held ≤ 7 days. |

- Data encrypted in transit: **Yes** (HTTPS).
- Users can request deletion: data is on-device; Settings → Clear All Data. Usage counters expire within 3 days.

**Health apps declaration** and **Health Connect permissions**: declare the app as a health/fitness app and justify each permission — read weight, body fat, active and total calories, steps, sleep (targets and Coach context); write nutrition, weight, body fat (sync what the user logs).

**Content rating:** questionnaire → no user-to-user interaction, no gambling/violence. **Target audience:** 18+ (a calorie tracker; avoids the Families policy).

### 3.8 Store listing

- Short description (≤ 80): *Snap, say or scan a meal. AI calorie & macro tracking, free with your own key.*
- Full description: adapt `demo/devpost.md` "What it does". Keep claims to what ships: 3 free AI scans/day, Plus = 30 scans + 50 Coach messages/day, own key = unlimited.
- App icon 512×512, feature graphic 1024×500.
- Phone screenshots: 2–8, **aspect ratio no more than 2:1**. The emulator's 1080×2400 (2.22:1) is rejected as-is — pad to 1080×2160 or crop.

---

## 4. App Store

### 4.1 Identifiers
Apple Developer → Identifiers → App ID `com.hectorta.chiefmunch` with the **HealthKit** capability.

### 4.2 App Store Connect
1. **Agreements, Tax, and Banking** → the **Paid Apps** agreement must be active, or subscriptions won't load.
2. New app → iOS, bundle ID above, SKU `chiefmunch`.

### 4.3 Subscriptions
Subscription group **ChiefMunch Plus**, products (**exact** IDs, already used by the app's StoreKit fallback):
- `chiefmunch.plus.yearly` — 1 year, $59.99, introductory offer 1-week free trial
- `chiefmunch.plus.monthly` — 1 month, $9.99

Optional, only if you decide to sell a one-off: a **non-consumable** `chiefmunch.plus.lifetime` (the app's StoreKit fallback and paywall already handle it; in RevenueCat put it in the `$rc_lifetime` package).

Each needs a display name, description and review screenshot. Then RevenueCat → App Store app → upload the **In-App Purchase Key** (.p8) so RevenueCat can validate StoreKit 2 transactions.

### 4.4 CI signing and TestFlight
Create an App Store Connect API key (Users and Access → Integrations → App Store Connect API, role **Admin** (automatic signing must create a distribution certificate, which lower roles cannot)). Add GitHub repository secrets:

| Secret | Value |
|---|---|
| `APPLE_TEAM_ID` | 10-character Team ID |
| `ASC_KEY_ID` | API key ID |
| `ASC_ISSUER_ID` | Issuer ID |
| `ASC_KEY_P8_BASE64` | `base64 -i AuthKey_XXXX.p8` |
| `REVENUECAT_APPLE_API_KEY` | `appl_...` |

Then Actions → **iOS** → Run workflow on `launch-readiness` with **Upload to TestFlight** checked. The job archives with automatic signing and uploads; the build number is the run number.

On a Mac instead: `brew install xcodegen && cd ios && xcodegen generate && open ChiefMunch.xcodeproj`, with `Config/Secrets.xcconfig` filled in.

### 4.5 App Privacy (nutrition labels)
- Tracking: **No**.
- Purchases → Purchase History: collected, linked to a random user ID, used for App Functionality (RevenueCat).
- Identifiers → User ID: collected, App Functionality.
- Photos, health and location are sent to process a request in real time and not retained, so under Apple's definition they are not "collected". If you prefer to disclose them anyway, mark them App Functionality, not linked, not tracking.

### 4.6 Review information
- Notes: "No login. Free tier: 3 AI food scans per day. Subscription: Settings → ChiefMunch Plus. Health data is optional and used only for daily targets and Coach answers."
- Provide a sandbox tester only if Review asks.
- Age rating: answer the questionnaire honestly; say yes to health/medical or wellness information where it asks, since the Coach gives nutrition suggestions. Apple assigns the rating from those answers.
- Screenshots: 6.9-inch iPhone set (1320×2868).

### 4.7 Known review risks
- **Guideline 3.1.1** — the paywall mentions using your own AI key. The iOS copy is deliberately mild ("Already pay for an AI provider? You can add your own API key in Settings"). If Review objects, remove that sentence from `PaywallFooterLinks` in `PlusPaywallView.swift`.
- **Guideline 1.4.1** (health/medical) — Terms state estimates aren't medical advice; keep that wording in the description too.

---

## 5. Shipaton submission (deadline Sep 30, 11:45 pm PT)

- Public store link(s), RevenueCat **Project ID** (Project settings), 1024×1024 icon, screenshot ≥ 1179×2556 without device frames, demo video under 2 minutes.
- Judges need premium access: the yearly plan's free trial covers this; Play promo codes are an alternative.
- Update `demo/devpost.md` before submitting: it still mentions weekly plans and "the most accurate analysis model".
