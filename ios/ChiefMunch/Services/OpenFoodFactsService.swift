import Foundation

struct OpenFoodFactsService {
    static func lookup(barcode: String) async throws -> FoodEntry? {
        guard let url = URL(string: "https://world.openfoodfacts.org/api/v3/product/\(barcode).json") else {
            return nil
        }
        
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.setValue("ChiefMunch-iOS/1.0 (github.com/HectorTa1989/chiefmunch)", forHTTPHeaderField: "User-Agent")
        
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let httpResponse = response as? HTTPURLResponse, httpResponse.statusCode == 200 else {
            return nil
        }
        
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let product = root["product"] as? [String: Any] else {
            return nil
        }
        
        let nutriments = product["nutriments"] as? [String: Any]
        
        func nut(_ key: String) -> Double? {
            if let num = (nutriments?["\(key)_100g"] as? NSNumber)?.doubleValue {
                return num
            }
            if let dbl = nutriments?["\(key)_100g"] as? Double {
                return dbl
            }
            if let str = nutriments?["\(key)_100g"] as? String {
                return Double(str)
            }
            return nil
        }
        
        let name = (product["product_name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
            ?? (product["product_name_en"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
            ?? "Unknown Barcode Item"
            
        guard let kcal100g = nut("energy-kcal") ?? (nut("energy").map { $0 / 4.184 }) else {
            return nil
        }
        
        let servingG = (product["serving_quantity"] as? Double)
            ?? (product["serving_quantity"] as? String).flatMap { Double($0) }
            ?? 100.0
            
        let factor = servingG / 100.0
        
        func scaled(_ key: String) -> Double {
            return (nut(key) ?? 0.0) * factor
        }
        
        return FoodEntry(
            name: name,
            calories: Int(kcal100g * factor),
            protein: scaled("proteins"),
            carbs: scaled("carbohydrates"),
            fat: scaled("fat"),
            source: .barcode,
            mealType: .currentMeal,
            sugar: nut("sugars").map { $0 * factor },
            fiber: nut("fiber").map { $0 * factor },
            sodium: nut("sodium").map { $0 * factor * 1000.0 }, // g -> mg
            servingSizeGrams: servingG,
            selectedServingUnit: "serving",
            selectedServingQuantity: 1.0
        )
    }
}
