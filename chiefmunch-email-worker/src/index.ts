export interface Env {
  CHIEF_MUNCH_KV: KVNamespace;
  GEMINI_API_KEY: string;
  AI: any;
}

interface ForwardableEmailMessage {
  readonly from: string;
  readonly to: string;
  readonly headers: Headers;
  readonly raw: ReadableStream<Uint8Array>;
  readonly rawSize: number;
  forward(to: string, headers?: Headers): Promise<void>;
  setReject(reason: string): void;
}

function getGeminiApiKeys(env: Env): string[] {
  const keysStr = env.GEMINI_API_KEY || "";
  if (!keysStr) return [];
  return keysStr.split(",").map(k => k.trim()).filter(k => k.length > 0);
}

async function fetchGeminiWithFallback(
  targetPath: string,
  options: {
    method: string;
    headers: Headers;
    body: any;
  },
  env: Env,
  originalUrlSearchParams?: URLSearchParams
): Promise<Response> {
  const keys = getGeminiApiKeys(env);
  if (keys.length === 0) {
    return new Response("Proxy error: No GEMINI_API_KEY set in Worker environment", { status: 500 });
  }

  let lastError: Error | null = null;
  let lastResponse: Response | null = null;

  for (let i = 0; i < keys.length; i++) {
    const key = keys[i];
    const targetUrl = new URL(`https://generativelanguage.googleapis.com/v1beta/${targetPath}`);
    if (originalUrlSearchParams) {
      for (const [name, val] of originalUrlSearchParams.entries()) {
        if (name !== "key") {
          targetUrl.searchParams.set(name, val);
        }
      }
    }
    targetUrl.searchParams.set("key", key);

    const fetchOptions: RequestInit = {
      method: options.method,
      headers: options.headers
    };
    if (options.method !== "GET" && options.method !== "HEAD" && options.body !== null) {
      fetchOptions.body = options.body;
    }

    try {
      console.log(`Trying Gemini key ${i + 1}/${keys.length} for path: ${targetPath}`);
      const res = await fetch(targetUrl.toString(), fetchOptions);
      
      // If we get 429 (rate limit) or 5xx, try the next key
      if (res.status === 429 || res.status >= 500) {
        console.warn(`Gemini key ${i + 1} failed with status ${res.status}. Trying next key...`);
        lastResponse = res;
        continue;
      }
      return res;
    } catch (e: any) {
      console.error(`Fetch failed for Gemini key ${i + 1}: ${e.message}`);
      lastError = e;
    }
  }

  if (lastResponse) {
    return lastResponse;
  }
  return new Response(`Proxy request failed: ${lastError?.message || "All keys exhausted"}`, { status: 502 });
}

