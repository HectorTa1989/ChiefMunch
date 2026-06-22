// ProgressComponents.swift
// ChiefMunch — Progress & Insights
// Design: progress_and_insights stitch — time filter tabs, weight chart, calorie bars

import SwiftUI

private let cyanAccent    = Color(hex: 0x00D4D4)
private let cyanGlow      = Color(hex: 0x00FFFF)
private let bgBase        = Color(hex: 0x09090B)
private let bgSurface     = Color(hex: 0x0C0C0F)
private let bgSurface2    = Color(hex: 0x141418)
private let bgSurface3    = Color(hex: 0x1A1A1F)
private let bgOverlay     = Color(hex: 0x27272A)
private let textPrimary   = Color(hex: 0xFAFAFA)
private let textSecondary = Color(hex: 0xA1A1AA)
private let textMuted     = Color(hex: 0x52525B)

// ─────────────────────────────────────────────────────────────
// MARK: - Time Range Selector
// ─────────────────────────────────────────────────────────────

enum ProgressTimeRange: String, CaseIterable {
    case w1 = "1W"; case m1 = "1M"; case m3 = "3M"; case all = "All"
}

struct TimeRangePicker: View {
    @Binding var selected: ProgressTimeRange

    var body: some View {
        HStack(spacing: 4) {
            ForEach(ProgressTimeRange.allCases, id: \.self) { range in
                let isSelected = range == selected
                Button {
                    selected = range
                } label: {
                    Text(range.rawValue)
                        .font(.system(size: 14, weight: isSelected ? .bold : .medium))
                        .foregroundColor(isSelected ? bgBase : textSecondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(isSelected ? cyanAccent : Color.clear)
                        .cornerRadius(8)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(4)
        .background(bgSurface)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay, lineWidth: 1))
        .padding(.horizontal, 16)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Weight Line Chart Card
// ─────────────────────────────────────────────────────────────

struct WeightChartCard: View {
    let dataPoints: [Double]       // weight in kg/lb
    let xLabels: [String]
    let currentWeight: String
    let goalWeight: String
    let entryCount: Int
    let unit: String
    let onLogWeight: () -> Void
    let onTapHistory: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                Text("Weight")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(textPrimary)
                Spacer()
                Button(action: onLogWeight) {
                    HStack(spacing: 4) {
                        Text("Log Weight")
                            .font(.system(size: 13, weight: .bold))
                        Image(systemName: "plus")
                            .font(.system(size: 12, weight: .bold))
                    }
                    .foregroundColor(bgBase)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(cyanAccent)
                    .clipShape(Capsule())
                }
            }

            if dataPoints.count >= 2 {
                WeightLineChart(data: dataPoints.map { Float($0) })
                    .frame(height: 140)

                // X-axis labels
                HStack {
                    ForEach(xLabels, id: \.self) { label in
                        Text(label).font(.system(size: 10)).foregroundColor(textMuted)
                        if label != xLabels.last { Spacer() }
                    }
                }
            } else {
                Text("Log weight to see your trend")
                    .font(.system(size: 14))
                    .foregroundColor(textMuted)
                    .frame(maxWidth: .infinity, minHeight: 80)
            }

            // Current / Goal
            HStack(alignment: .bottom) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(currentWeight)
                        .font(.system(size: 38, weight: .black))
                        .foregroundColor(textPrimary)
                    Text("Current")
                        .font(.system(size: 12))
                        .foregroundColor(textMuted)
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text(goalWeight)
                        .font(.system(size: 22, weight: .bold))
                        .foregroundColor(textSecondary)
                    Text("Goal")
                        .font(.system(size: 12))
                        .foregroundColor(textMuted)
                }
            }

            Divider().background(bgOverlay)

            // History row
            Button(action: onTapHistory) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Weight History")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(textPrimary)
                        Text("\(entryCount) entries – tap to view or delete")
                            .font(.system(size: 12))
                            .foregroundColor(textMuted)
                    }
                    Spacer()
                    Image(systemName: "chevron.right")
                        .foregroundColor(textMuted)
                        .font(.system(size: 14))
                }
            }
            .buttonStyle(.plain)
        }
        .padding(20)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
        .padding(.horizontal, 16)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Weight Line Chart (SwiftUI Canvas)
