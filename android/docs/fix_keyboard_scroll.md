# Fix: Keyboard blocks onboarding form fields

## Problem
On the onboarding screens (Profile, Goals, API Key), tapping a text field opens the soft keyboard. The keyboard covers the lower portion of the screen, hiding fields like Activity Level, Continue button, Goal weight, etc. Users cannot scroll down to reach the hidden content and must navigate back and re-enter the screen.

## Root cause
1. `MainActivity` did not declare `android:windowSoftInputMode="adjustResize"`, so the system did not shrink the window when the keyboard appeared.
2. Compose `imePadding()` (which adds padding equal to the keyboard height) only works when the window is resized.
3. The `GoalStep` and `ApiKeyStep` columns were missing `.verticalScroll()`, so they weren't scrollable at all.

## Solution
Apply two changes:

### 1. AndroidManifest.xml — enable window resize on keyboard show
Add `android:windowSoftInputMode="adjustResize"` to `MainActivity` so Compose receives keyboard insets.

```xml
<activity
    android:name=".MainActivity"
    android:windowSoftInputMode="adjustResize" />
```

### 2. OnboardingScreen.kt — add scroll + imePadding to every step
Wrap every onboarding step's root `Column` with:
- `.verticalScroll(rememberScrollState())` — makes content scrollable
- `.imePadding()` — adds bottom padding equal to keyboard height, pushing content above the keyboard

**ProfileStep (was already scrollable, just needed imePadding):**
```kotlin
Column(
    modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .imePadding()          // ← added
        .padding(...)
)
```

**GoalStep (was missing both):**
```kotlin
Column(
    modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())  // ← added
        .imePadding()                            // ← added
        .padding(...)
)
```

**ApiKeyStep (was missing both):**
```kotlin
Column(
    modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())  // ← added
        .imePadding()                            // ← added
        .padding(...)
)
```

## Result
- Keyboard now pushes the form content upward
- Users can scroll to reach all fields while the keyboard is open
- The Continue button remains visible above the keyboard
