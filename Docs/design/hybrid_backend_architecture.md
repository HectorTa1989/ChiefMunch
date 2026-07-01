# Hybrid Backend Architecture

The application has transitioned to a **true, highly resilient Hybrid proxy** backend, supporting key rotation and automatic failover/waterfalling across multiple Gemini API keys. 

Here is a breakdown of the architecture and how to use it:

### 1. Architecture Changes
* **Automatic Comma-Separated Key Extraction**: The Cloudflare Worker retrieves the `GEMINI_API_KEY` environment variable and automatically splits it by commas, allowing the system to load multiple API keys.
* **Failover & Waterfalling Loop (`fetchGeminiWithFallback`)**:
  - Whenever the mobile app sends an image/request to `/proxy/` (or a receipt email is parsed), the Worker tries the first key in the list.
  - If a key fails with **429 (Too Many Requests / Rate Limit Exceeded)** or any **5xx Server Error**, the Worker catches the error and immediately tries the next key in your pool.
  - Client-side validation errors (like 400 Bad Request) are returned immediately to prevent wasting other keys on incorrect payloads.
* **Query Parameter & Method Preservation**: The proxy preserves any additional query strings or options sent by the mobile app client while dynamically appending the rotating key to the Google Generative AI API URL.

### 2. How to Set Up Several Gemini Keys
To configure the Worker with multiple keys, set the `GEMINI_API_KEY` secret on the Cloudflare dashboard, or via the Wrangler CLI. 

Run this command inside the `chiefmunch-email-worker` directory:
```bash
npx wrangler secret put GEMINI_API_KEY
```

When prompted for the secret value, enter your keys as a single **comma-separated string**:
```text
AIzaSyDzuFho..., AIzaSyA7uXz..., AIzaSyQp8Ym...
```

The Worker will automatically detect the multiple keys, load balance between them, and waterfall through them to ensure users never experience rate limit errors.
