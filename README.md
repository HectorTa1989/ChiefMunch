# ChiefMunch 🍔

**AI-powered food & calorie tracker for iOS and Android.**  
Snap a photo, describe your meal by voice, or scan a barcode — ChiefMunch analyses it with your AI provider of choice and logs calories + macros instantly.

> Built by [HectorTa1989](https://github.com/HectorTa1989). Native Kotlin (Jetpack Compose) + native Swift (SwiftUI). No shared runtime, no Flutter.

---

## System Architecture

```mermaid
flowchart TB
    subgraph User["User Device"]
        subgraph Android["Android App (Kotlin / Jetpack Compose)"]
            A_UI[UI Layer\nCompose Screens]
            A_VM[ViewModel Layer\nHomeViewModel · CoachViewModel\nSettingsViewModel · OnboardingViewModel]
            A_DS[DataStore\nPreferencesStore · KeyStore]
            A_SERV[Services\nFoodAnalysisService · ChatService\nSpeechService · HealthConnectManager]
            A_RC[RevenueCat SDK\nAndroid]
            A_WID[App Widgets\nGlance · CalorieWidget · ProteinWidget]
        end

        subgraph iOS["iOS App (Swift / SwiftUI)"]
            I_UI[UI Layer\nSwiftUI Views]
            I_STORE[Store Layer\nFoodStore · WeightStore\nBodyFatStore · ProfileStore · ChatStore]
            I_SERV[Services\nGeminiService · ChatService\nSpeechService · HealthKitManager]
            I_RC[RevenueCat SDK\niOS — StoreManager]
            I_WID[Widgets + WatchOS\nFudAIWidgets · FudAIWatchApp]
        end
    end

    subgraph AI["AI Providers (BYOK)"]
        direction TB
        GEMINI[Google Gemini\ngemini-2.5-flash]
        OPENAI[OpenAI\ngpt-4o / gpt-4.1]
        ANTHROPIC[Anthropic Claude\nclaude-sonnet-4-6]
        GROQ[Groq / Together / Mistral\nOpenAI-compatible]
        OLLAMA[Ollama\nLocal LLM]
    end

    subgraph Free["Free APIs (no key required)"]
        OFF[Open Food Facts\nBarcode lookup]
        NATIVE[Android STT\niOS Speech framework]
    end

    subgraph RevenueCat["RevenueCat Dashboard"]
        RC_API[Entitlement: plus\nWeekly · Monthly · Yearly]
        RC_APPLE[Apple App Store\nIn-App Purchase]
        RC_GOOGLE[Google Play Billing]
    end

    A_UI --> A_VM --> A_DS
    A_VM --> A_SERV
    A_SERV --> AI
    A_SERV --> Free
    A_RC --> RevenueCat
    A_WID -.-> A_DS

    I_UI --> I_STORE
    I_STORE --> I_SERV
    I_SERV --> AI
    I_SERV --> Free
    I_RC --> RevenueCat
    I_WID -.-> I_STORE

    RC_APPLE --> RC_API
    RC_GOOGLE --> RC_API
```

### Data flow — food snap

```mermaid
sequenceDiagram
    actor User
    participant UI as ChiefMunch UI
    participant VM as ViewModel / Store
    participant ANALY as FoodAnalysisService
    participant AI as AI Provider (Gemini / OpenAI / …)
    participant DS as DataStore / UserDefaults

    User->>UI: Take photo / type / scan barcode
    UI->>VM: analyseFood(imageBytes, text)
    VM->>ANALY: analyseFood(prompt, imageBytes)
    ANALY->>AI: POST /v1/messages (multipart)
    AI-->>ANALY: JSON {name, calories, protein, carbs, fat, …}
    ANALY-->>VM: FoodEntry
    VM->>DS: append entry to today's log
    DS-->>UI: reactive update (Flow / @Observable)
    UI-->>User: Show result sheet + macro rings
```

### RevenueCat paywall flow

```mermaid
sequenceDiagram
    actor User
    participant App as ChiefMunch
    participant RC as RevenueCat SDK
    participant Store as App Store / Play Store

    User->>App: Exceeds free quota (4 scans)
    App->>RC: getOfferings()
    RC-->>App: Offerings {weekly, monthly, yearly}
    App-->>User: Show PaywallView / PaywallScreen
    User->>App: Tap "Subscribe – Yearly"
    App->>RC: purchase(package)
    RC->>Store: initiate purchase
    Store-->>RC: transaction
    RC-->>App: CustomerInfo {entitlements: [plus]}
    App-->>User: Unlock unlimited scans
```

---

## Features

| Feature | Free | Plus |
|---------|------|------|
| AI food photo analysis | 4 lifetime | 30 / day |
| Voice logging | — | 20 / day |
| Barcode scan (Open Food Facts) | ✅ unlimited | ✅ unlimited |
| Smart Barcode Fallback | ✅ | ✅ |
| AI Waterfall Routing & Fallbacks | ✅ | ✅ |
| Animated Scanner UI | ✅ | ✅ |
| AI Coach chat | — | 20 messages / day |
| Manual entry | ✅ | ✅ |
| Health Connect / HealthKit | ✅ | ✅ |
| Home screen widgets | ✅ | ✅ |
| BYOK (bring your own API key) | ✅ any time | ✅ any time |
| Theme colours (8 options) | ✅ | ✅ |

---

## Project Structure

```
chiefmunch/
├── android/                          # Native Kotlin Android app
│   ├── app/
│   │   ├── build.gradle.kts          # App build config + RevenueCat dep
│   │   ├── proguard-rules.pro
│   │   └── src/main/
│   │       ├── AndroidManifest.xml
│   │       └── java/com/hectorta/chiefmunch/
│   │           ├── ChiefMunchApp.kt              # Application class
│   │           ├── MainActivity.kt               # Single activity, Compose host
│   │           ├── LauncherActivities.kt         # Alternate-icon aliases
│   │           ├── data/
│   │           │   ├── PreferencesStore.kt       # DataStore wrapper (all state)
│   │           │   ├── KeyStore.kt               # EncryptedSharedPrefs for API keys
│   │           │   ├── FoodRepository.kt
│   │           │   ├── WeightRepository.kt
│   │           │   ├── BodyFatRepository.kt
│   │           │   ├── ChatRepository.kt
│   │           │   └── ProfileRepository.kt
│   │           ├── models/
│   │           │   ├── AIProvider.kt             # Enum: Gemini, OpenAI, Anthropic…
│   │           │   ├── FoodEntry.kt
│   │           │   ├── UserProfile.kt
│   │           │   ├── NutrientGoals.kt
│   │           │   ├── WeightEntry.kt
│   │           │   ├── ChatMessage.kt
│   │           │   └── …
│   │           ├── services/
│   │           │   ├── ai/
│   │           │   │   ├── FoodAnalysisService.kt   # Core AI analysis
│   │           │   │   ├── ChatService.kt           # Coach chat
│   │           │   │   ├── GeminiClient.kt
│   │           │   │   ├── AnthropicClient.kt
│   │           │   │   ├── OpenAICompatibleClient.kt
│   │           │   │   ├── FoodAnalysis.kt          # JSON parsing
│   │           │   │   ├── CoachTools.kt
│   │           │   │   ├── AiError.kt
│   │           │   │   └── RetryPolicy.kt
│   │           │   ├── health/
│   │           │   │   └── HealthConnectManager.kt
│   │           │   ├── speech/
│   │           │   │   ├── SpeechService.kt
│   │           │   │   ├── NativeSpeechRecognizer.kt
│   │           │   │   ├── AudioRecorder.kt
│   │           │   │   └── RemoteSttClients.kt
│   │           │   ├── NotificationService.kt
│   │           │   ├── OpenFoodFactsService.kt
│   │           │   ├── FoodImageStore.kt
│   │           │   ├── WeightAnalysisService.kt
│   │           │   ├── WidgetSnapshotWriter.kt
│   │           │   └── AppIconManager.kt
│   │           ├── ui/
│   │           │   ├── theme/
│   │           │   │   ├── Color.kt              # AppThemeColor enum + AppColors
│   │           │   │   ├── Theme.kt              # ChiefMunchTheme composable
│   │           │   │   └── Type.kt               # Syne + DM Mono typography
│   │           │   ├── navigation/
│   │           │   │   ├── ChiefMunchNavHost.kt
│   │           │   │   ├── BottomNavBar.kt
│   │           │   │   └── ChiefMunchRoutes.kt
│   │           │   ├── home/
│   │           │   │   ├── HomeScreen.kt
│   │           │   │   ├── HomeViewModel.kt
│   │           │   │   ├── FoodResultSheet.kt
│   │           │   │   ├── EditFoodEntrySheet.kt
│   │           │   │   ├── VoiceInputSheet.kt
│   │           │   │   ├── BarcodeScannerSheet.kt
│   │           │   │   ├── SavedMealsSheet.kt
│   │           │   │   ├── NutritionDetailSheet.kt
│   │           │   │   ├── ContextNoteSheet.kt
│   │           │   │   └── FoodSheetPrimitives.kt
│   │           │   ├── coach/
│   │           │   │   ├── CoachScreen.kt
│   │           │   │   └── CoachViewModel.kt
│   │           │   ├── progress/
│   │           │   │   ├── ProgressScreen.kt
│   │           │   │   └── ProgressViewModel.kt
│   │           │   ├── settings/
│   │           │   │   ├── SettingsScreen.kt
│   │           │   │   └── SettingsViewModel.kt
│   │           │   ├── onboarding/
│   │           │   │   ├── OnboardingScreen.kt
│   │           │   │   └── OnboardingViewModel.kt
│   │           │   ├── about/
│   │           │   │   └── AboutScreen.kt
│   │           │   └── components/
│   │           │       ├── MacroCard.kt
│   │           │       ├── ActivityRing.kt
│   │           │       ├── WeekStrip.kt
│   │           │       ├── WheelPicker.kt
│   │           │       ├── UnitToggle.kt
│   │           │       ├── ChiefGlass.kt          # glassmorphism card (was FudGlass)
│   │           │       └── InAppCameraCaptureDialog.kt
│   │           └── widget/
│   │               ├── CalorieAppWidget.kt
│   │               ├── ProteinAppWidget.kt
│   │               ├── RingBitmap.kt
│   │               └── WidgetTheme.kt
│   ├── gradle/
│   │   ├── libs.versions.toml        # Version catalog
│   │   └── wrapper/
│   ├── settings.gradle.kts
│   └── build.gradle.kts
│
├── ios/                              # Native Swift iOS app
│   ├── ChiefMunch.xcodeproj/
│   ├── ChiefMunch/
│   │   ├── ChiefMunchApp.swift        # @main entry, environment injection
│   │   ├── ContentView.swift          # Root tab/navigation
│   │   ├── Info.plist
│   │   ├── ChiefMunch.entitlements
│   │   ├── Products.storekit          # Local StoreKit test config
│   │   ├── Assets.xcassets/
│   │   ├── Models/
│   │   │   ├── AIProvider.swift
│   │   │   ├── FoodEntry.swift
│   │   │   ├── UserProfile.swift
│   │   │   ├── WeightEntry.swift
│   │   │   ├── BodyFatEntry.swift
│   │   │   ├── ChatMessage.swift
│   │   │   ├── OptionalNutrientGoals.swift
│   │   │   ├── SpeechProvider.swift
│   │   │   └── Article.swift
│   │   ├── Services/
│   │   │   ├── GeminiService.swift    # Multi-provider AI client
│   │   │   ├── ChatService.swift
│   │   │   ├── CoachTools.swift
│   │   │   ├── SpeechService.swift
│   │   │   ├── HealthKitManager.swift (→ Stores/)
│   │   │   ├── CloudKitService.swift
│   │   │   ├── FoodImageStore.swift
│   │   │   ├── APIKeyManager.swift
│   │   │   ├── KeychainHelper.swift
│   │   │   ├── ShareImportManager.swift
│   │   │   ├── WeightAnalysisService.swift
│   │   │   ├── WidgetSnapshot.swift
│   │   │   └── WidgetSnapshotWriter.swift
│   │   ├── Stores/
│   │   │   ├── FoodStore.swift
│   │   │   ├── WeightStore.swift
│   │   │   ├── BodyFatStore.swift
│   │   │   ├── ProfileStore.swift
│   │   │   ├── ChatStore.swift
│   │   │   ├── NotificationManager.swift
│   │   │   ├── HealthKitManager.swift
│   │   │   └── StoreManager.swift     # RevenueCat + StoreKit fallback
│   │   └── Views/
│   │       ├── Theme.swift            # AppThemeColor, AppColors
│   │       ├── HomeComponents.swift
│   │       ├── ProfileComponents.swift
│   │       ├── ProgressComponents.swift
│   │       ├── OnboardingView.swift
│   │       ├── FoodResultView.swift
│   │       ├── EditFoodEntryView.swift
│   │       ├── ChatView.swift
│   │       ├── VoiceInputView.swift
│   │       ├── PaywallView.swift       # RevenueCat paywall
│   │       ├── ManualEntryView.swift
│   │       ├── RecentsView.swift
│   │       ├── TextFoodInputView.swift
│   │       ├── ActivityRingView.swift
│   │       ├── AnalyzingView.swift
│   │       ├── SpinWheelView.swift
│   │       ├── ServingSizeInputView.swift
│   │       ├── ServingUnitEditor.swift
│   │       ├── CalculationMethodsView.swift
│   │       └── OptionalNutrientGoalsSettingsView.swift
│   ├── ChiefMunchWidgets/             # iOS home-screen widgets
│   │   ├── CalorieWidget.swift
│   │   ├── CalorieWidgetViews.swift
│   │   ├── ProteinWidget.swift
│   │   ├── ProteinWidgetViews.swift
│   │   ├── WidgetSnapshot.swift
│   │   └── ChiefMunchWidgetsBundle.swift
│   ├── ChiefMunchWatchApp/            # watchOS companion
│   │   ├── ChiefMunchWatchApp.swift
│   │   ├── WatchNutritionView.swift
│   │   └── WatchSnapshotReceiver.swift
│   └── ChiefMunchShare/               # Share extension
│       ├── ShareViewController.swift
│       └── ShareImportManager.swift
│
└── README.md
```

---

## Setup Guide

### Prerequisites

| Tool | Minimum version |
|------|-----------------|
| Android Studio | Meerkat (2025.1.1) |
| Xcode | 16.3 |
| Kotlin | 2.2.10 |
| Swift | 6.0 |
| compileSdk / iOS deployment target | API 36 / iOS 17 |

### Android

```bash
# Clone
git clone https://github.com/HectorTa1989/chiefmunch.git
cd chiefmunch/android

# Signing (optional — unsigned APK still builds)
cp keystore.properties.example keystore.properties
# Edit with your keystore path and passwords

# Build debug
./gradlew assembleDebug

# Build release (unsigned if no keystore.properties)
./gradlew assembleRelease
```

**RevenueCat Android key** — open `ChiefMunchApp.kt` and set:

```kotlin
RevenueCat.configure(this, "your_revenuecat_google_api_key")
```

Or put it in `local.properties`:

```
revenueCatGoogleKey=rcb_your_key_here
```

### iOS

```bash
cd chiefmunch/ios
open ChiefMunch.xcodeproj
```

1. Set your Apple developer team in project settings.
2. Add your RevenueCat Apple API key to `Info.plist` under `RevenueCatAppleAPIKey`.
3. Run on simulator or device (`Cmd+R`).

---

## RevenueCat Configuration

1. Create products in App Store Connect / Google Play Console:
   - `chiefmunch.plus.weekly`
   - `chiefmunch.plus.monthly`
   - `chiefmunch.plus.yearly`
2. In the RevenueCat dashboard, create an entitlement named **`plus`** and attach the three products.
3. Create an Offering named **`default`** with three packages: `$rc_weekly`, `$rc_monthly`, `$rc_annual`.

> The app gracefully falls back to native StoreKit (iOS) if RevenueCat is not configured (e.g. in simulator with no API key set).

---

## AI Providers

ChiefMunch is **BYOK** (bring your own key). No key is bundled. Free users can optionally subscribe to ChiefMunch Plus to use the app's own Gemini quota.

Supported providers out of the box:

| Provider | Vision | Chat | Notes |
|----------|--------|------|-------|
| Google Gemini | ✅ | ✅ | Default free-tier recommendation |
| OpenAI | ✅ | ✅ | gpt-4o / gpt-4.1 |
| Anthropic Claude | ✅ | ✅ | claude-sonnet-4-6 |
| xAI Grok | ✅ | ✅ | |
| OpenRouter | ✅ | ✅ | routes to any model |
| Together AI | ✅ | ✅ | |
| Groq | ✅ | ✅ | fast inference |
| Hugging Face | ✅ | ✅ | |
| Fireworks AI | ✅ | ✅ | |
| DeepInfra | ✅ | ✅ | |
| Mistral | ✅ | ✅ | |
| Ollama | ✅ | ✅ | local device LLM |
| Custom OpenAI-compatible | ✅ | ✅ | any self-hosted endpoint |

---

## Free APIs used (no key needed)

| API | Purpose |
|-----|---------|
| [Open Food Facts](https://world.openfoodfacts.org/data) | Barcode lookup — `GET https://world.openfoodfacts.org/api/v3/product/{barcode}.json` |
| Android SpeechRecognizer | On-device STT (no cloud call) |
| iOS Speech framework | On-device STT |
| HealthKit / Health Connect | Step counts, calories burned, weight sync |

---

## License

MIT — see [LICENSE](LICENSE).

---

## Contributing

PRs welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first.

> This project is a commercial white-label of the open-source [fud-ai](https://github.com/apoorvdarshan/fud-ai) codebase (MIT licensed). All original copyright headers are preserved inside each source file.
