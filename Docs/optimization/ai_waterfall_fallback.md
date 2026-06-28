# AI Waterfall Fallback Architecture

## Overview
To provide a highly reliable, free, and fast food analysis experience, ChiefMunch utilizes an "AI Waterfall" strategy. Instead of relying on a single paid AI provider, the app gracefully falls back through multiple generous free-tier APIs, ensuring seamless operations even if one provider hits rate limits or goes offline.

## The Waterfall Sequence

### 1. Groq (Primary & Fastest)
- **Model:** `llama-3.2-11b-vision-preview`
- **Why:** Groq provides ultra-low latency inference using LPUs. It acts as the frontline parser for food images and text descriptions. 
- **Implementation:** Integrated locally on iOS (`GeminiService.swift`) and Android (`FoodAnalysisService.kt`). If the user configures their own Groq API key, the app makes an OpenAI-compatible direct call to Groq.

### 2. Cloudflare Workers AI Proxy (First Fallback)
- **Model:** `@cf/meta/llama-3.2-11b-vision-instruct`
- **Why:** Cloudflare provides generous free-tier edge inference that executes directly at the CDN layer. 
- **Implementation:** Handled by the `chiefmunch-email-worker`. A dedicated `/proxy-cloudflare-ai` endpoint takes base64 image requests and delegates them natively to Cloudflare's GPU network. If Groq hits a strict rate limit or throws a 400/429 error, the native app gracefully handles the exception and routes the payload to this Cloudflare proxy.
- **Note:** Cloudflare requires accepting their community license by sending a single "agree" prompt before edge models are unlocked.

### 3. Google Gemini (Last Resort)
- **Model:** `gemini-2.5-flash`
- **Why:** Google provides excellent image extraction but imposes IP-based or project-based quotas that may throttle without a card on file.
- **Implementation:** If both Groq and Cloudflare proxies fail, the app sends a request to the `/proxy` endpoint on the Cloudflare worker, which forwards the request to Google's API using the application's secure default `GEMINI_API_KEY` stored as a Cloudflare Secret. (Users can also opt to set their own Gemini key locally to bypass this proxy.)

## Advantages
- **Cost Efficiency:** By exhausting the free limits of Groq and Cloudflare *before* hitting Gemini, server operating costs remain virtually zero for up to 10k users.
- **Zero-Downtime Reliability:** If any single AI API goes down, the client transparently routes the request to the next available tier without displaying an error to the user.
- **Secure Key Management:** Sensitive proxy fallback keys are stored strictly within the Cloudflare environment (`env.GEMINI_API_KEY`), never exposed to the native clients.

## Native Implementation Summary
- **Android:** `FoodAnalysisService.kt` orchestrates the waterfall via `USE_ADVANCED_AI_WATERFALL`. `SettingsScreen.kt` maps navigation directly to specific API key inputs (`settings_apikey?provider=GROQ`).
- **iOS:** `GeminiService.swift` performs identical asynchronous fallback handling using Swift concurrency. `SettingsView.swift` opens specific provider key-entry sheets.
