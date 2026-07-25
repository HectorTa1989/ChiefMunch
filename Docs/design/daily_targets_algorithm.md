# Nutrition Target Algorithm

ChiefMunch uses a dynamic algorithmic approach to calculate each user's Basal Metabolic Rate (BMR), Total Daily Energy Expenditure (TDEE), target daily calories, and macro allocations.

This document outlines the mathematical models driving the personalized "Your plan is ready" screen.

## 1. Basal Metabolic Rate (BMR)

We utilize two industry-standard equations to calculate BMR depending on the data the user provides.

### Standard (Mifflin-St Jeor Equation)
Used when the user's body fat percentage is unknown.
- **Base calculation:** `(10 × weightKg) + (6.25 × heightCm) - (5 × age) - 161`
- **Male adjustment:** Add `+ 166` to the base calculation.

### With Body Fat (Katch-McArdle Equation)
Used if the user has provided their body fat percentage (as this factors out fat mass from lean body mass for higher accuracy).
- **Calculation:** `370 + 21.6 × (1 - BodyFatPercentage) × weightKg`

## 2. Total Daily Energy Expenditure (TDEE)

The TDEE represents the number of calories burned in a day, adjusting for the user's physical activity.

- **Calculation:** `TDEE = BMR × Activity Multiplier`

### Activity Multipliers:
- **Sedentary** (mostly seated, little exercise): `1.2`
- **Lightly Active** (some walking or light movement): `1.375`
- **Active / Moderate** (regular workouts or physical tasks): `1.55`
- **Very Active** (intense exercise or very physical job): `1.725`

## 3. Target Daily Calories

The TDEE is then modified based on the user's selected weight goal to establish their daily calorie budget.

- **Lose Weight:** `TDEE - 550 kcal` (Calculated for a standard deficit; clamped at a minimum floor of 1200 kcal).
- **Gain Weight:** `TDEE + 275 kcal` (Calculated for a standard surplus).
- **Maintain:** `TDEE` (No adjustment).

## 4. Macronutrient Allocation

Once the target daily calorie budget is established, calories are split into Protein, Fat, and Carbohydrate targets.

- **Protein:** Calculated at a baseline of 1.8 grams per kilogram of body weight to support muscle maintenance and growth.
  - `Protein (g) = weightKg × 1.8`
- **Fat:** Allocated 25% of the total target calorie budget (divided by 9 kcal per gram of fat).
  - `Fat (g) = (Target Calories × 0.25) / 9`
- **Carbohydrates:** Takes up the remaining calorie budget after Protein and Fat have been allocated (divided by 4 kcal per gram of carbs, clamped at a minimum of 50g).
  - `Carbs (g) = (Target Calories - (Protein × 4) - (Fat × 9)) / 4`

---

*Note: These core formulas mirror standard nutritional guidelines and are implemented across both the Android (Kotlin) and iOS (Swift) clients natively.*
