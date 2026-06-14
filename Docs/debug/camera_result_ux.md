# Premium Food Result UX Implementation

## Overview
Replaced the basic `AlertDialog` shown after the AI Photo Scanner analyzes a food image with a premium, full-screen bottom-sheet style result card. This aligns with the UX patterns of top apps in the calorie-tracking niche like MyFitnessPal, Lose It!, and Cronometer.

## Key Features

1.  **Hero Section**:
    *   Giant food emoji as the primary visual.
    *   Bold, centered food name.
    *   A pill badge showing the serving size in grams (if available from the AI).
2.  **Calorie Highlight**:
    *   Massive (72sp) calorie number as the primary statistic, clearly separated from secondary details.
3.  **Quantity Stepper**:
    *   Allows the user to adjust the number of servings in 0.5 increments using standard `−` and `+` buttons.
    *   All displayed macros, calories, and secondary nutrients scale dynamically based on the selected quantity.
4.  **Animated Macro Bars**:
    *   Visual representation of Protein, Carbs, and Fat.
    *   Calculates the relative percentage based on caloric contribution (Protein: 4 kcal/g, Carbs: 4 kcal/g, Fat: 9 kcal/g).
    *   Bars animate their width on load using `animateFloatAsState` for a polished feel.
5.  **Secondary Nutrients Grid**:
    *   Displays Sugar, Fiber, and Sodium in a clean horizontal layout of "pill chips".
    *   Conditionally renders only if the AI analysis actually provided those specific data points.
6.  **Meal Type Picker**:
    *   A row of chips allowing the user to quickly select the meal type (Breakfast, Lunch, Dinner, Snacks, Other).
    *   Defaults intelligently based on the current time of day.
7.  **Sticky Call-to-Action (CTA) Buttons**:
    *   Anchored to the bottom of the screen with a gradient fade.
    *   A prominent primary "Log to [Meal Type]" button.
    *   A secondary "Retake Photo" outlined button.

## Implementation Details
*   **Target File**: `android/app/src/main/java/com/hectorta/chiefmunch/ui/camera/CameraScreen.kt`
*   **Replaced**: `AnalysisResultDialog` (which was a standard Material 3 `AlertDialog`).
*   **New Component**: `FoodResultSheet` (a full-screen `Box` utilizing a `LazyColumn` for scrollable content, ensuring it fits perfectly on small screens while keeping CTAs sticky at the bottom).
*   **Data Scaling**: Before saving to the `FoodRepository`, the `FoodEntry` is copied with its nutritional values multiplied by the selected `quantity`.
