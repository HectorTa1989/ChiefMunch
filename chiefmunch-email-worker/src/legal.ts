/**
 * Public legal pages linked from the app and both store listings.
 *
 * Google Play and the App Store each require a reachable privacy policy URL,
 * and the App Store requires Terms of Use for auto-renewing subscriptions.
 * Keep the privacy text in step with the in-app screens:
 *   Android: android/app/src/main/java/com/hectorta/chiefmunch/ui/privacy/PrivacyPolicyActivity.kt
 *   iOS:     ios/ChiefMunch/Views/PlusPaywallView.swift (LegalLinks — iOS links to these pages)
 */

const UPDATED = "16 September 2026";

type Section = [heading: string, paragraphs: string[]];

const PRIVACY: Section[] = [
  ["Summary", [
    "ChiefMunch has no accounts, no advertising, no analytics SDKs and no third-party tracking. Your food log lives on your phone. We never sell or share personal data.",
  ]],
  ["What leaves your device", [
    "When you analyse a meal by photo, voice or text, that photo or text is sent to an AI provider to be analysed. Unless you supplied your own API key, it goes through our processing service to Google Gemini or Cloudflare Workers AI; with your own key, it goes directly to the provider you chose. Either way it is processed under that provider's terms. We do not keep the photos or text on our service.",
    "Barcode lookups query Open Food Facts. Nutrition lookups query USDA FoodData Central and FatSecret.",
  ]],
  ["What stays on your device", [
    "Your food log, weight and body-fat history, goals, profile and Coach chat history are stored only on your device. There is no account system and no server-side copy of your log. Uninstalling the app deletes it, apart from any copy in your own device backup.",
  ]],
  ["Usage limits", [
    "To enforce daily limits on AI requests that run on our service, we count requests per day against a random app identifier and a one-way hash of your network address that changes daily. We never store your IP address itself. These counters are deleted automatically within three days. Requests you make with your own API key go straight to that provider and are not counted.",
  ]],
  ["Subscriptions", [
    "Purchases are processed by Google Play or the App Store and managed by RevenueCat, which receives a random app user ID and your purchase history to confirm your subscription. We never see your payment details. Our AI service checks that same random ID with RevenueCat to apply your plan's limits.",
  ]],
  ["Health Connect and Apple Health", [
    "If you turn on Health Connect (Android) or Apple Health (iOS), ChiefMunch reads steps, sleep, active calories, weight and body fat to inform your targets and Coach, and writes back nutrition, weight and body fat you log in the app. Health data is used only to provide these features. It is never stored on our servers, never used for advertising or marketing, and never sold. You can revoke access at any time in Health Connect or the Health app.",
    "When you ask the Coach a question, today's totals (steps, sleep hours and active calories) are included in that question so the answer can take them into account. Like any Coach message, that goes to the AI provider — through our processing service unless you use your own API key — and is not kept.",
  ]],
  ["Location", [
    "Only if you choose to add restaurant context and grant location access: your current position is looked up with the device's geocoding service to find the restaurant you are at, and that restaurant's name is sent with your meal to the AI provider. Coordinates are not stored and are never sent to our servers. The feature is optional.",
  ]],
  ["Email logging (optional)", [
    "If you forward receipts to your personal ChiefMunch address, we extract the food items and hold them on our service until the app fetches them, for at most seven days, then delete them.",
  ]],
  ["API keys", [
    "Any API key you enter is encrypted on your device and sent only to the provider it belongs to. We never receive it.",
  ]],
  ["Children", [
    "ChiefMunch is not directed at children under 13 and we do not knowingly collect their data.",
  ]],
  ["Your choices and deletion", [
    "Because your data is stored on your device, you can delete all of it at any time with Settings → Clear All Data, or by uninstalling the app. Usage counters expire on their own within three days. To stop sharing health data, revoke access in Health Connect or the Health app.",
  ]],
  ["Changes", [
    "If this policy changes, the updated version will be posted here with a new date.",
  ]],
  ["Contact", [
    "Questions about privacy: use the support email address listed on ChiefMunch's Google Play or App Store page.",
  ]],
];

