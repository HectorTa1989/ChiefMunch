import Foundation
import UIKit

// UIImage convenience resize used by identifyImageFoods to reduce payload size
private extension UIImage {
    func resized(to size: CGSize) -> UIImage {
        let renderer = UIGraphicsImageRenderer(size: size)
        return renderer.image { _ in self.draw(in: CGRect(origin: .zero, size: size)) }
    }
}

// ─────────────────────────────────────────────────────────────
// USDA API Service
// ─────────────────────────────────────────────────────────────
struct USDAService {
    static func search(query: String, apiKey: String) async throws -> String {
        guard let encodedQuery = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let url = URL(string: "https://api.nal.usda.gov/fdc/v1/foods/search?query=\(encodedQuery)&pageSize=3&api_key=\(apiKey)") else {
            return ""
        }
        
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.setValue("ChiefMunch-iOS/1.0", forHTTPHeaderField: "User-Agent")
        
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let httpResponse = response as? HTTPURLResponse, httpResponse.statusCode == 200 else {
            return ""
        }
        
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let foods = root["foods"] as? [[String: Any]] else {
            return ""
        }
        
        var sb = ""
        for food in foods {
            let description = food["description"] as? String ?? ""
            guard let nutrients = food["foodNutrients"] as? [[String: Any]] else { continue }
            
            var kcal = 0.0
            var protein = 0.0
            var carbs = 0.0
            var fat = 0.0
            
            for nut in nutrients {
                let name = nut["nutrientName"] as? String ?? ""
                let id = nut["nutrientId"] as? Int ?? 0
                let val = nut["value"] as? Double ?? 0.0
                
                if id == 208 || id == 1008 || name.localizedCaseInsensitiveContains("Energy") {
                    kcal = val
                } else if id == 203 || id == 1003 || name.localizedCaseInsensitiveContains("Protein") {
                    protein = val
                } else if id == 205 || id == 1005 || name.localizedCaseInsensitiveContains("Carbohydrate") {
                    carbs = val
                } else if id == 204 || id == 1004 || name.localizedCaseInsensitiveContains("lipid") || name.localizedCaseInsensitiveContains("Fat") {
                    fat = val
                }
            }
            sb += "- USDA: \(description) (per 100g): \(kcal) kcal, P: \(protein)g, C: \(carbs)g, F: \(fat)g\n"
        }
        
        return sb
    }
}

// ─────────────────────────────────────────────────────────────
// FatSecret API Service
// ─────────────────────────────────────────────────────────────
class FatSecretService {
    private static var accessToken: String? = nil
    private static var tokenExpiryTime: Date? = nil
    
    private static func getAccessToken(clientId: String, clientSecret: String) async throws -> String? {
        if let token = accessToken, let expiry = tokenExpiryTime, Date() < expiry {
            return token
        }
        
        guard let url = URL(string: "https://oauth.fatsecret.com/connect/token") else { return nil }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.setValue("ChiefMunch-iOS/1.0", forHTTPHeaderField: "User-Agent")
        
        let loginString = "\(clientId):\(clientSecret)"
        if let loginData = loginString.data(using: .utf8) {
            request.setValue("Basic \(loginData.base64EncodedString())", forHTTPHeaderField: "Authorization")
        }
        
        let bodyString = "grant_type=client_credentials&scope=basic"
        request.httpBody = bodyString.data(using: .utf8)
        
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let httpResponse = response as? HTTPURLResponse, httpResponse.statusCode == 200 else {
            return nil
        }
        
        guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let token = json["access_token"] as? String,
              let expiresSec = json["expires_in"] as? Double else {
            return nil
        }
        
        accessToken = token
        tokenExpiryTime = Date().addingTimeInterval(expiresSec - 60)
        return token
    }
    
