# Resolving the 403 Error for AI Photo Analysis

## The Problem
When users entered their API key (e.g., for Google Gemini) during onboarding or in settings, and then attempted to take a photo for AI food analysis, the app returned a `403 Permission Denied` error:
`"Method doesn't allow unregistered callers (callers without established identity). Please use API Key or other form of API consumer identity to call this API."`

This meant the request was being sent without the API key, even though the user had entered it.

## Root Cause: Storage Key Mismatch
The issue was caused by a mismatch between how the API key was saved in the UI and how it was looked up by the background service.

1. **Saving the Key**: The `OnboardingViewModel` saved the key into the encrypted `KeyStore` using the provider's display name as the key.
   ```kotlin
   container.keyStore.setKey("Google Gemini", s.geminiKey)
   ```

2. **Loading the Key**: The `FoodAnalysisService` retrieved the key by passing the `AIProvider` enum to `keyStore.apiKey(provider)`. However, `KeyStore.kt` used the enum's internal name (`provider.name`) for the lookup.
   ```kotlin
   fun apiKey(provider: AIProvider): String? = getKey(provider.name)
   ```
   For Gemini, `provider.name` is `"GEMINI"`. Since `"GEMINI"` does not match the stored key `"Google Gemini"`, the lookup returned `null`.

## The Fix
To resolve this mismatch, we updated the `AIProvider` enum to explicitly define the key name used for storage, and updated the `KeyStore` to use this new property.

### 1. Update `AIProvider.kt`
Added an `apiKeyName` property to the `AIProvider` enum that matches the display name used for storage:

```kotlin
enum class AIProvider {
    @SerialName("Google Gemini")   GEMINI,
    // ...

    val apiKeyName: String get() = when (this) {
        GEMINI        -> "Google Gemini"
        // ...
    }
}
```

### 2. Update `KeyStore.kt`
Modified the `apiKey` and `setApiKey` functions to use `provider.apiKeyName` instead of `provider.name`:

```kotlin
// Before:
// fun apiKey(provider: AIProvider): String? = getKey(provider.name)
// fun setApiKey(provider: AIProvider, key: String?) = setKey(provider.name, key)

// After:
fun apiKey(provider: AIProvider): String? = getKey(provider.apiKeyName)
fun setApiKey(provider: AIProvider, key: String?) = setKey(provider.apiKeyName, key)
```

With these changes, the app correctly looks up the API key using `"Google Gemini"`, successfully attaches it to the request, and allows the AI food scanner to correctly identify the food name and calories without hitting a 403 error.