const TERMS: Section[] = [
  ["Agreement", [
    "By using ChiefMunch you agree to these terms. If you downloaded the app from the Apple App Store, Apple's standard Licensed Application End User License Agreement also applies (https://www.apple.com/legal/internet-services/itunes/dev/stdeula/).",
  ]],
  ["Not medical advice", [
    "ChiefMunch provides AI-generated estimates of calories and nutrients for general wellness tracking. Estimates can be wrong, sometimes substantially. The app and its Coach do not provide medical, dietary or clinical advice and are not a substitute for a qualified professional. Consult a doctor or dietitian before making significant changes to your diet, especially if you have a medical condition, are pregnant, or have a history of disordered eating.",
  ]],
  ["ChiefMunch Plus", [
    "ChiefMunch Plus is an auto-renewing subscription purchased through Google Play or the App Store. Payment is charged to your store account at confirmation of purchase. The subscription renews automatically at the same price and period unless cancelled at least 24 hours before the end of the current period. If a free trial is offered, you will be charged when it ends unless you cancel before then; any unused part of a trial is forfeited when you subscribe.",
    "You can manage or cancel at any time in the app (Settings → ChiefMunch Plus) or in your Google Play or App Store subscription settings. Refunds are handled by the store under its policies.",
    "Plus includes higher daily AI limits than the free tier. Limits exist to keep the service sustainable and may be adjusted; we will not reduce them below what the paywall states during a paid period.",
  ]],
  ["Using your own API key", [
    "You may connect your own account with a supported AI provider instead of subscribing. You are responsible for that account, its costs and its terms of service. Requests made with your key go directly to that provider.",
  ]],
  ["Acceptable use", [
    "Do not attempt to bypass usage limits, reverse-engineer our service to obtain AI access outside the app, or use the service to send unlawful or abusive content.",
  ]],
  ["Availability and warranty", [
    "The app and service are provided \"as is\" without warranties of any kind. Third-party AI and nutrition services may be unavailable or change. To the extent permitted by law, we are not liable for indirect or consequential damages arising from use of the app.",
  ]],
  ["Changes", [
    "We may update these terms; the updated version will be posted here with a new date.",
  ]],
  ["Contact", [
    "Use the support email address listed on ChiefMunch's Google Play or App Store page.",
  ]],
];

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function render(title: string, sections: Section[]): string {
  const body = sections
    .map(
      ([heading, paragraphs]) =>
        `<h2>${escapeHtml(heading)}</h2>\n` +
        paragraphs.map((p) => `<p>${escapeHtml(p)}</p>`).join("\n"),
    )
    .join("\n");
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${escapeHtml(title)} · ChiefMunch</title>
<style>
  :root { color-scheme: light dark; }
  body { font: 16px/1.6 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
         max-width: 44rem; margin: 0 auto; padding: 2rem 1.25rem 4rem; }
  h1 { font-size: 1.9rem; margin-bottom: .25rem; }
  h2 { font-size: 1.15rem; margin-top: 2rem; }
  .updated { opacity: .7; margin-top: 0; }
</style>
</head>
<body>
<h1>ChiefMunch ${escapeHtml(title)}</h1>
<p class="updated">Last updated ${UPDATED}</p>
${body}
</body>
</html>`;
}

const PAGES: Record<string, string> = {
  "/privacy": render("Privacy Policy", PRIVACY),
  "/terms": render("Terms of Use", TERMS),
};

/** Returns the page for a legal route, or null if the path isn't one. */
export function legalPage(pathname: string): Response | null {
  const html = PAGES[pathname.replace(/\/+$/, "")];
  if (!html) return null;
  return new Response(html, {
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "public, max-age=3600",
    },
  });
}