// ─────────────────────────────────────────────────────────────

struct WeightLineChart: View {
    let data: [Float]

    var body: some View {
        Canvas { ctx, size in
            guard data.count >= 2 else { return }
            let mn = data.min()!
            let mx = data.max()!
            let range = mx - mn > 0 ? mx - mn : 1

            let pts: [CGPoint] = data.enumerated().map { i, v in
                let x = CGFloat(i) / CGFloat(data.count - 1) * size.width
                let y = size.height - CGFloat((v - mn) / range) * size.height * 0.85 - size.height * 0.05
                return CGPoint(x: x, y: y)
            }

            // Gradient fill
            var fillPath = Path()
            fillPath.move(to: CGPoint(x: pts[0].x, y: size.height))
            pts.forEach { fillPath.addLine(to: $0) }
            fillPath.addLine(to: CGPoint(x: pts.last!.x, y: size.height))
            fillPath.closeSubpath()
            ctx.fill(
                fillPath,
                with: .linearGradient(
                    Gradient(colors: [cyanAccent.opacity(0.25), cyanAccent.opacity(0)]),
                    startPoint: CGPoint(x: 0, y: 0),
                    endPoint: CGPoint(x: 0, y: size.height)
                )
            )

            // Line
            var linePath = Path()
            linePath.move(to: pts[0])
            pts.dropFirst().forEach { linePath.addLine(to: $0) }
            ctx.stroke(linePath, with: .color(cyanAccent),
                       style: StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))

            // Dots
            pts.forEach { pt in
                let r: CGFloat = 4
                ctx.fill(Path(ellipseIn: CGRect(x: pt.x-r, y: pt.y-r, width: r*2, height: r*2)),
                         with: .color(bgSurface))
                ctx.stroke(Path(ellipseIn: CGRect(x: pt.x-r, y: pt.y-r, width: r*2, height: r*2)),
                           with: .color(cyanAccent), style: StrokeStyle(lineWidth: 1.5))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Calorie Bar Chart Card
// ─────────────────────────────────────────────────────────────

struct CalorieBarChartCard: View {
    let data: [Int]
    let avg: Int
    let goal: Int

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                Text("Calories")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(textPrimary)
                Spacer()
                if avg > 0 {
                    Text("Avg: \(avg) kcal")
                        .font(.system(size: 12))
                        .foregroundColor(textMuted)
                }
            }

            CalorieBarChart(data: data.map { Float($0) }, avg: Float(avg))
                .frame(height: 180)
        }
        .padding(20)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
        .padding(.horizontal, 16)
    }
}

struct CalorieBarChart: View {
    let data: [Float]
    let avg: Float

    var body: some View {
        Canvas { ctx, size in
            guard !data.isEmpty else { return }
            let maxVal = (data.max()! * 1.1).isNaN ? 1 : data.max()! * 1.1
            let barW  = size.width / CGFloat(data.count) * 0.6
            let gap   = size.width / CGFloat(data.count) * 0.4
            let chartH = size.height * 0.9

            data.enumerated().forEach { i, v in
                let x     = CGFloat(i) * (size.width / CGFloat(data.count)) + gap / 2
                let barH  = CGFloat(v / maxVal) * chartH
                let topY  = size.height - barH
                var barPath = Path()
                barPath.addRoundedRect(
                    in: CGRect(x: x, y: topY, width: barW, height: barH),
                    cornerSize: CGSize(width: 4, height: 4)
                )
                ctx.fill(barPath, with: .color(cyanAccent))
            }

            // Dashed avg line
            if avg > 0 {
                let avgY = size.height - CGFloat(avg / maxVal) * chartH
                stride(from: 0, to: size.width, by: 20).forEach { x in
                    let end = min(x + 12, size.width)
                    ctx.stroke(
                        Path { p in p.move(to: CGPoint(x: x, y: avgY)); p.addLine(to: CGPoint(x: end, y: avgY)) },
                        with: .color(textMuted),
                        style: StrokeStyle(lineWidth: 1.5)
                    )
                }
            }
        }
    }
}
