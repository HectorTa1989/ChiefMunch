# Store listing copy

Paste-ready text for Google Play and App Store Connect. Every number here
matches the code (`EntitlementGate` on Android, `AIQuota` on iOS): free is 3 AI
scans and 5 Coach messages a day, Plus is 30 and 50, your own key is unlimited.
If those change, change this file too.

---

## Google Play

### App name (≤ 30)

```
ChiefMunch: AI Calorie Tracker
```

### Short description (≤ 80)

```
Snap, say or scan a meal. AI calorie and macro tracking, free with your own key.
```

### Full description (≤ 4000)

```
Log a meal in seconds. Point your camera at the plate, say what you ate, paste a
recipe or scan a barcode — ChiefMunch works out the foods, portions, calories and
macros, and every number stays editable.

LOG IT HOWEVER YOU LIKE
• Photo scan — one picture of a mixed plate becomes separate, editable items,
  each with calories, protein, carbs, fat and a confidence rating.
• Nutrition label mode — point at a packet and skip the typing.
• Reference mode — put a bank card next to the plate and portion estimates use
  it for scale.
• Voice — "two scrambled eggs and a slice of toast" is enough.
• Recipe parser — paste an ingredient list, set the servings, get one serving's
  nutrition.
• Barcode and search — Open Food Facts and USDA FoodData Central, with the
  source shown on every result.
• Quick add and recent meals — the things you eat every week are one tap.

YOUR DAY AT A GLANCE
• A calorie budget built from your height, weight, activity and goal.
• Macro rings, fibre, water, weight and exercise, all on one screen.
• A 0–100 daily health score and a logging streak.
• Weekly rolling goals rebalance the rest of the week after a big day.
• Weight and calorie trends over a week, a month, three months or all time.
• Health Connect sync for steps, active calories, sleep and weight.

AN AI COACH THAT KNOWS YOUR DAY
Ask about tonight's dinner or this week's protein and the answer takes your
goals, today's food and your recent weights into account.

PRICING WITHOUT THE TRICKS
Most AI trackers hide every feature behind a subscription. ChiefMunch gives you
three honest options:
• Bring your own AI key — add a key from Gemini, OpenAI, Anthropic, Groq,
  OpenRouter, Mistral, a local Ollama and more, and every AI feature is
  unlimited and free, forever. Keys are encrypted on your device and never sent
  to us. Add several keys and ChiefMunch moves to the next one when one hits its
  rate limit.
• Free, no key needed — 3 AI scans and 5 Coach messages a day, on us.
• ChiefMunch Plus — 30 AI scans and 50 Coach messages a day on the most accurate
  model, with no key to manage. Cancel in two taps from inside the app; the
  paywall itself tells you how to use your own key instead.

Everything that isn't AI — logging, barcodes, search, charts, widgets, themes,
Health Connect — is free and unlimited for everyone.

PRIVATE BY DEFAULT
No account, no sign-up, no advertising. Your diary lives on your device. Meal
photos and text go to an AI provider to be analysed and are not stored. Read the
full policy at
https://chiefmunch-email-worker.hectorta1989.workers.dev/privacy

MAKE IT YOURS
Eight accent colours, light and dark themes, and a matching home-screen icon and
widgets.

ChiefMunch gives estimates, not medical advice. Talk to a professional before
making significant changes to your diet.
```

### Graphics

| Asset | Size | File |
|---|---|---|
| Icon | 512×512 PNG, no alpha | `Docs/launch/assets/play-icon-512.png` |
| Feature graphic | 1024×500 PNG | `Docs/launch/assets/play-feature-graphic.png` |
| Phone screenshots | 1080×2160 (2:1, Play's limit) | `demo/play-screenshots/` |

### Review notes

```
No account is needed; the app opens straight into onboarding.
AI features: 3 scans and 5 Coach messages a day are free. Settings ->
ChiefMunch Plus opens the subscription. Users can instead paste their own AI
provider key in Settings -> API Key, which makes all AI features unlimited at no
cost.
Health Connect permissions are optional and requested only when the user turns
the sync on in Settings.
Location is requested only when the user taps "Refine with location" on a scan
result.
```

---

## App Store

### Name (≤ 30) and subtitle (≤ 30)

```
ChiefMunch: AI Calorie Tracker
Snap your plate, log the macros
```

### Promotional text (≤ 170)

```
Photograph a plate and get every food on it, with calories and macros you can
edit. Use your own AI key and it's unlimited, free, forever.
```

### Keywords (≤ 100, comma-separated, no spaces)

```
calorie,macro,food,diary,nutrition,photo,scanner,barcode,protein,weight,diet,coach,tracker,health
```

### Description

Use the Play full description above, minus the "Health Connect" line (say Apple
Health instead) and minus the store-specific pricing note. Apple requires the
subscription's length and price in the description:

```
ChiefMunch Plus is an auto-renewing subscription. Monthly and yearly plans are
available at the prices shown in the app; payment is charged to your Apple ID at
confirmation of purchase. It renews automatically unless turned off at least 24
hours before the end of the period, and you can manage or cancel it in the app
under Settings -> ChiefMunch Plus, or in your Apple ID settings.
Terms: https://chiefmunch-email-worker.hectorta1989.workers.dev/terms
Privacy: https://chiefmunch-email-worker.hectorta1989.workers.dev/privacy
```

### Review notes

Same as Play, plus: "The app can use the reviewer's own AI provider key, but
this is optional and no purchase happens outside the App Store. All paid
features are unlocked with the in-app subscription."

### Screenshots

`demo/appstore-screenshots-2026-09-28/appstore/` — 1320×2868 (6.9-inch), six
images, no device frames.
