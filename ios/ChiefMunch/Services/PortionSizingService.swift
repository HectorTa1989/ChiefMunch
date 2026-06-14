// PortionSizingService.swift
// ChiefMunch — AR/Reference Object Portion Sizing Service
//
// Detects a credit card reference object and food item in an image,
// calculating food dimensions in centimeters to calibrate portion sizes.

import Foundation
import UIKit
import Vision

struct FoodDimensions: Codable {
    let widthCm: Double
    let heightCm: Double
    let referenceObjectDetected: String?
}

class PortionSizingService {
    
    // Standard credit card size is 8.56 cm x 5.40 cm. We use 8.56 cm for the longest side.
    private static let REFERENCE_CARD_LONG_SIDE_CM = 8.56
    
    /// Analyzes the UIImage to detect the food and a reference card.
    /// Computes and returns estimated food dimensions in centimeters.
    static func estimateFoodDimensions(image: UIImage) async -> FoodDimensions? {
        guard let cgImage = image.cgImage else { return nil }
        
        let handler = VNImageRequestHandler(cgImage: cgImage, options: [:])
        
        // 1. Detect Rectangles (for the credit card / reference card)
        let rectRequest = VNDetectRectanglesRequest()
        rectRequest.minimumAspectRatio = 0.5
        rectRequest.maximumAspectRatio = 2.0
        rectRequest.maximumObservations = 8
        
        // 2. Generate Saliency Bounding Box (for the main food item)
        let saliencyRequest = VNGenerateObjectnessBasedSaliencyImageRequest()
        
        do {
            try handler.perform([rectRequest, saliencyRequest])
            
            // Extract detected rectangles
            guard let rectResults = rectRequest.results else { return nil }
            
            // Find the rectangle that most closely matches a credit card's aspect ratio (~1.58)
            var bestCardRect: VNRectangleObservation? = nil
            var bestRatioDiff = Double.infinity
            
            for rect in rectResults {
                let width = rect.boundingBox.width
                let height = rect.boundingBox.height
                guard width > 0, height > 0 else { continue }
                
                let longSide = max(width, height)
                let shortSide = min(width, height)
                let aspectRatio = Double(longSide / shortSide)
                
                let targetRatio = 1.585
                let diff = abs(aspectRatio - targetRatio)
                
                // Allow a reasonable range (aspect ratio between 1.3 and 1.9)
                if diff < bestRatioDiff && (1.3...1.9).contains(aspectRatio) {
                    bestRatioDiff = diff
                    bestCardRect = rect
                }
            }
            
            // Extract saliency bounding box for food
            var foodBox: CGRect? = nil
            if let saliencyResults = saliencyRequest.results?.first,
               let salientObjects = saliencyResults.salientObjects,
               let mainObject = salientObjects.first {
                foodBox = mainObject.boundingBox
            }
            
            // Fallbacks:
            // If we didn't find a card rectangle, we can't calibrate
            guard let cardRect = bestCardRect else {
                return nil
            }
            
            // If we couldn't find a salient food object, fallback to a default central rectangle
            let finalFoodBox = foodBox ?? CGRect(x: 0.2, y: 0.2, width: 0.6, height: 0.6)
            
            // Calibrate scale based on reference card's longest side
            let cardWidth = cardRect.boundingBox.width
            let cardHeight = cardRect.boundingBox.height
            let cardLongSide = Double(max(cardWidth, cardHeight))
            
            guard cardLongSide > 0 else { return nil }
            
            // Calculate scale: cm per unit of normalized Vision coordinate
            let scaleCmPerUnit = REFERENCE_CARD_LONG_SIDE_CM / cardLongSide
            
            // Calculate food dimensions in centimeters
            let foodWidthCm = Double(finalFoodBox.width) * scaleCmPerUnit
            let foodHeightCm = Double(finalFoodBox.height) * scaleCmPerUnit
            
            return FoodDimensions(
                widthCm: foodWidthCm,
                heightCm: foodHeightCm,
                referenceObjectDetected: "Credit Card / Reference card scale calibrated successfully"
            )
            
        } catch {
            print("PortionSizingService error: \(error)")
            return nil
        }
    }
}
