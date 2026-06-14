// LocationContextService.swift
// ChiefMunch — CoreLocation restaurant POI detection

import Foundation
import CoreLocation
import Observation

@Observable
class LocationContextService: NSObject, CLLocationManagerDelegate {
    static let shared = LocationContextService()
    
    private let manager = CLLocationManager()
    private let geocoder = CLGeocoder()
    
    var nearbyRestaurant: String? = nil
    var permissionStatus: CLAuthorizationStatus = .notDetermined
    
    private var continuation: CheckedContinuation<String?, Never>?
    
    override init() {
        super.init()
        manager.delegate = self
        permissionStatus = manager.authorizationStatus
    }
    
    func requestPermission() {
        manager.requestWhenInUseAuthorization()
    }
    
    func findNearbyPOI() async -> String? {
        let status = manager.authorizationStatus
        if status == .notDetermined {
            manager.requestWhenInUseAuthorization()
            // Wait briefly for user response or return nil for now
        }
        
        guard status == .authorizedWhenInUse || status == .authorizedAlways else {
            return nil
        }
        
        return await withCheckedContinuation { continuation in
            self.continuation = continuation
            manager.startUpdatingLocation()
            
            // 5 second timeout safety
            Task {
                try? await Task.sleep(nanoseconds: 5 * 1_000_000_000)
                if self.continuation != nil {
                    self.manager.stopUpdatingLocation()
                    self.continuation?.resume(returning: nil)
                    self.continuation = nil
                }
            }
        }
    }
    
    // MARK: - CLLocationManagerDelegate
    
    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let location = locations.last else { return }
        manager.stopUpdatingLocation()
        
        guard let currentContinuation = self.continuation else { return }
        self.continuation = nil
        
        geocoder.reverseGeocodeLocation(location) { placemarks, error in
            guard let placemark = placemarks?.first, error == nil else {
                currentContinuation.resume(returning: nil)
                return
            }
            
            if let poi = placemark.areasOfInterest?.first {
                self.nearbyRestaurant = poi
                currentContinuation.resume(returning: poi)
            } else if let name = placemark.name, name != placemark.thoroughfare {
                self.nearbyRestaurant = name
                currentContinuation.resume(returning: name)
            } else {
                self.nearbyRestaurant = nil
                currentContinuation.resume(returning: nil)
            }
        }
    }
    
    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        manager.stopUpdatingLocation()
        if let currentContinuation = self.continuation {
            self.continuation = nil
            currentContinuation.resume(returning: nil)
        }
    }
    
    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        permissionStatus = manager.authorizationStatus
    }
}