    static func search(query: String, clientId: String, clientSecret: String) async throws -> String {
        guard let token = try await getAccessToken(clientId: clientId, clientSecret: clientSecret) else { return "" }
        guard let encodedQuery = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let url = URL(string: "https://platform.fatsecret.com/rest/server.api?method=foods.search.v3&search_expression=\(encodedQuery)&max_results=3&format=json") else {
            return ""
        }
        
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        request.setValue("ChiefMunch-iOS/1.0", forHTTPHeaderField: "User-Agent")
        
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let httpResponse = response as? HTTPURLResponse, httpResponse.statusCode == 200 else {
            return ""
        }
        
        guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let foodsObj = json["foods"] as? [String: Any],
              let foodArray = foodsObj["food"] as? [[String: Any]] else {
            return ""
        }
        
        var sb = ""
        for food in foodArray {
            let foodName = food["food_name"] as? String ?? ""
            let desc = food["food_description"] as? String ?? ""
            
            let kcal = parseRegex(text: desc, pattern: "Calories:\\s*(\\d+)") ?? "0"
            let fat = parseRegex(text: desc, pattern: "Fat:\\s*([\\d\\.]+)g") ?? "0.0"
            let carbs = parseRegex(text: desc, pattern: "Carbs:\\s*([\\d\\.]+)g") ?? "0.0"
            let protein = parseRegex(text: desc, pattern: "Protein:\\s*([\\d\\.]+)g") ?? "0.0"
            let portion = desc.components(separatedBy: "-").first?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "Per serving"
            
            sb += "- FatSecret: \(foodName) (\(portion)): \(kcal) kcal, P: \(protein)g, C: \(carbs)g, F: \(fat)g\n"
        }
        
        return sb
    }
    
    private static func parseRegex(text: String, pattern: String) -> String? {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive) else { return nil }
        let nsString = text as NSString
        let results = regex.matches(in: text, options: [], range: NSRange(location: 0, length: nsString.length))
        guard let match = results.first, match.numberOfRanges > 1 else { return nil }
        return nsString.substring(with: match.range(at: 1))
    }
}

// ─────────────────────────────────────────────────────────────
// Unified RAG Service Coordinator
// ─────────────────────────────────────────────────────────────
struct RAGService {
    
    private static func extractSearchTerms(description: String) async -> [String] {
        let apiKey = AIProviderSettings.currentAPIKey
        
        // Try fast LLM extraction first
        if let apiKey = apiKey, !apiKey.isEmpty {
            do {
                let prompt = "Extract 1 to 3 distinct search terms from: \"\(description)\". Return ONLY a JSON array of strings (e.g. [\"scrambled egg\", \"whole wheat bread\"]). No markdown, no explanation."
                let raw = try await GeminiService.dispatch(
                    provider: AIProviderSettings.currentProvider,
                    model: AIProviderSettings.currentModel,
                    baseURL: AIProviderSettings.currentBaseURL,
                    apiKey: apiKey,
                    prompt: prompt,
                    imageDataList: []
                )
                
                var clean = raw.replacingOccurrences(of: "```json", with: "")
                    .replacingOccurrences(of: "```", with: "")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                
                if let start = clean.range(of: "["), let end = clean.range(of: "]", options: .backwards) {
                    clean = String(clean[start.lowerBound...end.upperBound])
                }
                
                if let data = clean.data(using: .utf8),
                   let array = try? JSONSerialization.jsonObject(with: data) as? [String] {
                    return array
                }
            } catch {
                print("RAGService: AI term extraction failed, using fallback.")
            }
        }
        
        // Fallback local regex parsing
        let rawTerms = description.components(separatedBy: CharacterSet(charactersIn: ",+;")).flatMap {
            $0.components(separatedBy: " and ")
        }
        
        var terms: [String] = []
        for term in rawTerms {
            let cleaned = term.replacingOccurrences(of: "\\b\\d+\\b", with: "", options: .regularExpression)
                .replacingOccurrences(of: "\\b(grams|g|oz|ml|tbsp|tsp|slice|slices|cup|cups|serving|servings|pieces|large|medium|small|raw|cooked|fresh)\\b", with: "", options: [.regularExpression, .caseInsensitive])
                .trimmingCharacters(in: .whitespacesAndNewlines)
            if cleaned.count > 2 {
                terms.append(cleaned)
            }
        }
        
        return terms.isEmpty ? [description] : terms
    }
    
