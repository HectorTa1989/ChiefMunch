// BarcodeScannerView.swift
// ChiefMunch — Native barcode scanner using AVFoundation

import SwiftUI
import AVFoundation

struct BarcodeScannerView: View {
    let onScan: (String) -> Void
    let onDismiss: () -> Void
    
    @State private var cameraPermission: CameraPermissionStatus = .undetermined
    
    enum CameraPermissionStatus {
        case undetermined, authorized, denied
    }
    
    var body: some View {
        ZStack {
            Color(hex: 0x09090B).ignoresSafeArea()
            
            switch cameraPermission {
            case .undetermined:
                ProgressView()
                    .tint(Color(hex: 0x00D4D4))
                    .onAppear(perform: checkPermission)
            case .denied:
                VStack(spacing: 20) {
                    Image(systemName: "camera.fill")
                        .font(.system(size: 48))
                        .foregroundColor(Color(hex: 0xEF4444))
                    
                    Text("Camera Access Denied")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(Color(hex: 0xFAFAFA))
                    
                    Text("Please enable camera permissions in iOS Settings to use the barcode scanner.")
                        .font(.system(size: 14))
                        .foregroundColor(Color(hex: 0xA1A1AA))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 32)
                    
                    Button {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    } label: {
                        Text("Open Settings")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(Color(hex: 0x09090B))
                            .padding(.horizontal, 24)
                            .padding(.vertical, 12)
                            .background(Color(hex: 0x00D4D4))
                            .cornerRadius(10)
                    }
                    
                    Button {
                        onDismiss()
                    } label: {
                        Text("Cancel")
                            .font(.system(size: 15))
                            .foregroundColor(Color(hex: 0xA1A1AA))
                    }
                    .padding(.top, 8)
                }
            case .authorized:
                ZStack {
                    ScannerViewControllerRepresentable(onScan: onScan)
                        .ignoresSafeArea()
                    
                    // Scanning reticle overlay
                    ScanningOverlayView()
                        .ignoresSafeArea()
                    
                    // Close button
                    VStack {
                        HStack {
                            Spacer()
                            Button {
                                onDismiss()
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.system(size: 30))
                                    .foregroundColor(Color(hex: 0xFAFAFA).opacity(0.8))
                                    .background(Color(hex: 0x09090B).opacity(0.4).clipShape(Circle()))
                            }
                            .padding(24)
                        }
                        Spacer()
                    }
                }
            }
        }
    }
    
    private func checkPermission() {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            cameraPermission = .authorized
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { granted in
                DispatchQueue.main.async {
                    cameraPermission = granted ? .authorized : .denied
                }
            }
        default:
            cameraPermission = .denied
        }
    }
}

struct ScannerViewControllerRepresentable: UIViewControllerRepresentable {
    let onScan: (String) -> Void
    
    func makeUIViewController(context: Context) -> ScannerViewController {
        let controller = ScannerViewController()
        controller.onScan = onScan
        return controller
    }
    
    func updateUIViewController(_ uiViewController: ScannerViewController, context: Context) {}
}

class ScannerViewController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    var onScan: ((String) -> Void)?
    var captureSession: AVCaptureSession?
    var previewLayer: AVCaptureVideoPreviewLayer?
    var hasScanned = false
    
    override func viewDidLoad() {
        super.viewDidLoad()
        setupCaptureSession()
    }
    
    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        hasScanned = false
        if let session = captureSession, !session.isRunning {
            DispatchQueue.global(qos: .userInitiated).async {
                session.startRunning()
            }
        }
    }
    
    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        if let session = captureSession, session.isRunning {
            session.stopRunning()
        }
    }
    
    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.layer.bounds
    }
    
    private func setupCaptureSession() {
        let session = AVCaptureSession()
        self.captureSession = session
        
        guard let videoCaptureDevice = AVCaptureDevice.default(for: .video) else { return }
        let videoInput: AVCaptureDeviceInput
        
        do {
            videoInput = try AVCaptureDeviceInput(device: videoCaptureDevice)
        } catch {
            return
        }
        
        if session.canAddInput(videoInput) {
            session.addInput(videoInput)
        } else {
            return
        }
        
        let metadataOutput = AVCaptureMetadataOutput()
        
        if session.canAddOutput(metadataOutput) {
            session.addOutput(metadataOutput)
            metadataOutput.setMetadataObjectsDelegate(self, queue: DispatchQueue.main)
            metadataOutput.metadataObjectTypes = [
                .ean8, .ean13, .pdf417, .qr, .upce, .code128, .code39
            ]
        } else {
            return
        }
        
        let preview = AVCaptureVideoPreviewLayer(session: session)
        preview.frame = view.layer.bounds
        preview.videoGravity = .resizeAspectFill
        view.layer.addSublayer(preview)
        self.previewLayer = preview
        
        DispatchQueue.global(qos: .userInitiated).async {
            session.startRunning()
        }
    }
    
    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput metadataObjects: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard !hasScanned,
              let metadataObject = metadataObjects.first,
              let readableObject = metadataObject as? AVMetadataMachineReadableCodeObject,
              let barcodeValue = readableObject.stringValue else { return }
        
        hasScanned = true
        captureSession?.stopRunning()
        
        // Haptic feedback
        let generator = UIImpactFeedbackGenerator(style: .medium)
        generator.impactOccurred()
        
        onScan?(barcodeValue)
    }
}

struct ScanningOverlayView: View {
    @State private var scanLineOffset: CGFloat = -120
    
    var body: some View {
        ZStack {
            // Dark dim outer area
            Color.black.opacity(0.5)
                .mask(
                    Color.white
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .overlay(
                            RoundedRectangle(cornerRadius: 24)
                                .frame(width: 250, height: 250)
                                .blendMode(.destinationOut)
                        )
                )
            
            // Reticle frame
            RoundedRectangle(cornerRadius: 24)
                .strokeBorder(Color(hex: 0x00D4D4), lineWidth: 3)
                .frame(width: 250, height: 250)
                .shadow(color: Color(hex: 0x00FFFF).opacity(0.3), radius: 10)
            
            // Scanning laser line
            Rectangle()
                .fill(
                    LinearGradient(
                        colors: [Color.clear, Color(hex: 0x00D4D4), Color.clear],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .frame(width: 230, height: 4)
                .offset(y: scanLineOffset)
                .onAppear {
                    withAnimation(Animation.easeInOut(duration: 2.0).repeatForever(autoreverses: true)) {
                        scanLineOffset = 120
                    }
                }
            
            VStack {
                Spacer()
                Text("Align barcode inside the frame")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundColor(Color(hex: 0xFAFAFA))
                    .shadow(radius: 4)
                    .padding(.bottom, 60)
            }
        }
    }
}
