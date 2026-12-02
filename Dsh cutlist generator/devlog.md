# DevLog — HVAC Field Cutlist Generator

---

## Project Overview

- **App:** HVAC Field Cutlist Generator — a mobile-friendly Progressive Web App for HVAC fabrication technicians
- **Purpose:** Measure ductwork on-site, input dimensions with real-time 3D preview, generate printable cutlists, work offline
- **Tech Stack:** Vanilla JavaScript, Three.js r128 (isometric 3D preview), CSS2DRenderer for labels, localStorage persistence
- **URL:** http://localhost:4000
- **Current Version:** 0.2.0-dev

---

## File Structure

```
Dsh cutlist generator/
├── Dsh cutlist generator/
│   ├── dev-server/
│   │   ├── index.html        # Main HTML structure (348 lines)
│   │   ├── styles.css        # All CSS styling (1006 lines)
│   │   ├── app.js            # Core application logic (2186+ lines)
│   │   ├── server.js         # Node.js HTTP dev server (port 4000)
│   │   └── README.md
│   └── PROJECT_BLUEPRINT.md
├── devlog.md                 # This file
└── node_modules/
```

---

## Current Status

### ✅ Completed Features
- **Duct Input Screen** — duct type selection (6 types), dynamic dimension fields, real-time 3D isometric preview, input validation, quantity, custom label, connection type selection
- **Connection Types** — Flange, S&D, D&S, Raw, None for both Side A and Side B
- **Flange Sizing** — configurable flange size with fraction input support
- **Connection Types** — Flange-Out, Flange-In, S&D, D&S, Raw, None for both Side A and Side B (with 3D geometry for all types)
- **3D Preview** — Three.js r128, OrbitControls (rotate/zoom), CSS2DRenderer labels
- **Cutlist Management** — add/edit/delete/reorder/search items
- **Export** — printable PDF (print-optimized CSS), CSV download
- **Persistence** — localStorage auto-save after every cutlist modification
- **Project Management** — multi-project support (create, load, save, export/import JSON)
- **Fraction Ruler** — touch-friendly fraction input (16ths)
- **Mobile Responsive** — touch-friendly, landscape/portrait support
- **Offline Capable** — no server required

---

## Development Log

### 2026-12-01 — Flange-In Geometry for Side A and Side B

**Goal:** Add proper 3D flange-in geometry that renders inward-pointing flanges for both Side A and Side B connections.

#### Connection Types Updated
- **Chosen:** Rename "Flange" to "Flange-Out" and add "Flange-In" as separate option
- **Side A options:** None, Flange-Out, Flange-In, S&D, D&S, Raw
- **Side B options:** None, Flange-Out, Flange-In, S&D, D&S, Raw
- **Rationale:** Clear distinction between outward and inward flange orientations

#### Flange-In Geometry Design
- **Chosen:** 90° inward folding flanges from the duct end face
- **TOP flap:** `BoxGeometry(outerW, f, t)` positioned at `(0, H/2 - f/2, fz - t/2)` — folds DOWN 90° (inward from top)
- **BOTTOM flap:** `BoxGeometry(outerW, f, t)` positioned at `(0, -H/2 + f/2, fz - t/2)` — folds UP 90° (inward from bottom)
- **LEFT flap:** `BoxGeometry(f, outerH, t)` positioned at `(-W/2 + f/2, 0, fz - t/2)` — folds RIGHT 90° (inward from left)
- **RIGHT flap:** `BoxGeometry(f, outerH, t)` positioned at `(W/2 - f/2, 0, fz - t/2)` — folds LEFT 90° (inward from right)
- **Rationale:** Creates inward-pointing frame that mates with flange-out on adjoining duct pieces

#### Side A Flange-In (Positive Z End)
- Uses same geometry as flange-out but positioned INSIDE the duct:
  - TOP: `outerH/2 - f/2` instead of `outerH/2 + f/2`
  - BOTTOM: `-outerH/2 + f/2` instead of `-outerH/2 - f/2`
  - LEFT: `-outerW/2 + f/2` instead of `-outerW/2 - f/2`
  - RIGHT: `outerW/2 - f/2` instead of `outerW/2 + f/2`
- **Rationale:** Mirrors flange-out geometry with inward orientation

#### Side B Flange-In (Negative Z End)
- Same geometry as Side A but positioned at negative z end: `fz = -outerL / 2`
- Uses `+ t/2` offset instead of `-t/2` for inward positioning
- **Rationale:** Consistent flange-in geometry at both ends of the duct

#### Validation Enhancements
- `Utils.validateSideConnections()` now includes `'flange-in'` in valid connections list
- `Utils.getValidationErrors()` returns specific error identifiers for UI display
- Side connection validation prevents adding items without valid connections
- Specific error messages in status badge:
  - "✗ Missing — Choose Side B connection" (when only Side A is missing)
  - "✗ Missing — Choose Side A connection" (when only Side B is missing)
  - "✗ Missing — Choose both Side A and Side B connections" (when both are missing)

#### UI Integration
- Flange size input fields show for both Flange-Out and Flange-In selections
- `updateFields()` properly displays flange size input when form loads with flange type
- Status badge updates in real-time with validation state
- Add to Cutlist button disabled until all validation passes

---

### 2024-12-01 — Side A 3D Label Enhancements

**Goal:** Make the 3D model clearly show connection types and dimensions at each duct end.

