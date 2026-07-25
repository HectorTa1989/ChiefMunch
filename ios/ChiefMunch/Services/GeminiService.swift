// GeminiService.swift
// ChiefMunch — Multi-provider AI client
// Ported from fud-ai GeminiService (MIT). Only app/type names changed.

import Foundation
import UIKit

// ─────────────────────────────────────────────────────────────
// MARK: - FoodAnalysis result
// ─────────────────────────────────────────────────────────────

struct FoodAnalysis: Codable, Identifiable {
    var id: UUID = UUID()
    let name: String
    let calories: Int
    let protein: Double
    let carbs: Double
    let fat: Double
    let emoji: String?
    let sugar: Double?
    let fiber: Double?
    let sodium: Double?
    let servingSizeGrams: Double?
    let confidence: Double?

    // Not serialised — set after capture
    var capturedImage: UIImage? = nil
    var widthCm: Double? = nil
    var heightCm: Double? = nil

    private enum CodingKeys: String, CodingKey {
        case name, calories, protein, carbs, fat, emoji, sugar, fiber, sodium, confidence
        case servingSizeGrams = "serving_size_grams"
    }
}

enum AnalysisError: LocalizedError {
    case noAPIKey
    case noContent
    case parseError(String)
    case httpError(Int, String)
    case networkError(Error)

