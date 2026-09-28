# Pre-review audit — 29 Sep 2026

A pass over the things Google Play and App Review reject for, plus what a first
user would notice. Findings are split into what's fixed in this branch and what
only you can do in the consoles.

## Fixed here

| What | Where | Why it mattered |
|---|---|---|
| The app icon was a mockup: a small rounded icon sitting inside a blurry photo of a room. iOS showed the whole thing, and Android's adaptive icon used the same image as its foreground. | `ios/.../AppIcon.appiconset/*`, `android/.../drawable-nodpi/ic_splash_logo.png`, `ic_launcher_foreground.png`, `mipmap-*/ic_launcher*.png` | The App Store icon and both home-screen icons would have been a blurry photo. Apple also rejects icons that draw an icon inside an icon. Rebuilt as the neon glyph on the app's own near-black, full-bleed, no alpha. |
| Subscription disclosure ran two sentences together: "7-day free trial, then $59.99 / year Renews automatically until cancelled." | `PaywallScreen.kt`, `PlusPaywallView.swift` | Both stores require the price, period and trial terms to be stated clearly next to the buy button. |
| A lifetime purchase would have claimed it "renews automatically". | same two files | Untrue for a one-off, and the kind of billing claim review reads closely. |
| The weight card's button truncated to "Recor". | `HomeScreen.kt` | Visible on the home screen, and it would have been in the store screenshots. |
| `TestDataSeeder` was three empty stubs, so the adb demo-data hooks did nothing. | `services/Services.kt` | Needed for the store screenshots; now seeds 90 days of meals, weight, body fat, water, workouts and a Coach conversation. Debug builds only. |

## Checked and fine

- **Debug seeders** (`seed_test_data`, `restore_real_data`, `reset_onboarding`) are inside `if (BuildConfig.DEBUG)`, so a release build ignores the adb intents.
- **Health Connect**: the `ACTION_SHOW_PERMISSIONS_RATIONALE` intent filter Play requires is present, and the nine health permissions are all used by features.
- **Location** is requested only when the user taps for restaurant context, and both stores get an honest usage string.
- **iOS usage strings** exist for camera, microphone, speech, location and both HealthKit directions, and each says what the data is for.
- **No analytics, ads or tracking SDKs** in either app, which keeps the Data Safety and App Privacy forms simple and honest.
- **No accounts**, so the account-deletion requirements don't apply. Data lives on device and Settings → Clear All Data removes it.
- **Restore purchases** is reachable from the paywall and from Customer Center.
- **The dead `setHealthConnectEnabled` extension** in `Services.kt` is shadowed by the real `PreferencesStore` member, so the toggle does persist. Worth deleting one day; harmless now.
- `versionCode 1`, `targetSdk 36`, `minSdk 26` — fine for a first upload.

## Still open, and only you can do these

1. **Deploy the Worker.** `https://…workers.dev/privacy` and `/terms` currently return **404**. Both store listings require a reachable privacy policy, and the paywall links to both pages. This blocks submission on both stores. Needs `npx wrangler login` from you, then I can deploy.
2. **Store credentials and products** — see `LAUNCH_RUNBOOK.md` sections 2–4. The Play service credentials have a propagation wait of up to 36 hours, so start there.
3. **Content rating, Data Safety, Health apps declaration** — answers are drafted in the runbook, but the forms have to be submitted by you.

## Known review risks (unchanged)

- **Guideline 3.1.1**: the paywall mentions using your own AI key. The wording is deliberately mild and points at Settings, not at an external purchase. If Review objects, delete that sentence from `PaywallFooterLinks`.
- **Guideline 1.4.1**: estimates aren't medical advice. The terms say so; keep that line in the store description too (it's in `STORE_LISTING.md`).
- Play's **Health apps** declaration will ask why each Health Connect permission is needed; the runbook has the justifications.