export default {
  // ── 1. Email Handler (Processes forwarded receipts) ─────────────────
  async email(message: ForwardableEmailMessage, env: Env, ctx: ExecutionContext): Promise<void> {
    const recipient = message.to;
    
    // Extract token from target email address: log+<syncToken>@chiefmunch.com (or similar)
    const match = recipient.match(/log\+([a-zA-Z0-9\-]+)@/);
    if (!match) {
      console.error(`Invalid recipient format: ${recipient}`);
      return;
    }
    const token = match[1];

    try {
      // Read raw email body stream
      const rawBytes = await new Response(message.raw).arrayBuffer();
      const decoder = new TextDecoder("utf-8");
      let rawText = decoder.decode(rawBytes);

      // Truncate to first 40KB if too large, to stay safe with API limits
      if (rawText.length > 40000) {
        rawText = rawText.substring(0, 40000) + "\n... [TRUNCATED]";
      }

      // Gemini prompt to parse receipt
      const systemInstruction = "You are a professional receipt-parsing assistant. Extract all food items, meals, or restaurant orders purchased.";
      const promptText = `
Analyze the following email receipt content.
For each food item or meal, extract:
- Name (clear and concise name of the food)
- Calories (best estimate for the portion size)
- Protein (in grams)
- Carbs (in grams)
- Fat (in grams)
- Emoji (most appropriate food emoji)
- Sugar (in grams, estimate if not detailed)
- Fiber (in grams, estimate if not detailed)
- Sodium (in mg, estimate if not detailed)
- Serving size (estimate portion weight in grams)

Return a JSON array of items conforming to the following schema:
[
  {
    "name": "Spicy Chicken Bowl",
    "calories": 620,
    "protein": 38.0,
    "carbs": 65.0,
    "fat": 18.0,
    "emoji": "🥣",
    "sugar": 6.0,
    "fiber": 8.0,
    "sodium": 1120.0,
    "servingSizeGrams": 420.0
  }
]

Do NOT include any markdown formatting, explanations, or backticks. Return ONLY the valid JSON array.
If no food items are found in the receipt, return an empty array [].

Raw Receipt Content:
${rawText}
      `;

      const promptBody = JSON.stringify({
        contents: [{ parts: [{ text: promptText }] }],
        systemInstruction: { parts: [{ text: systemInstruction }] },
        generationConfig: {
          responseMimeType: "application/json"
        }
      });

      const response = await fetchGeminiWithFallback(
        "models/gemini-2.5-flash:generateContent",
        {
          method: "POST",
          headers: new Headers({ "Content-Type": "application/json" }),
          body: promptBody
        },
        env
      );

      if (!response.ok) {
        const errText = await response.text();
        console.error(`Gemini API failed (${response.status}): ${errText}`);
        return;
      }

      const responseData: any = await response.json();
      const rawJson = responseData.candidates?.[0]?.content?.parts?.[0]?.text;
      if (!rawJson) {
        console.error("No text returned in Gemini response.");
        return;
      }

      // Validate and save to KV
      let parsedItems = JSON.parse(rawJson.trim());
      if (!Array.isArray(parsedItems)) {
        parsedItems = [parsedItems];
      }

      if (parsedItems.length > 0) {
        const kvKey = `pending_${token}`;
        
        // Fetch existing pending items
        const existingStr = await env.CHIEF_MUNCH_KV.get(kvKey);
        let itemsList = [];
        if (existingStr) {
          try {
            itemsList = JSON.parse(existingStr);
          } catch (e) {}
        }

        // Add timestamps to newly ingested items
        const nowMs = Date.now();
        const mappedItems = parsedItems.map((item: any) => ({
          ...item,
          timestampMs: nowMs
        }));

        itemsList.push(...mappedItems);

        // Store back in KV (expiration set to 7 days)
        await env.CHIEF_MUNCH_KV.put(kvKey, JSON.stringify(itemsList), { expirationTtl: 86400 * 7 });
        console.log(`Successfully ingested ${mappedItems.length} items for token: ${token}`);
      }
    } catch (e: any) {
      console.error(`Error processing email: ${e.message}`);
    }
  },

  // ── 2. HTTP Handler (Serves fetch requests from mobile app) ──────────
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);
    
    const corsHeaders = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, Authorization",
    };

    if (request.method === "OPTIONS") {
      return new Response(null, { headers: corsHeaders });
    }

    // Proxy Gemini API calls securely using server-side environment key
    if (url.pathname.startsWith("/proxy/")) {
      const targetPath = url.pathname.substring("/proxy/".length);
      const method = request.method;
      const headers = new Headers(request.headers);
      headers.delete("Host");
      
      let body: any = null;
      if (method !== "GET" && method !== "HEAD") {
        body = await request.arrayBuffer();
      }
      
      try {
        const geminiResponse = await fetchGeminiWithFallback(
          targetPath,
          {
            method,
            headers,
            body
          },
          env,
          url.searchParams
        );
        
        const responseHeaders = new Headers(geminiResponse.headers);
        for (const [key, val] of Object.entries(corsHeaders)) {
          responseHeaders.set(key, val);
        }
        
        return new Response(geminiResponse.body, {
          status: geminiResponse.status,
          statusText: geminiResponse.statusText,
          headers: responseHeaders
        });
      } catch (e: any) {
        return new Response(`Proxy request failed: ${e.message}`, { 
          status: 502, 
          headers: corsHeaders 
        });
      }
    }

    if (url.pathname === "/proxy-cloudflare-ai" && request.method === "POST") {
      try {
        const body: any = await request.json();
        const { prompt, messages, imageBase64 } = body;
        
        let aiInput: any = {};
        if (messages) {
          aiInput.messages = messages;
        } else if (prompt) {
          aiInput.messages = [
            {
              role: "system",
              content: "You are a professional nutritionist. Analyze the user's food/meal request. You must output ONLY a valid JSON object matching the requested schema. Do not wrap in markdown code blocks (no ```json), do not include any introductions or conversational text. Output raw JSON only."
            },
            {
              role: "user",
              content: prompt
            }
          ];
        } else {
          return new Response("Missing prompt or messages", { status: 400, headers: corsHeaders });
        }

        if (imageBase64) {
          // convert base64 to byte array
          const binaryString = atob(imageBase64);
          const bytes = new Uint8Array(binaryString.length);
          for (let i = 0; i < binaryString.length; i++) {
              bytes[i] = binaryString.charCodeAt(i);
          }
          aiInput.image = [...bytes];
        }

        aiInput.response_format = {
          type: "json_object"
        };

        const response = await env.AI.run("@cf/meta/llama-3.2-11b-vision-instruct", aiInput);

        return new Response(JSON.stringify(response), {
          headers: { ...corsHeaders, "Content-Type": "application/json" }
        });
      } catch (e: any) {
        return new Response(`Cloudflare AI proxy failed: ${e.message}`, { 
          status: 500, 
          headers: corsHeaders 
        });
      }
    }

    if (url.pathname === "/fetch") {
      const token = url.searchParams.get("token");
      if (!token) {
        return new Response("Missing token parameter", { status: 400, headers: corsHeaders });
      }

      const kvKey = `pending_${token}`;
      const itemsStr = await env.CHIEF_MUNCH_KV.get(kvKey);
      
      if (!itemsStr) {
        return new Response(JSON.stringify([]), {
          headers: { ...corsHeaders, "Content-Type": "application/json" }
        });
      }

      // Clear the queue after successful retrieval
      await env.CHIEF_MUNCH_KV.delete(kvKey);

      return new Response(itemsStr, {
        headers: { ...corsHeaders, "Content-Type": "application/json" }
      });
    }

    return new Response("Not Found", { status: 404, headers: corsHeaders });
  }
};
