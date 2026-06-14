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

    // Not serialised — set after capture
    var capturedImage: UIImage? = nil
    var widthCm: Double? = nil
    var heightCm: Double? = nil

    private enum CodingKeys: String, CodingKey {
        case name, calories, protein, carbs, fat, emoji, sugar, fiber, sodium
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

    static func analyzeFood(image: UIImage, widthCm: Double? = nil, heightCm: Double? = nil) async throws -> FoodAnalysis {
        var prompt = foodAnalysisPrompt
        if let w = widthCm, let h = heightCm {
            prompt += String(format: "\n\nBased on reference object calibration, the main food item has approximate physical dimensions of: %.1f cm (width/longest side) x %.1f cm (height/shortest side). Use these dimensions to calibrate the volume, portion weight (in grams), and macro count of the food shown.", w, h)
        }
        let imageData = image.jpegData(compressionQuality: 0.8)
        let raw = try await callAI(prompt: prompt, imageDataList: imageData.map { [$0] } ?? [])
        return try parseAnalysis(raw)
    }

    static func analyzeFood(text description: String) async throws -> FoodAnalysis {
        let prompt = textAnalysisPrompt(description)
        let raw = try await callAI(prompt: prompt, imageDataList: [])
        return try parseAnalysis(raw)
    }

    // Feature 6: Batch recipe splitter — returns macros per 1/[portions] of the batch.
    static func analyzeRecipe(ingredients: String, portions: Int) async throws -> FoodAnalysis {
        let prompt = recipeSplitPrompt(ingredients, portions: max(1, portions))
        let raw = try await callAI(prompt: prompt, imageDataList: [])
        return try parseAnalysis(raw)
    }

    // Feature 2: Re-analyse a food image with restaurant context for higher accuracy.
    static func analyzeImageWithContext(image: UIImage, restaurantName: String) async throws -> FoodAnalysis {
        let prompt = foodAnalysisPrompt + "\n\n" + restaurantContextPrompt(restaurantName)
        let imageData = image.jpegData(compressionQuality: 0.8)
        let raw = try await callAI(prompt: prompt, imageDataList: imageData.map { [$0] } ?? [])
        return try parseAnalysis(raw)
    }

    // ── AI routing ────────────────────────────────────────────

    private static func callAI(prompt: String, imageDataList: [Data]) async throws -> String {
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

        let body: [String: Any] = [
            "contents": [["parts": parts]],
            "generationConfig": ["temperature": 0.1, "maxOutputTokens": 1024]
        ]

        let data = try await postJSON(url: url, body: body, headers: [:])
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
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
            "max_tokens": 1024,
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

        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
                throw AnalysisError.httpError(http.statusCode, String(data: data, encoding: .utf8) ?? "")
            }
            return data
        } catch let e as AnalysisError { throw e }
        catch { throw AnalysisError.networkError(error) }
    }

    // ── Parse ─────────────────────────────────────────────────

    static func parseAnalysis(_ raw: String) throws -> FoodAnalysis {
        var clean = raw
            .replacingOccurrences(of: "```json", with: "")
            .replacingOccurrences(of: "```", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)

        // Extract JSON object if there's surrounding text
        if let start = clean.range(of: "{"), let end = clean.range(of: "}", options: .backwards) {
            clean = String(clean[start.lowerBound...end.upperBound])
        }

        guard let data = clean.data(using: .utf8) else { throw AnalysisError.parseError("Cannot encode string") }
        do {
            return try JSONDecoder().decode(FoodAnalysis.self, from: data)
        } catch {
            throw AnalysisError.parseError(error.localizedDescription)
        }
    }

    // ── Prompts ───────────────────────────────────────────────

    static let foodAnalysisPrompt = """
    Analyze this food image and return ONLY a JSON object (no markdown, no explanation):
    {"name":"Food Name","calories":350,"protein":25.0,"carbs":40.0,"fat":8.0,"emoji":"🍱","sugar":5.0,"fiber":3.0,"sodium":450.0,"serving_size_grams":280.0}
    Rules:
    - calories is an integer; all other numbers are doubles
    - Estimate for the full visible portion shown
    - emoji must be a single food-related emoji
    - Use null for fields you cannot estimate
    """

    static func textAnalysisPrompt(_ text: String) -> String {
        """
        The user described this food/meal: "\(text)"
        Return ONLY a JSON object (no markdown, no explanation):
        {"name":"Food Name","calories":350,"protein":25.0,"carbs":40.0,"fat":8.0,"emoji":"🍱","sugar":5.0,"fiber":3.0,"sodium":450.0,"serving_size_grams":280.0}
        Estimate for a typical single serving. All macros in grams.
        """
    }

    // Feature 6: Recipe / Batch Cooking Splitter
    static func recipeSplitPrompt(_ ingredients: String, portions: Int) -> String {
        """
        The user batch-cooked a recipe and wants to know the macros for ONE portion.
        Ingredients for the ENTIRE batch: "\(ingredients)"
        Number of portions (servings) this batch makes: \(portions)

        Calculate the TOTAL macros for the whole batch first, then divide by \(portions) to get per-serving macros.
        Return ONLY a JSON object for ONE portion (no markdown, no explanation):
        {"name":"Recipe name (e.g. Homemade Chili)","calories":420,"protein":35.0,"carbs":42.0,"fat":12.0,"emoji":"🍲","sugar":6.0,"fiber":8.0,"sodium":820.0,"serving_size_grams":320.0}
        All values are for 1/\(portions) of the entire batch.
        """
    }

    // Feature 2: Location-Context Restaurant Refinement
    static func restaurantContextPrompt(_ restaurantName: String) -> String {
        """
        This food photo was taken at or ordered from: \(restaurantName)
        Using your knowledge of \(restaurantName)'s menu, refine the nutritional estimate.
        Cross-reference visible food with likely menu items at \(restaurantName).
        Return ONLY a refined JSON object (no markdown, no explanation):
        {"name":"Specific menu item name at \(restaurantName)","calories":680,"protein":38.0,"carbs":72.0,"fat":22.0,"emoji":"🌯","sugar":8.0,"fiber":5.0,"sodium":1240.0,"serving_size_grams":450.0}
        Prefer official nutritional data for \(restaurantName) when known.
        """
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
        switch provider {
        case .gemini:
            text = try await callGeminiChat(baseURL: baseURL, model: model, apiKey: apiKey, messages: messages, system: systemPrompt)
        case .anthropic:
            guard let key = apiKey else { throw AnalysisError.noAPIKey }
            text = try await callAnthropicChat(baseURL: baseURL, model: model, apiKey: key, messages: messages, system: systemPrompt)
        default:
            text = try await callOpenAIChat(baseURL: baseURL, model: model, apiKey: apiKey, messages: messages, system: systemPrompt)
        }
        return ChatMessage(role: .assistant, content: text)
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
        let (data, _) = try await URLSession.shared.data(for: request)
        return data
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
            servingSizeGrams:  servingSizeGrams.map { $0 * multiplier }
        )
    }
}