    var errorDescription: String? {
        switch self {
        case .noAPIKey:             return "No API key set. Go to Settings → AI Provider to add one."
        case .noContent:            return "The AI returned an empty response."
        case .parseError(let msg):  return "Couldn't parse AI response: \(msg)"
        case .httpError(let c, let m): return "AI request failed (\(c)): \(m)"
        case .networkError(let e):  return e.localizedDescription
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - GeminiService (static — all methods are static)
// ─────────────────────────────────────────────────────────────

struct GeminiService {

    // MARK: Shared singleton for ChatStore
    static let shared = GeminiServiceInstance()

    // ── Food analysis ─────────────────────────────────────────

    static func analyzeFood(
        image: UIImage,
        widthCm: Double? = nil,
        heightCm: Double? = nil,
        onProgress: @escaping (String) -> Void = { _ in }
    ) async throws -> [FoodAnalysis] {
        onProgress("Analyzing image...")
        // Resize to max 800px before encoding to aggressively cut upload payload
        let resizedImage = image.resizedToMaxDimension(800)
        let imageData = resizedImage.jpegData(compressionQuality: 0.65)

        // ── Phase 1: Identify foods AND prepare the base prompt concurrently ──
        // identifyImageFoods is a lightweight AI call; while it runs we also
        // start building the dimension hint so nothing waits unnecessarily.
        async let identifiedFoodsFuture = RAGService.identifyImageFoods(image: image)
        let identifiedFoods = await identifiedFoodsFuture

        // ── Phase 2: USDA database lookups run in parallel across food terms ──
        onProgress("Querying databases...")
        let ragContext: String
        if !identifiedFoods.isEmpty {
            // Use identified food names directly as search terms — no extra AI call needed
            ragContext = await RAGService.performRagFast(terms: identifiedFoods)
        } else {
            ragContext = ""
        }

        // ── Phase 3: Final Gemini macro analysis ─────────────────────────────
        var prompt = foodAnalysisPrompt
        if let w = widthCm, let h = heightCm {
            prompt += String(format: "\n\nBased on reference object calibration, the main food item has approximate physical dimensions of: %.1f cm (width/longest side) x %.1f cm (height/shortest side). Use these dimensions to calibrate the volume, portion weight (in grams), and macro count of the food shown.", w, h)
        }
        prompt += ragContext

        onProgress("Estimating macros...")
        let raw = try await callAI(prompt: prompt, imageDataList: imageData.map { [$0] } ?? [])
        return try parseAnalysis(raw)
    }

    static func analyzeFood(
        text description: String,
        onProgress: @escaping (String) -> Void = { _ in }
    ) async throws -> [FoodAnalysis] {
        onProgress("Querying databases...")
        let ragContext = await RAGService.performRag(description: description)
        let prompt = textAnalysisPrompt(description) + ragContext
        
        onProgress("Estimating macros...")
        let raw = try await callAI(prompt: prompt, imageDataList: [])
        return try parseAnalysis(raw)
    }

    // Feature 6: Batch recipe splitter — returns macros per 1/[portions] of the batch.
    static func analyzeRecipe(ingredients: String, portions: Int) async throws -> [FoodAnalysis] {
        let prompt = recipeSplitPrompt(ingredients, portions: max(1, portions))
        let raw = try await callAI(prompt: prompt, imageDataList: [])
        return try parseAnalysis(raw)
    }

    // Feature 2: Re-analyse a food image with restaurant context for higher accuracy.
    static func analyzeImageWithContext(image: UIImage, restaurantName: String) async throws -> [FoodAnalysis] {
        let prompt = foodAnalysisPrompt + "\n\n" + restaurantContextPrompt(restaurantName)
        let resizedImage = image.resizedToMaxDimension(800)
        let imageData = resizedImage.jpegData(compressionQuality: 0.7)
        let raw = try await callAI(prompt: prompt, imageDataList: imageData.map { [$0] } ?? [])
        return try parseAnalysis(raw)
    }

    // Feature 3: Scan a nutrition label via OCR and parse nutrients.
    static func analyzeNutritionLabel(
        image: UIImage,
        onProgress: @escaping (String) -> Void = { _ in }
    ) async throws -> FoodAnalysis {
        onProgress("Estimating nutrients...")
        let resizedImage = image.resizedToMaxDimension(800)
        let imageData = resizedImage.jpegData(compressionQuality: 0.65)
        let raw = try await callAI(prompt: nutritionLabelScanPrompt, imageDataList: imageData.map { [$0] } ?? [])
        let items = try parseAnalysis(raw)
        guard let first = items.first else {
            throw AnalysisError.parseError("Could not parse nutrition label results")
        }
        return first
    }

    // ── AI routing ────────────────────────────────────────────

    static let useAdvancedAIWaterfall = true

    private static func callCloudflareProxy(prompt: String, imageDataList: [Data]) async throws -> String {
        guard let url = URL(string: "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy-cloudflare-ai") else { throw AnalysisError.noContent }
        guard let firstImageData = imageDataList.first else { throw AnalysisError.noContent }
        
        let body: [String: Any] = [
            "prompt": prompt,
            "imageBase64": firstImageData.base64EncodedString()
        ]
        
        let data = try await postJSON(url: url, body: body, headers: [:])
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        guard let text = json?["response"] as? String else {
            throw AnalysisError.parseError("Invalid Cloudflare AI response")
        }
        return text
    }

    private static func callAI(prompt: String, imageDataList: [Data]) async throws -> String {
        if useAdvancedAIWaterfall {
            // 1. Try Groq
            if let groqKey = AIProviderSettings.apiKey(for: .groq) {
                print("Waterfall: Attempting Groq")
                do {
                    let raw = try await callOpenAICompatible(
                        baseURL: "https://api.groq.com/openai/v1",
                        model: "llama-3.2-11b-vision-preview",
                        apiKey: groqKey,
                        provider: .groq,
                        prompt: prompt,
                        imageDataList: imageDataList
                    )
                    if isResponseValid(prompt: prompt, raw: raw) {
                        print("Waterfall: Groq succeeded with valid response")
                        return raw
                    } else {
                        print("Waterfall: Groq returned invalid response")
                        throw AnalysisError.parseError("Groq output failed validation")
                    }
                } catch {
                    print("Waterfall: Groq failed (\(error)). Falling back...")
                }
            }
            
            // 2. Try Cloudflare Proxy
            print("Waterfall: Attempting Cloudflare proxy")
            do {
                let raw = try await callCloudflareProxy(prompt: prompt, imageDataList: imageDataList)
                if isResponseValid(prompt: prompt, raw: raw) {
                    print("Waterfall: Cloudflare proxy succeeded with valid response")
                    return raw
                } else {
                    print("Waterfall: Cloudflare proxy returned invalid response")
                    throw AnalysisError.parseError("Cloudflare proxy output failed validation")
                }
            } catch {
                print("Waterfall: Cloudflare proxy failed (\(error)). Falling back to Gemini...")
            }
            
            // 3. Try Gemini
            print("Waterfall: Attempting Gemini")
            let geminiKey = AIProviderSettings.apiKey(for: .gemini)
            let geminiURL = (geminiKey != nil) ? AIProvider.gemini.baseURL : "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy"
            return try await callGemini(
                baseURL: geminiURL,
                model: "gemini-2.5-flash",
                apiKey: geminiKey,
                prompt: prompt,
                imageDataList: imageDataList
            )
        }

        let provider = AIProviderSettings.currentProvider
        let model    = AIProviderSettings.currentModel
        let apiKey   = AIProviderSettings.currentAPIKey
        let baseURL  = AIProviderSettings.currentBaseURL

        return try await dispatch(
            provider: provider, model: model,
            baseURL: baseURL, apiKey: apiKey,
            prompt: prompt, imageDataList: imageDataList
        )
    }

    static func dispatch(
        provider: AIProvider, model: String,
        baseURL: String, apiKey: String?,
        prompt: String, imageDataList: [Data]
    ) async throws -> String {
        switch provider {
        case .gemini:
            return try await callGemini(baseURL: baseURL, model: model, apiKey: apiKey, prompt: prompt, imageDataList: imageDataList)
        case .anthropic:
            guard let key = apiKey else { throw AnalysisError.noAPIKey }
            return try await callAnthropic(baseURL: baseURL, model: model, apiKey: key, prompt: prompt, imageDataList: imageDataList)
        default:
            return try await callOpenAICompatible(baseURL: baseURL, model: model, apiKey: apiKey, provider: provider, prompt: prompt, imageDataList: imageDataList)
        }
    }

    // ── Gemini ─────────────────────────────────────────────────

    private static func callGemini(
        baseURL: String, model: String, apiKey: String?,
        prompt: String, imageDataList: [Data]
    ) async throws -> String {
        var urlString = "\(baseURL)/models/\(model):generateContent"
        if let key = apiKey { urlString += "?key=\(key)" }
        guard let url = URL(string: urlString) else { throw AnalysisError.noContent }

        var parts: [[String: Any]] = [["text": prompt]]
        for data in imageDataList {
            parts.append(["inline_data": ["mime_type": "image/jpeg", "data": data.base64EncodedString()]])
        }

        // NOTE: Do NOT include responseMimeType="application/json" for multimodal image requests.
        // Gemini rejects it for vision inputs — the prompt itself instructs JSON-only output.
        let body: [String: Any] = [
            "contents": [["parts": parts]],
            "generationConfig": [
                "temperature": 0.1,
                // Increased to handle multi-food analysis + RAG context without truncation
                "maxOutputTokens": 4096
            ]
        ]

        let rawData = try await postJSON(url: url, body: body, headers: [:])
        let json = try JSONSerialization.jsonObject(with: rawData) as? [String: Any]

        // Surface Gemini API-level errors (e.g. invalid key, quota exceeded)
        if let error = json?["error"] as? [String: Any],
           let message = error["message"] as? String {
            let code = error["code"] as? Int ?? 0
            throw AnalysisError.httpError(code, message)
        }

        guard let text = (((json?["candidates"] as? [[String: Any]])?.first?["content"] as? [String: Any])?["parts"] as? [[String: Any]])?.first?["text"] as? String
        else { throw AnalysisError.noContent }
        return text
    }

    // ── OpenAI-compatible ──────────────────────────────────────

    private static func callOpenAICompatible(
        baseURL: String, model: String, apiKey: String?,
        provider: AIProvider, prompt: String, imageDataList: [Data]
    ) async throws -> String {
        guard let url = URL(string: "\(baseURL)/chat/completions") else { throw AnalysisError.noContent }

        var contentParts: [[String: Any]] = [["type": "text", "text": prompt]]
        for data in imageDataList {
            contentParts.append(["type": "image_url",
                                  "image_url": ["url": "data:image/jpeg;base64,\(data.base64EncodedString())"]])
        }

        let body: [String: Any] = [
            "model": model,
            "messages": [["role": "user", "content": contentParts]],
            "max_tokens": 4096,
            "temperature": 0.1
        ]

        var headers: [String: String] = [:]
        if let key = apiKey { headers["Authorization"] = "Bearer \(key)" }
        let data = try await postJSON(url: url, body: body, headers: headers)
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        guard let text = ((json?["choices"] as? [[String: Any]])?.first?["message"] as? [String: Any])?["content"] as? String
        else { throw AnalysisError.noContent }
        return text
    }

    // ── Anthropic ─────────────────────────────────────────────

    private static func callAnthropic(
        baseURL: String, model: String, apiKey: String,
        prompt: String, imageDataList: [Data]
    ) async throws -> String {
        guard let url = URL(string: "\(baseURL)/messages") else { throw AnalysisError.noContent }

        var content: [[String: Any]] = []
        for data in imageDataList {
            content.append(["type": "image", "source": [
                "type": "base64", "media_type": "image/jpeg", "data": data.base64EncodedString()
            ]])
        }
        content.append(["type": "text", "text": prompt])

        let body: [String: Any] = [
            "model": model, "max_tokens": 1024,
            "messages": [["role": "user", "content": content]]
        ]

        let headers = ["x-api-key": apiKey, "anthropic-version": "2023-06-01"]
        let data = try await postJSON(url: url, body: body, headers: headers)
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        guard let text = ((json?["content"] as? [[String: Any]])?.first)?["text"] as? String
        else { throw AnalysisError.noContent }
        return text
    }

    // ── HTTP helper ───────────────────────────────────────────

    private static func postJSON(url: URL, body: [String: Any], headers: [String: String]) async throws -> Data {
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        request.httpBody = try JSONSerialization.data(withJSONObject: body)

        let maxRetries = 3
        var attempt = 0
        var lastError: Error?

        while attempt <= maxRetries {
            do {
                let (data, response) = try await URLSession.shared.data(for: request)
                if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
                    if http.statusCode == 503 || http.statusCode == 429 || http.statusCode >= 500 {
                        attempt += 1
                        if attempt <= maxRetries {
                            let delaySeconds = Double(attempt)
                            print("AI request failed with \(http.statusCode). Retrying in \(delaySeconds)s (attempt \(attempt)/\(maxRetries))")
                            try await Task.sleep(nanoseconds: UInt64(delaySeconds * 1_000_000_000))
                            continue
                        }
                    }
                    throw AnalysisError.httpError(http.statusCode, String(data: data, encoding: .utf8) ?? "")
                }
                return data
            } catch let e as AnalysisError {
                throw e
            } catch {
                attempt += 1
                if attempt <= maxRetries {
                    let delaySeconds = Double(attempt)
                    print("Network error. Retrying in \(delaySeconds)s (attempt \(attempt)/\(maxRetries))")
                    try await Task.sleep(nanoseconds: UInt64(delaySeconds * 1_000_000_000))
                    lastError = error
                    continue
                }
                throw AnalysisError.networkError(lastError ?? error)
            }
        }
        throw AnalysisError.networkError(lastError ?? URLError(.unknown))
    }

    // ── Parse ─────────────────────────────────────────────────

    struct FoodAnalysisResponse: Codable {
        let items: [FoodAnalysis]
    }

    static func parseAnalysis(_ raw: String) throws -> [FoodAnalysis] {
        var clean = raw
            .replacingOccurrences(of: "```json", with: "")
            .replacingOccurrences(of: "```", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: ",\\s*([}\\]])", with: "$1", options: .regularExpression)

        // Extract JSON object if there's surrounding text
        if let start = clean.range(of: "{"), let end = clean.range(of: "}", options: .backwards) {
            clean = String(clean[start.lowerBound...end.upperBound])
        }

        guard let data = clean.data(using: .utf8) else { throw AnalysisError.parseError("Cannot encode string") }
        do {
            let res = try JSONDecoder().decode(FoodAnalysisResponse.self, from: data)
            return res.items
        } catch {
            // Regex-based fallback parser for malformed or truncated JSON
            print("Standard JSON parsing failed, trying Swift regex fallback: \(error)")
            
            var list: [FoodAnalysis] = []
            
            // Find all { } blocks
            guard let regex = try? NSRegularExpression(pattern: "\\{[^}]*\\}", options: []) else {
                throw AnalysisError.parseError("Fallback regex init failed")
            }
            let nsString = clean as NSString
            let matches = regex.matches(in: clean, options: [], range: NSRange(location: 0, length: nsString.length))
            
            for match in matches {
                let block = nsString.substring(with: match.range)
                
                let helper = { (pattern: String) -> String? in
                    guard let blockRegex = try? NSRegularExpression(pattern: pattern, options: []) else { return nil }
                    let nsBlock = block as NSString
                    let results = blockRegex.matches(in: block, options: [], range: NSRange(location: 0, length: nsBlock.length))
                    guard let itemMatch = results.first, itemMatch.numberOfRanges > 1 else { return nil }
                    return nsBlock.substring(with: itemMatch.range(at: 1))
                }
                
                let name = helper("\"name\"\\s*:\\s*\"([^\"]*)\"")
                if name == nil || name?.lowercased() == "food item name" { continue }
                
                let calories = helper("\"calories\"\\s*:\\s*(\\d+)").flatMap(Int.init) ?? 0
                let protein = helper("\"protein\"\\s*:\\s*([\\d.]+)").flatMap(Double.init) ?? 0.0
                let carbs = helper("\"carbs\"\\s*:\\s*([\\d.]+)").flatMap(Double.init) ?? 0.0
                let fat = helper("\"fat\"\\s*:\\s*([\\d.]+)").flatMap(Double.init) ?? 0.0
                let emoji = helper("\"emoji\"\\s*:\\s*\"([^\"]*)\"")
                let sugar = helper("\"sugar\"\\s*:\\s*([\\d.]+)").flatMap(Double.init)
                let fiber = helper("\"fiber\"\\s*:\\s*([\\d.]+)").flatMap(Double.init)
                let sodium = helper("\"sodium\"\\s*:\\s*([\\d.]+)").flatMap(Double.init)
                let servingSizeGrams = helper("\"serving_size_grams\"\\s*:\\s*([\\d.]+)").flatMap(Double.init)
                let confidence = helper("\"confidence\"\\s*:\\s*([\\d.]+)").flatMap(Double.init)
                
                list.append(
                    FoodAnalysis(
                        name: name ?? "Unknown Food",
                        calories: calories,
                        protein: protein,
                        carbs: carbs,
                        fat: fat,
                        emoji: emoji,
                        sugar: sugar,
                        fiber: fiber,
                        sodium: sodium,
                        servingSizeGrams: servingSizeGrams,
                        confidence: confidence
                    )
                )
            }
            
            if !list.isEmpty {
                return list
            }
            
            throw AnalysisError.parseError("Could not parse any items from response: \(clean)")
        }
    }

    // ── Prompts ───────────────────────────────────────────────

    static let foodAnalysisPrompt = """
    Analyze this food image. If there are multiple distinct food items in the image, identify and estimate nutrients for each item separately.
    Return ONLY a JSON object with an "items" array (no markdown, no explanation):
    {
      "items": [
        {
          "name": "Food item name",
          "calories": 350,
          "protein": 25.0,
          "carbs": 40.0,
          "fat": 8.0,
          "emoji": "🍱",
          "sugar": 5.0,
          "fiber": 3.0,
          "sodium": 450.0,
          "serving_size_grams": 280.0,
          "confidence": 0.95
        }
      ]
    }
    Rules:
    - calories is an integer; all other numbers are doubles
    - confidence must be a double between 0.0 and 1.0 representing your estimate's confidence level based on image clarity and item identifiability
    - Estimate for the full visible portion of each item shown
    - emoji must be a single food-related emoji
    - Use null for fields you cannot estimate
    """

    static let nutritionLabelScanPrompt = """
    Analyze this nutrition label image. Extract the nutritional values per serving.
    Return ONLY a JSON object with an "items" array containing a single object (no markdown, no explanation):
    {
      "items": [
        {
          "name": "Product Name (or 'Nutrition Label Log' if unknown)",
          "calories": 250,
          "protein": 12.0,
          "carbs": 30.0,
          "fat": 8.0,
          "emoji": "🏷️",
          "sugar": 5.0,
          "fiber": 2.0,
          "sodium": 340.0,
          "serving_size_grams": 55.0,
          "confidence": 0.95
        }
      ]
    }
    Rules:
    - calories is an integer; all other numbers are doubles
    - Extract nutrients per serving size as printed on the label.
    - If a value is not visible or not found, return null.
    """

    static func textAnalysisPrompt(_ text: String) -> String {
        """
        The user described this food/meal: "\(text)"
        Identify and estimate nutrients for each distinct food item separately.
        Return ONLY a JSON object with an "items" array (no markdown, no explanation):
        {
          "items": [
            {
              "name": "Food item name",
              "calories": 350,
              "protein": 25.0,
              "carbs": 40.0,
              "fat": 8.0,
              "emoji": "🍱",
              "sugar": 5.0,
              "fiber": 3.0,
              "sodium": 450.0,
              "serving_size_grams": 280.0,
              "confidence": 0.95
            }
          ]
        }
        Rules:
        - confidence must be a double between 0.0 and 1.0 representing your estimate's confidence level based on details provided
        - Estimate for a typical single serving of each item. All macros in grams.
        """
    }

    // Feature 6: Recipe / Batch Cooking Splitter
    static func recipeSplitPrompt(_ ingredients: String, portions: Int) -> String {
        """
        The user batch-cooked a recipe and wants to know the macros for ONE portion.
        Ingredients for the ENTIRE batch: "\(ingredients)"
        Number of portions (servings) this batch makes: \(portions)

        Calculate the TOTAL macros for the whole batch first, then divide by \(portions) to get per-serving macros.
        Return ONLY a JSON object with a single portion wrapped in the "items" array (no markdown, no explanation):
        {
          "items": [
            {
              "name": "Recipe name (e.g. Homemade Chili)",
              "calories": 420,
              "protein": 35.0,
              "carbs": 42.0,
              "fat": 12.0,
              "emoji": "🍲",
              "sugar": 6.0,
              "fiber": 8.0,
              "sodium": 820.0,
              "serving_size_grams": 320.0,
              "confidence": 0.95
            }
          ]
        }
        All values are for 1/\(portions) of the entire batch.
        confidence must be a double between 0.0 and 1.0 representing confidence.
        """
    }

    // Feature 2: Location-Context Restaurant Refinement
    static func restaurantContextPrompt(_ restaurantName: String) -> String {
        """
        This food photo was taken at or ordered from: \(restaurantName)
        Using your knowledge of \(restaurantName)'s menu, refine the nutritional estimates for each item.
        Cross-reference visible food items with likely menu items at \(restaurantName).
        Return ONLY a refined JSON object with an "items" array (no markdown, no explanation):
        {
          "items": [
            {
              "name": "Specific menu item name at \(restaurantName)",
              "calories": 680,
              "protein": 38.0,
              "carbs": 72.0,
              "fat": 22.0,
              "emoji": "🌯",
              "sugar": 8.0,
              "fiber": 5.0,
              "sodium": 1240.0,
              "serving_size_grams": 450.0,
              "confidence": 0.95
            }
          ]
        }
        Prefer official nutritional data for \(restaurantName) when known.
        confidence must be a double between 0.0 and 1.0 representing confidence.
        """
    }

    private static func isResponseValid(prompt: String, raw: String) -> Bool {
        if prompt.contains("calories") {
            return isFoodAnalysisResponseValid(raw)
        } else {
            return isRagResponseValid(raw)
        }
    }

    private static func isFoodAnalysisResponseValid(_ raw: String) -> Bool {
        do {
            let parsed = try parseAnalysis(raw)
            if parsed.isEmpty { return false }
            let name = parsed[0].name.lowercased()
            if name == "unknown food" || name == "food item name" {
                return false
            }
            return true
        } catch {
            return false
        }
    }

    private static func isRagResponseValid(_ raw: String) -> Bool {
        var clean = raw
            .replacingOccurrences(of: "```json", with: "")
            .replacingOccurrences(of: "```", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if let start = clean.range(of: "["), let end = clean.range(of: "]", options: .backwards) {
            clean = String(clean[start.lowerBound...end.upperBound])
        }
        guard let data = clean.data(using: .utf8) else { return false }
        do {
            let array = try JSONDecoder().decode([String].self, from: data)
            return !array.isEmpty
        } catch {
            return false
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - GeminiServiceInstance (chat singleton)
// ─────────────────────────────────────────────────────────────

class GeminiServiceInstance {
    func chat(messages: [ChatMessage], systemPrompt: String) async throws -> ChatMessage {
        let provider = AIProviderSettings.currentProvider
        let model    = AIProviderSettings.currentModel
        let apiKey   = AIProviderSettings.currentAPIKey
        let baseURL  = AIProviderSettings.currentBaseURL

        let text: String
        do {
            switch provider {
            case .gemini:
                text = try await callGeminiChat(baseURL: baseURL, model: model, apiKey: apiKey, messages: messages, system: systemPrompt)
            case .anthropic:
                guard let key = apiKey else { throw AnalysisError.noAPIKey }
                text = try await callAnthropicChat(baseURL: baseURL, model: model, apiKey: key, messages: messages, system: systemPrompt)
            default:
                text = try await callOpenAIChat(baseURL: baseURL, model: model, apiKey: apiKey, messages: messages, system: systemPrompt)
            }
        } catch {
            print("Coach Chat: Primary provider failed (\(error)). Falling back to Cloudflare Proxy.")
            do {
                text = try await callCloudflareChat(messages: messages, systemPrompt: systemPrompt)
            } catch {
                print("Coach Chat: Cloudflare fallback also failed: \(error)")
                throw error
            }
        }
        return ChatMessage(role: .assistant, content: text)
    }

    private func callCloudflareChat(messages: [ChatMessage], systemPrompt: String) async throws -> String {
        guard let url = URL(string: "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy-cloudflare-ai") else { throw AnalysisError.noContent }
        var msgs: [[String: Any]] = [["role": "system", "content": systemPrompt]]
        msgs += messages.map { ["role": $0.isFromUser ? "user" : "assistant", "content": $0.content] }
        
        let body: [String: Any] = ["messages": msgs]
        let data = try await postJSON(url: url, body: body, headers: [:])
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        if let responseObj = json?["response"] {
            if let responseStr = responseObj as? String {
                return responseStr
            }
            if let responseDict = responseObj as? [String: Any], let responseText = responseDict["response"] as? String {
                return responseText
            }
        }
        throw AnalysisError.noContent
    }

    private func callOpenAIChat(baseURL: String, model: String, apiKey: String?, messages: [ChatMessage], system: String) async throws -> String {
        guard let url = URL(string: "\(baseURL)/chat/completions") else { throw AnalysisError.noContent }
        var msgs: [[String: Any]] = [["role": "system", "content": system]]
        msgs += messages.map { ["role": $0.isFromUser ? "user" : "assistant", "content": $0.content] }

        let body: [String: Any] = ["model": model, "messages": msgs, "max_tokens": 512, "temperature": 0.7]
        var headers: [String: String] = [:]
        if let key = apiKey { headers["Authorization"] = "Bearer \(key)" }
        let data = try await postJSON(url: url, body: body, headers: headers)
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        return ((json?["choices"] as? [[String: Any]])?.first?["message"] as? [String: Any])?["content"] as? String ?? ""
    }

    private func callGeminiChat(baseURL: String, model: String, apiKey: String?, messages: [ChatMessage], system: String) async throws -> String {
        var urlStr = "\(baseURL)/models/\(model):generateContent"
        if let k = apiKey { urlStr += "?key=\(k)" }
        guard let url = URL(string: urlStr) else { throw AnalysisError.noContent }
        let contents = messages.map { m -> [String: Any] in
            ["role": m.isFromUser ? "user" : "model", "parts": [["text": m.content]]]
        }
        let body: [String: Any] = [
            "contents": contents,
            "systemInstruction": ["parts": [["text": system]]]
        ]
        let data = try await postJSON(url: url, body: body, headers: [:])
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        return (((json?["candidates"] as? [[String: Any]])?.first?["content"] as? [String: Any])?["parts"] as? [[String: Any]])?.first?["text"] as? String ?? ""
    }

    private func callAnthropicChat(baseURL: String, model: String, apiKey: String, messages: [ChatMessage], system: String) async throws -> String {
        guard let url = URL(string: "\(baseURL)/messages") else { throw AnalysisError.noContent }
        let msgs = messages.map { ["role": $0.isFromUser ? "user" : "assistant", "content": $0.content] }
        let body: [String: Any] = ["model": model, "max_tokens": 512, "system": system, "messages": msgs]
        let data = try await postJSON(url: url, body: body, headers: ["x-api-key": apiKey, "anthropic-version": "2023-06-01"])
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        return ((json?["content"] as? [[String: Any]])?.first)?["text"] as? String ?? ""
    }

    private func postJSON(url: URL, body: [String: Any], headers: [String: String]) async throws -> Data {
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        headers.forEach { request.setValue($1, forHTTPHeaderField: $0) }
        request.httpBody = try JSONSerialization.data(withJSONObject: body)
        
        let maxRetries = 3
        var attempt = 0
        var lastError: Error?

        while attempt <= maxRetries {
            do {
                let (data, response) = try await URLSession.shared.data(for: request)
                if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
                    if http.statusCode == 503 || http.statusCode == 429 || http.statusCode >= 500 {
                        attempt += 1
                        if attempt <= maxRetries {
                            let delaySeconds = Double(attempt)
                            print("AI request failed with \(http.statusCode). Retrying in \(delaySeconds)s (attempt \(attempt)/\(maxRetries))")
                            try await Task.sleep(nanoseconds: UInt64(delaySeconds * 1_000_000_000))
                            continue
                        }
                    }
                    throw AnalysisError.httpError(http.statusCode, String(data: data, encoding: .utf8) ?? "")
                }
                return data
            } catch let e as AnalysisError {
                throw e
            } catch {
                attempt += 1
                if attempt <= maxRetries {
                    let delaySeconds = Double(attempt)
                    print("Network error. Retrying in \(delaySeconds)s (attempt \(attempt)/\(maxRetries))")
                    try await Task.sleep(nanoseconds: UInt64(delaySeconds * 1_000_000_000))
                    lastError = error
                    continue
                }
                throw AnalysisError.networkError(lastError ?? error)
            }
        }
        throw AnalysisError.networkError(lastError ?? URLError(.unknown))
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - FoodAnalysis → FoodEntry conversion
// ─────────────────────────────────────────────────────────────

extension FoodAnalysis {
    func toFoodEntry(multiplier: Double = 1.0, mealType: MealType = .currentMeal) -> FoodEntry {
        FoodEntry(
            name:              name,
            calories:          Int(Double(calories) * multiplier),
            protein:           protein * multiplier,
            carbs:             carbs   * multiplier,
            fat:               fat     * multiplier,
            emoji:             emoji,
            source:            .snapFood,
            mealType:          mealType,
            sugar:             sugar.map  { $0 * multiplier },
            fiber:             fiber.map  { $0 * multiplier },
            sodium:            sodium.map { $0 * multiplier },
            servingSizeGrams:  servingSizeGrams.map { $0 * multiplier },
            confidence:        confidence
        )
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - UIImage resize helper (reduces API upload payload)
// ─────────────────────────────────────────────────────────────

extension UIImage {
    /// Downscales the image so that its longest edge is at most `maxDim` pixels.
    /// Returns self unchanged if already within the limit.
    func resizedToMaxDimension(_ maxDim: CGFloat) -> UIImage {
        let longestEdge = max(size.width, size.height)
        guard longestEdge > maxDim else { return self }
        let scale = maxDim / longestEdge
        let newSize = CGSize(width: size.width * scale, height: size.height * scale)
        let renderer = UIGraphicsImageRenderer(size: newSize)
        return renderer.image { _ in
            self.draw(in: CGRect(origin: .zero, size: newSize))
        }
    }
}
