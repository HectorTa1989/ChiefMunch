# ChiefMunch Design System — Obsidian Cyan
# Extracted from ChiefMunch_FudAI_stitch.zip · DESIGN.md + screen analysis

## North Star
"Precision in Darkness" — developer-grade dark UI, cyan neon accents, high contrast.

## Color Palette

### Backgrounds (Zinc-based near-blacks)
| Token             | Hex       | Usage                          |
|-------------------|-----------|--------------------------------|
| `bg_base`         | `#09090b` | App background (true near-black) |
| `bg_surface`      | `#0c0c0f` | Cards, sheets                  |
| `bg_surface_2`    | `#141418` | Elevated cards, selected state |
| `bg_surface_3`    | `#1a1a1f` | Pressed / hover state          |
| `bg_overlay`      | `#27272a` | Dividers, border fills         |

### Accent — Cyan
| Token             | Hex       | Usage                                  |
|-------------------|-----------|----------------------------------------|
| `accent_primary`  | `#00d4d4` | Progress rings, active tab, CTAs       |
| `accent_glow`     | `#00ffff` | Glow effects, neon borders, highlights |
| `accent_dim`      | `#007a7a` | Inactive ring track                    |
| `accent_bg`       | `#00d4d41a` | Chip / badge backgrounds              |

### Semantic
| Token             | Hex       | Usage               |
|-------------------|-----------|---------------------|
| `success`         | `#34d399` | Positive indicators |
| `error`           | `#ef4444` | Errors only         |
| `warning`         | `#f59e0b` | Caution             |

### Typography Colors
| Token             | Hex       |
|-------------------|-----------|
| `text_primary`    | `#fafafa` |
| `text_secondary`  | `#a1a1aa` |
| `text_muted`      | `#52525b` |
| `text_accent`     | `#00d4d4` |

## Typography
- Font family: **System default** (Geist-alike via system sans-serif)
- Headings: Bold/ExtraBold, letter-spacing −0.02em
- Body: Medium, standard spacing
- Monospace (data/numbers): System mono

## Component Specs

### Cards
- Background: `bg_surface` (`#0c0c0f`)
- Border: `1px solid #27272a`
- Corner radius: `12dp/pt`
- No shadow — border-based elevation

### Active/Selected Cards
- Background: `bg_surface_2` (`#141418`)
- Border: `1px solid #00d4d4` with cyan glow

### Buttons — Primary (CTA)
- Fill: `#00d4d4` solid
- Text: `#09090b` (dark on cyan)
- Corner radius: `100dp` (pill/full-round)
- Height: `56dp`

### Buttons — Secondary
- Fill: transparent
- Border: `1px solid #00d4d4`
- Text: `#00d4d4`

### Progress Bar
- Track: `#1a1a1f`
- Fill: `#00d4d4` (can add glow shimmer)
- Corner radius: `100dp` (pill)
- Height: `8dp`

### Macro Rings (circular progress)
- Track color: `#1a1a1f`
- Progress color: `#00d4d4`
- Glow: `#00d4d440` shadow at 8dp radius
- Label inside: percentage, bold
- Size: `80×80dp`

### Week Strip / Date Selector
- Selected day: `#00d4d4` circle background, `#09090b` text
- Today (unselected): `#00d4d4` outline, `#00d4d4` text
- Other days: `#a1a1aa` text

### Chat Bubbles
- AI bubble (left): fill `#00d4d4`, text `#09090b` (dark)
- User bubble (right): fill `#1a1a1f`, text `#fafafa`
- AI avatar: cyan "C" chef-hat logo

### Food Log Meal Sections
- Section header: `#00d4d4` text, Bold
- Calorie amount (right): `#00d4d4`
- Row background: `#0c0c0f`
- Row separator: `1px solid #27272a`

### Bottom Navigation Bar
- Background: `#09090b` (same as bg)
- Active tab: `#00d4d4` icon + label
- Inactive: `#52525b`
- No elevation/shadow

### Camera UI
- Scan frame corners: `#00d4d4` neon brackets (corner-only, not full border)
- Capture button: `#00d4d4` circle with white inner
- Control buttons: `#1a1a1f` circle background, `#fafafa` icon

### AI Detection Labels (overlay on camera)
- Background: `rgba(0,212,212,0.85)` frosted cyan
- Text: `#09090b`
- Corner radius: `8dp`
- Has chef-hat icon prefix

## Spacing Scale
4 · 8 · 12 · 16 · 20 · 24 · 32 · 48

## Screen Inventory (from stitch)
1. **Home Dashboard** — week strip, calorie card, 3 macro rings, FAB (+)
2. **Camera/Scanner** — neon scan frame, capture button, flashlight + manual entry
3. **AI Photo Scanner Active** — food detection overlays with confidence %
4. **Log Food Options Sheet** — bottom sheet: Photo / Barcode / Voice / Search / Recent
5. **AI Meal Summary** — full-screen result: kcal big number, macro bars, Confirm & Log
6. **Review & Log Food** — food image + portion slider + macro grid + Log Meal button
7. **Daily Food Log History** — meal sections (Breakfast/Lunch/Dinner/Snacks) with food rows + macros
8. **AI Coach Chat** — dark chat, cyan AI bubbles, dark user bubbles, input bar
9. **Progress & Insights** — time filter tabs, weight line chart, calorie bar chart