#### Decision: Orange Flange Size Labels on 3D Model
- **Chosen:** Orange rounded labels (e.g., `1" FLG`) appear on the **top flap** of the duct at each end where a flange is connected
- **Alternative considered:** Labels on side faces — rejected because top position is more visible from common viewing angles
- **Position:** Side A orange label at positive z end (same as H/W labels and green "A"), Side B orange label at negative z end (same as green "B")
- **Color:** Orange `rgba(245, 158, 11, 0.95)` to distinguish from blue dimension labels and green A/B labels

#### Decision: Blue Dimension Labels Include Type Suffix
- **Chosen:** Blue labels show `10"H` and `20"W` (with the dimension type letter appended)
- **Rationale:** Makes it immediately clear which dimension is height vs width without needing a legend

#### Decision: Green A/B Labels Show for All Active Connections
- **Chosen:** Green "A" and "B" labels appear above the opening whenever Side A/Side B has **any** active connection (flange, S&D, D&S, or Raw)
- **Rationale:** Provides consistent visual reference — the user always knows which end is Side A and which is Side B regardless of connection type

#### Decision: White "Raw" Labels Near Top Edge of Opening
- **Chosen:** White rounded label with "Raw" in dark text, positioned near the **top edge of the opening** (`size.y / 2 + 3`, just above the top face)
- **Rationale:** Stays close to the actual opening so it's clearly associated with that end; white background with dark text is neutral and doesn't clash with other labels

#### Decision: Side A Flange Geometry Moved to Positive Z End
- **Chosen:** The actual blue flange **geometry** (fold-out flaps) now extends from the **positive z end** of the duct (same end as H/W labels and green "A")
- **Rationale:** The geometry should visually match the labels so the flange folds out on the same side the labels indicate

### 2026-12-01 — Flange-Out Geometry for Side A and Side B

**Goal:** Add proper 3D flange-out geometry that renders 90° outward folds for both Side A and Side B connections.

#### Side A Flange-Out (Positive Z End)
- **TOP flap:** `BoxGeometry(outerW, f, t)` positioned at `(0, outerH/2 + f/2, fz)` — folds UP 90° from top edge
- **BOTTOM flap:** `BoxGeometry(outerW, f, t)` positioned at `(0, -outerH/2 - f/2, fz)` — folds DOWN 90° from bottom edge
- **LEFT flap:** `BoxGeometry(f, outerH, t)` positioned at `(-outerW/2 - f/2, 0, fz)` — folds LEFT 90° from left edge
- **RIGHT flap:** `BoxGeometry(f, outerH, t)` positioned at `(outerW/2 + f/2, 0, fz)` — folds RIGHT 90° from right edge
- **Rationale:** Creates outward-pointing flaps that match standard flange connection geometry

#### Side B Flange-Out (Negative Z End)
- Same geometry as Side A but positioned at negative z end: `fz = -outerL / 2`
- **Rationale:** Consistent flange geometry at both ends of the duct

#### Validation Enhancements
- **Added:** `Utils.validateSideConnections(sideA, sideB)` — checks both sides have valid connections
- **Added:** `Utils.getValidationErrors()` — returns specific error identifiers for UI display
- **Added:** Side connection validation to `addCutlistItem()` — prevents adding items without valid connections
- **Added:** Specific error messages in status badge:
  - "✗ Missing — Choose Side B connection" (when only Side A is missing)
  - "✗ Missing — Choose Side A connection" (when only Side B is missing)
  - "✗ Missing — Choose both Side A and Side B connections" (when both are missing)

#### UI Integration
- Flange size input fields show when "Flange" is selected for Side A or Side B
- Status badge updates in real-time with validation state
- Add to Cutlist button disabled until all validation passes

---

## Design Decisions Summary

| Feature | Decision | Reasoning |
|---------|----------|-----------|
| Flange label position | Top flap of duct | Best visibility from isometric viewing angle |
| Flange label text | `1" FLG` format | Clear, concise, includes units |
| Flange label color | Orange `rgba(245, 158, 11, 0.95)` | Distinguishes from blue dims, green A/B |
| Dimension label format | `10"H`, `20"W` | Self-explanatory without a legend |
| Green A/B labels | Show for any active connection | Consistent visual reference across all connection types |
| Raw label position | Near top edge of opening | Tied visually to the opening, not floating |
| Raw label color | White background, dark text | Neutral, doesn't clash with other labels |
| Flange geometry side | Side A → positive z, Side B → negative z | Geometry matches where labels point |

---

## Known Issues / TODO

- [ ] No offline PWA install support yet (no manifest or service worker)
- [ ] No error boundaries — single page app with no error recovery
- [ ] Consider React for better state management (mentioned in blueprint)
- [ ] Add drag-and-drop reordering for cutlist items
- [ ] Add material type selection and gauge/thickness per item
- [ ] Improve validation rules (min/max per duct type)
- [ ] Consider React Native + react-three-fiber for true native mobile performance
- [ ] Add barcode/QR code generation for cutlist items
- [ ] Cloud backup/sync option

---

## How to Run

```bash
# Port 4000 is already running the dev server
cd "Dsh cutlist generator/Dsh cutlist generator/dev-server"
node server.js

# Or use Python
cd "Dsh cutlist generator/Dsh cutlist generator/dev-server"
python -m http.server 4000

# Or VS Code Live Server
# Right-click index.html → "Open with Live Server"
```

Visit: **http://localhost:4000**

---

*Last updated: 2024-12-01*
