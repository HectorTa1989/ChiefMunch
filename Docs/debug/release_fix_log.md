# Release Build Crash Fix Log

## Issue Description
The application consistently crashed upon launch when installed via the release APK, whereas the debug APK functioned correctly. 

## Root Cause
The crashes in the release build were caused by R8 minification and obfuscation (enabled via `isMinifyEnabled = true`). R8 aggressively strips classes and methods that are not explicitly referenced in the source code. Because several libraries rely heavily on dynamic class loading (reflection) and internal DI frameworks, R8 incorrectly removed critical runtime classes.

Specific missing components identified via crash logs:
1. **Google Tink (Cryptography)**: Caused a `NoClassDefFoundError`, breaking `EncryptedSharedPreferences`.
2. **Jetpack WorkManager & Room**: Resulted in a `RuntimeException: Failed to create an instance of androidx.work.impl.WorkDatabase`. R8 stripped the generated `_Impl` classes and database migration classes.
3. **ML Kit / Firebase**: Caused an `Unsatisfied dependency` crash because Firebase's `ComponentRegistrar` classes were stripped.

## How it was debugged
1. **Log Retrieval**: Attempted to use `adb logcat -b crash` to retrieve the stack traces from the connected device.
2. **Hardware Issue**: Encountered `Device Descriptor Request Failed` which indicates a hardware/connection fault. Resolved by checking USB ports/cables (or using wireless debugging) to re-establish the ADB connection.
3. **Trace Analysis**: The crash logs directly pointed to missing classes (`NoClassDefFoundError`) that exist in the libraries but were stripped during the release build process.

## Resolution
Added explicit `-keep` rules to `android/app/proguard-rules.pro` to instruct R8 to preserve the required classes.

**Additions to `proguard-rules.pro`:**
```proguard
# Google Tink (EncryptedSharedPreferences)
-keep class com.google.crypto.tink.** { *; }

# WorkManager
-keep class androidx.work.** { *; }
-keep class androidx.work.impl.** { *; }
-keep class * extends androidx.work.Worker { *; }

# Room
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class **_Impl { *; }

# ML Kit and Firebase Component Registrars
-keep class com.google.mlkit.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
```

After updating the ProGuard rules, the release APK was successfully rebuilt, and the app launched without any reflection-based crashes.