    // Fast variant: accepts pre-identified food terms (skips the AI term-extraction call)
    // and fetches USDA/FatSecret for all terms in parallel using a TaskGroup.
    static func performRagFast(terms: [String]) async -> String {
        let usdaKey = UserDefaults.standard.string(forKey: "usdaApiKey") ?? "DEMO_KEY"
        let fsId    = UserDefaults.standard.string(forKey: "fatsecretClientId") ?? ""
        let fsSec   = UserDefaults.standard.string(forKey: "fatsecretClientSecret") ?? ""

        // Parallel fetches — one task per (term × source)
        var dbResults: [String] = []
        await withTaskGroup(of: String.self) { group in
            for term in terms.prefix(3) {
                group.addTask {
                    (try? await USDAService.search(query: term, apiKey: usdaKey)) ?? ""
                }
                if !fsId.isEmpty && !fsSec.isEmpty {
                    group.addTask {
                        (try? await FatSecretService.search(query: term, clientId: fsId, clientSecret: fsSec)) ?? ""
                    }
                }
            }
            for await result in group where !result.isEmpty {
                dbResults.append(result)
            }
        }

        // Personal RAG: local history lookup (no network — fast)
        var historyMatches: [String] = []
        if let data = UserDefaults.standard.data(forKey: "chiefmunch_food_entries"),
           let foodEntries = try? JSONDecoder().decode([FoodEntry].self, from: data) {
            for term in terms {
                let matches = foodEntries.filter { $0.name.localizedCaseInsensitiveContains(term) }
                if !matches.isEmpty {
                    let grouped = Dictionary(grouping: matches, by: { $0.name.lowercased() })
                    for (name, entryList) in grouped.prefix(2) {
                        let count  = entryList.count
                        let avgCal = Int(entryList.map { Double($0.calories) }.reduce(0, +) / Double(count))
                        let avgProt = entryList.map { $0.protein }.reduce(0, +) / Double(count)
                        let avgCarb = entryList.map { $0.carbs   }.reduce(0, +) / Double(count)
                        let avgFat  = entryList.map { $0.fat     }.reduce(0, +) / Double(count)
                        let avgSizes = entryList.compactMap { $0.servingSizeGrams }
                        let avgSize  = avgSizes.isEmpty ? nil : avgSizes.reduce(0, +) / Double(avgSizes.count)
                        let emoji    = entryList.first(where: { !($0.emoji ?? "").isEmpty })?.emoji ?? "🍽️"
                        let sizeStr  = avgSize != nil ? String(format: ", serving size: %.1f g", avgSize!) : ""
                        historyMatches.append(String(format: "- %@ %@: %d kcal, P: %.1f g, C: %.1f g, F: %.1f g%@ (Logged %d time%@)",
                                                     emoji, name, avgCal, avgProt, avgCarb, avgFat, sizeStr, count, count > 1 ? "s" : ""))
                    }
                }
            }
        }

        let sb = dbResults.joined()
        let baseRag     = sb.isEmpty ? "" : "\n\nHere is background nutritional data from databases to make your estimate highly accurate. Please align your results with these factual values where applicable:\n\(sb)"
        let historyCtx  = historyMatches.isEmpty ? "" : "\n\n### User's Log History:\nThe user has previously logged the following matching items. If the food in the photo/description matches these, strongly bias your estimates towards these values for personalization:\n" + historyMatches.joined(separator: "\n")
        return baseRag + historyCtx
    }


    static func performRag(description: String) async -> String {
        let terms = await extractSearchTerms(description: description)
        return await performRagFast(terms: terms)
    }
    
    static func identifyImageFoods(image: UIImage) async -> [String] {
        let apiKey = AIProviderSettings.currentAPIKey
        guard let apiKey = apiKey, !apiKey.isEmpty else { return [] }
        // Use a smaller image for identification — we only need food names, not fine details.
        // This significantly reduces payload size and network transfer time.
        let targetSize = CGSize(width: 512, height: 512)
        let scale = min(targetSize.width / image.size.width, targetSize.height / image.size.height, 1.0)
        let resized = scale < 1.0 ? image.resized(to: CGSize(width: image.size.width * scale, height: image.size.height * scale)) : image
        guard let data = resized.jpegData(compressionQuality: 0.5) else { return [] }
        
        do {
            let prompt = "Identify the individual food items/dishes in this image. Return ONLY a JSON array of strings (e.g. [\"pepperoni pizza\", \"greek salad\"]). No markdown, no explanation."
            let raw = try await GeminiService.dispatch(
                provider: AIProviderSettings.currentProvider,
                model: AIProviderSettings.currentModel,
                baseURL: AIProviderSettings.currentBaseURL,
                apiKey: apiKey,
                prompt: prompt,
                imageDataList: [data]
            )
            
            var clean = raw.replacingOccurrences(of: "```json", with: "")
                .replacingOccurrences(of: "```", with: "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            
            if let start = clean.range(of: "["), let end = clean.range(of: "]", options: .backwards) {
                clean = String(clean[start.lowerBound...end.upperBound])
            }
            
            if let data = clean.data(using: .utf8),
               let array = try? JSONSerialization.jsonObject(with: data) as? [String] {
                return array
            }
        } catch {
            print("RAGService: identifyImageFoods failed: \(error.localizedDescription)")
        }
        
        return []
    }
}
