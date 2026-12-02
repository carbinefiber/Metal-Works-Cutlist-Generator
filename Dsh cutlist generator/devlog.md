# DevLog — HVAC Field Cutlist Generator

---

## Project Overview

- **App:** HVAC Field Cutlist Generator — a mobile-friendly Progressive Web App for HVAC fabrication technicians
- **Purpose:** Measure ductwork on-site, input dimensions with real-time 3D preview, generate printable cutlists, work offline
- **Tech Stack:** Vanilla JavaScript, Three.js r128 (isometric 3D preview), CSS2DRenderer for labels, localStorage persistence
- **URL:** http://localhost:4000
- **Current Version:** 0.3.0-dev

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

### 2026-12-01 — Side B S&D/D&S Labels on 3D Model

**Goal:** Show S&D and D&S dimension labels on Side B (negative z end) when Side B has an S&D or D&S connection.

#### Label Placement
- **Side B = S&D:** Red "S" and "D" labels now appear on the **negative z face** (`center.z - size.z / 2 - labelScale`)
- **Side B = D&S:** Purple "D" and "S" labels now appear on the **negative z face** (swapped positions)
- **Rationale:** S&D/D&S labels should appear on whichever side (A or B) has the connection, not just Side A

---

### 2026-12-01 — Scaled 3D Label Offsets

**Goal:** Labels stay close to the duct edge regardless of duct size (small ducts weren't showing labels near the edge, large ducts had labels floating far away).

#### Scaling Algorithm
- **Chosen:** `labelScale = clamp(Math.round(minDim * 0.25), 2, 12)` where `minDim` is the smallest of H, W, L
- A 4" duct → 2px offset (minimum), a 16" duct → 4px, a 32" → 8px, a 72" → 12px (maximum)
- **Rationale:** Proportional offsets keep labels visually tight against the duct at any scale

#### Applied to
- Blue dimension labels (H, W, L)
- Red/Purple S&D/D&S connection labels
- Green A/B opening labels
- White "Raw" labels

---

### 2026-12-01 — "Clear All" Form Button

**Goal:** One-click reset of all form fields to their default values.

#### Button Added
- Positioned to the right of "Add to Cutlist" button
- Resets dimensions to `"0"`, quantity to `1`, connections to `"none"`, label to auto, notes to empty
- Clears AppState.currentDuct back to defaults
- Re-renders 3D preview and status badge after reset

---

### 2026-12-01 — Status Badge Verification Updates

**Goal:** Improve verification to require all fields filled and list all pending items in the badge.

#### Validation Fields
- **Dimensions** — all 3 must be non-zero and within range
- **Side A connection** — must be active (not "none")
- **Side B connection** — must be active (not "none")
- **Quantity** — must be ≥ 1
- Notes and label excluded from badge verification (optional fields)

#### Badge Display
- Green: `✓ Valid - Ready to add` when all required fields pass
- Red: `✗ Invalid — Dimensions, Side A connection, Side B connection, Quantity` listing all pending items
- Badge now updates in real-time on any field change (connection selects, quantity, notes)

#### Bug Fix
- Connection select and quantity event handlers now call `UI.updatePreview()` to refresh the badge
- Previously the badge only updated when a dimension changed, so selecting "Flange-Out" on both sides wouldn't refresh the validation state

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

*Last updated: 2026-12-02*
