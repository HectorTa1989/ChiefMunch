# ChiefMunch Features Roadmap & Gap Analysis

## 1. What ChiefMunch Does Exceptionally Well (Current Strengths)
* **Context-Aware AI Coach**: Unlike generic chatbot helpers, the coach reads the user's target calorie goal, foods eaten today, recent weight trends, and active steps/sleep from device sensors to offer hyper-targeted advice.
* **Portion Depth Estimation**: By combining plate reference object scaling with Gemini Vision, ChiefMunch estimates physical volume—solving a massive pain point in visual calorie tracking.
* **Bring Your Own Key (BYOK) Model**: Providing a clean onboarding screen to input a personal API key is a huge attraction for tech-savvy users who want premium AI tracking without subscription lock-ins.
* **Premium Design System**: The dynamic look/appearance mode selector operates instantly across both native platforms, offering a premium and personalized feel.

## 2. Gaps to Close for "Absolute Perfection"

### 🟢 Complete the Health Data Loop (Bi-Directional Sync)
* **Current State**: We **read** sleep, steps, and active calories from HealthKit/Health Connect.
* **The Gap**: We don't write logged food (macro summaries) or water intake back to HealthKit/Health Connect. A bi-directional sync (writing nutrition data to Apple Health / Google Health Connect) is a standard requirement for power users.

### 🟢 Offline Support & Sync Queue
* **Current State**: Visual/Voice AI logging requires an active internet connection. If the user has a spotty cellular connection at a restaurant, the request fails.
* **The Gap**: We should implement local queuing. If a network request fails, cache the food photo/voice memo locally and sync it automatically once an internet connection is restored.

### 🟢 AI Nutrition Label Scanning (OCR)
* **Current State**: We have a barcode scanner (Open Food Facts) and a meal photo scanner.
* **The Gap**: When a barcode is missing from the Open Food Facts database, users hate typing in macros manually. Adding a dedicated **Nutrition Label Scanner** (taking a photo of the grid on the back of a box and parsing protein, fat, carbs, and calories via Gemini OCR) would make logging foolproof.

### 🟢 Smart Recipe Parsing
* **Current State**: Logging is focused on individual foods or simple search queries.
* **The Gap**: Users often cook meals with multiple ingredients or want to import a recipe from a website URL. Adding a feature where users can paste a recipe URL or a block of text, and having the AI break it down into standard ingredients and calculate servings, is highly valued.

### 🟢 Proactive Engagement (Push Notifications)
* **Current State**: The app is pull-only; the user has to open it to log.
* **The Gap**: Schedule local notification triggers (e.g., *"Did you forget to log lunch? 🥗"* or a morning message from the AI Coach: *"You slept 6 hours last night. Try starting today with a high-protein breakfast to keep your energy steady! 🍳"*).
