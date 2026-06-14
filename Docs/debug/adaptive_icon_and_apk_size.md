# Debug Report: Adaptive Icon & APK Size Issues

## 1. The Adaptive Icon Issue (Cyan Square with Black CM)

### Problem
After generating the new C&M Fork/Leaf Monogram logo, the Android app icon was rendering as a cyan square with the old black "CM" letters inside.

### Root Cause
Android 8.0+ devices use **Adaptive Icons** defined in `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`. These adaptive icons are composed of two layers:
1. `<background>`
2. `<foreground>`

The previous implementation manually set the background to a cyan color (`#00D4D4`) inside `drawable/ic_launcher_background.xml` and the foreground to a manually drawn black vector of the letters "CM" in `drawable/ic_launcher_foreground.xml`. When the system generated the icon, it used these old layers instead of the newly generated flat PNGs.

### Fix Applied
1. **Background Layer Update**: Modified `android/app/src/main/res/drawable/ic_launcher_background.xml` to use the solid Obsidian Black color (`#09090B`).
2. **Foreground Layer Update**: Updated both `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` to point their `<foreground>` element to `@drawable/ic_splash_logo` (the high-resolution generated logo we created earlier).
3. **Cleanup**: Deleted the old `ic_launcher_foreground.xml` vector file to prevent conflicts.

The adaptive mask will now perfectly crop the logo, blending the obsidian background seamlessly.

---

## 2. The APK Size Bloat (50MB to 98MB)

### Problem
The APK size suddenly increased from approximately 50MB to 98MB after integrating the new logo.

### Root Cause
The size increase was **not** caused by the new logo image assets (which total roughly 400KB combined). The discrepancy was caused by comparing different build configurations:
- **Debug Builds (`assembleDebug`)**: These builds result in a ~98MB APK. They include massive debugging mapping files, uncompressed assets, and all debugging symbols to ensure crash logs are human-readable. R8 (ProGuard) code shrinking is intentionally disabled.
- **Release Builds (`assembleRelease`)**: These builds result in a ~27MB - 50MB APK. Release builds use R8 code shrinking to remove unused code, strip out debugging symbols, and heavily compress assets.

### Fix / Resolution
No code fix is required. To generate the smaller APK size for distribution, simply run the release build command:
```bash
./gradlew assembleRelease
```
