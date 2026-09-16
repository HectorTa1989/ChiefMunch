// ChatView.swift
// ChiefMunch — AI Coach Chat
// Design: ai_nutrition_coach_chat_1/2 stitch
// Dark bg · Cyan AI bubbles (dark text) · Dark user bubbles

import SwiftUI
import UIKit

// Use global dynamic colors defined in Theme.swift

struct ChatView: View {
    @Environment(FoodStore.self)  private var foodStore
    @Environment(ProfileStore.self) private var profileStore
    @Environment(StoreManager.self) private var storeManager
    @Environment(ChatStore.self) private var store
    @Environment(HealthKitManager.self) private var healthKit
    @Environment(WeightStore.self) private var weightStore

    @State private var inputText = ""
    @State private var isTyping  = false
    @FocusState private var inputFocused: Bool
    @Environment(\.bottomBarInset) private var bottomBarInset
    @State private var keyboardHeight: CGFloat = 0

    var body: some View {
        NavigationStack {
            ZStack {
                bgBase.ignoresSafeArea()

                VStack(spacing: 0) {
                    // ── Message list
                    ScrollViewReader { proxy in
                        ScrollView {
                            LazyVStack(spacing: 12) {
                                if let firstMsg = store.messages.first {
                                    Text(firstMsg.timestamp.chatDateLabel)
                                        .font(.system(size: 12))
                                        .foregroundColor(textMuted)
                                        .padding(.top, 12)
                                }

                                ForEach(store.messages) { msg in
                                    ChatBubbleView(message: msg)
                                        .id(msg.id)
                                }

                                if isTyping {
                                    TypingBubble()
                                }
                            }
                            .padding(.horizontal, 16)
                            .padding(.bottom, 8)
                        }
                        .onChange(of: store.messages.count) { _, _ in
                            if let last = store.messages.last {
                                withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                            }
                        }
                    }

                    Divider().background(bgOverlay)

                    // ── Input bar
                    HStack(spacing: 8) {
                        TextField("Type your message...", text: $inputText, axis: .vertical)
                            .lineLimit(1...5)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 10)
                            .background(bgSurface2)
                            .cornerRadius(22)
                            .overlay(
                                RoundedRectangle(cornerRadius: 22)
                                    .strokeBorder(inputFocused ? cyanAccent : bgOverlay, lineWidth: 1.5)
                            )
                            .foregroundColor(textPrimary)
                            .tint(cyanAccent)
                            .focused($inputFocused)
                            .accessibilityIdentifier("coachInput")

                        // Send
                        Button {
                            sendMessage()
                        } label: {
                            Image(systemName: "arrow.up")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundColor(inputText.isEmpty ? textMuted : bgBase)
                                .frame(width: 40, height: 40)
                                .background(inputText.isEmpty ? bgSurface2 : cyanAccent)
                                .clipShape(Circle())
                        }
                        .disabled(inputText.trimmingCharacters(in: .whitespaces).isEmpty)

                        // Voice
                        Button {
                            // voice input handled by parent
                        } label: {
                            Image(systemName: "mic.fill")
                                .font(.system(size: 18))
                                .foregroundColor(cyanAccent)
                                .frame(width: 40, height: 40)
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    // Keep the input above whichever is taller: the floating tab
                    // bar, or the keyboard (which covers the tab bar while shown).
                    .padding(.bottom, max(bottomBarInset, keyboardHeight))
                    .background(bgSurface)
                }
                .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { note in
                    let frame = note.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? CGRect
                    withAnimation(.easeOut(duration: 0.25)) { keyboardHeight = frame?.height ?? 0 }
                }
                .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
                    withAnimation(.easeOut(duration: 0.25)) { keyboardHeight = 0 }
                }
            }
            .navigationTitle("ChiefMunch AI Coach")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(bgSurface, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
        }
    }

    private func sendMessage() {
        let text = inputText.trimmingCharacters(in: .whitespaces)
        guard !text.isEmpty else { return }
        inputText = ""
        isTyping = true
        Task {
            await store.send(text, foodStore: foodStore, profileStore: profileStore, storeManager: storeManager, healthKit: healthKit, weightStore: weightStore)
            isTyping = false
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Chat Bubble
// ─────────────────────────────────────────────────────────────

private struct ChatBubbleView: View {
    let message: ChatMessage

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            if !message.isFromUser {
                // Chef "C" avatar
                ZStack {
                    Circle().fill(cyanAccent).frame(width: 36, height: 36)
                    Text("C")
                        .font(.system(size: 18, weight: .black))
                        .foregroundColor(Color(hex: 0x09090B))
                }

                // AI bubble — cyan fill, dark text
                Text(message.content)
                    .font(.system(size: 15))
                    .foregroundColor(Color(hex: 0x09090B))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(cyanAccent)
                    .clipShape(
                        UnevenRoundedRectangle(
                            topLeadingRadius: 4,
                            bottomLeadingRadius: 18,
                            bottomTrailingRadius: 18,
                            topTrailingRadius: 18
                        )
                    )
                    .frame(maxWidth: 260, alignment: .leading)

                Spacer(minLength: 48)

            } else {
                Spacer(minLength: 48)

                // User bubble — dark surface, light text
                Text(message.content)
                    .font(.system(size: 15))
                    .foregroundColor(textPrimary)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(bgSurface2)
                    .clipShape(
                        UnevenRoundedRectangle(
                            topLeadingRadius: 18,
                            bottomLeadingRadius: 18,
                            bottomTrailingRadius: 4,
                            topTrailingRadius: 18
                        )
                    )
                    .frame(maxWidth: 260, alignment: .trailing)
            }
        }
        .frame(maxWidth: .infinity, alignment: message.isFromUser ? .trailing : .leading)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Typing indicator
// ─────────────────────────────────────────────────────────────

private struct TypingBubble: View {
    @State private var phase = 0

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            ZStack {
                Circle().fill(cyanAccent).frame(width: 36, height: 36)
                Text("C").font(.system(size: 18, weight: .black)).foregroundColor(Color(hex: 0x09090B))
            }

            HStack(spacing: 5) {
                ForEach(0..<3) { i in
                    Circle()
                        .fill(Color(hex: 0x09090B).opacity(phase == i ? 1 : 0.4))
                        .frame(width: 7, height: 7)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .background(cyanAccent)
            .clipShape(
                UnevenRoundedRectangle(topLeadingRadius: 4, bottomLeadingRadius: 18,
                                       bottomTrailingRadius: 18, topTrailingRadius: 18)
            )

            Spacer()
        }
        .onAppear {
            Timer.scheduledTimer(withTimeInterval: 0.4, repeats: true) { _ in
                phase = (phase + 1) % 3
            }
        }
    }
}

private extension Date {
    var chatDateLabel: String {
        let f = DateFormatter()
        f.dateFormat = "EEEE, h:mm a"
        return f.string(from: self)
    }
}
