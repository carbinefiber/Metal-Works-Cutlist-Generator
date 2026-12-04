# DevLog — HVAC Field Cutlist Generator

---

## Project Overview

- **App:** HVAC Field Cutlist Generator — a mobile-friendly Progressive Web App for HVAC fabrication technicians
- **Purpose:** Measure ductwork on-site, input dimensions with real-time 3D preview, generate printable cutlists, work offline
- **Tech Stack:** Vanilla JavaScript, Three.js r128 (isometric 3D preview), CSS2DRenderer for labels, localStorage persistence
- **URL:** http://localhost:3000
- **Current Version:** 0.4.0-dev

---

## File Structure

```
Dsh cutlist generator/
├── Dsh cutlist generator/
│   ├── dev-server/
│   │   ├── index.html        # Main HTML structure (419 lines)
│   │   ├── styles.css        # All CSS styling (1222 lines)
│   │   ├── app.js            # Core application logic (2662 lines)
│   │   ├── server.js         # Node.js HTTP dev server (port 3000)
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
- **Export** — **Full-Screen Print Preview** (scrollable preview with sort/filter controls, print-optimized CSS), CSV download
- **Print Preview** — Full-screen modal showing sorted/filtered cutlist items; supports sorting by chronological order, type, width, height, or length (ascending/descending); supports filtering by type, width, height, or length; live item count display; **paper-size scaling view** (Letter, A4, A5, Legal) toggle for preview as if printed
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
- [ ] Print preview — improve print dialog handling on Android/iOS browsers

---

### 2026-12-02 — Full-Screen Print Preview with Sort and Filter

**Goal:** Replace the native Android print modal with a custom full-screen, scrollable print preview page with sorting and filtering controls.

#### Features Added
- **Print Preview Modal** — Full-screen overlay replacing `window.print()` modal; shows all cutlist items with project info, date, and item details
- **Sort Controls** — Two dropdowns: `sort by` (chronological, type, width, height, length) and `sort direction` (ascending/descending)
- **Filter Controls** — Two dropdowns: `filter by` (type, width, height, length) and `filter value` (populated dynamically from available values), plus a Clear button
- **Item Count** — Shows `"X of Y items"` indicating how many pass the active filter
- **Title Updates** — Header title updates to show active sort/filter combinations (e.g., "Print Preview — Type ↓")
- **Print-Optimized CSS** — `@media print` rules hide header, toolbar, and buttons; show only cutlist content with proper page-break handling
- **Project Info Display** — Shows project title, job number, material in the preview header (when a project is active)

#### Technical Implementation
- **PrintPreview Module** — New module in `app.js` with `open()`, `close()`, `render()`, `print()` methods
- **Sort Logic** — `getPreviewItems()` applies sorting in-memory (chronological keeps add order, type sorts alphabetically, width/height/length sort numerically)
- **Filter Logic** — `getFilterValues()` extracts unique values for the current filter type; filter values populated as dropdown options
- **Event Handlers** — Sort/filter dropdown changes trigger `render()` in real-time; Clear button resets all filters
- **CSS** — Flex layout with fixed header/toolbar and independently scrollable content area; print CSS hides non-print elements
- **Integration** — Both the hamburger menu "🖨️ Print" button and the cutlist "📤 Export" button now open the print preview instead of triggering `window.print()`

#### Files Modified
- `index.html` — Added print preview modal HTML structure (~70 lines)
- `styles.css` — Added print preview modal CSS + print-optimized styles (~120 lines)
- `app.js` — Added PrintPreview module (~130 lines), event handlers (~50 lines)

#### Design Decisions

| Feature | Decision | Reasoning |
|---------|----------|-----------|
| Sort/filter scope | Preview-only (doesn't modify cutlist) | Sort/filter are for viewing/printing; actual data order stays unchanged |
| Filter granularity | Whole-inch values only | Simpler UX for field use; fractional values would create too many options |
| Sort options | Chronological, type, width, height, length | Covers all common field sorting needs |
| Print behavior | `window.print()` after modal is displayed | Browser's native print dialog handles PDF generation; print CSS ensures clean output |
| Layout | Fixed header + toolbar, scrollable content | Keeps sort/filter controls visible at all times while scrolling through items |

---

### 2026-12-02 — Print Preview Bug Fixes

**Goal:** Fix bugs in the print preview's sort/filter functionality and make notes optional.

#### Issues Fixed

1. **Filter Value Dropdown Text Bug** — The `updateFilterDropdown()` method had a ternary expression that checked `v === 'type'` (where `v` is the actual value like "Straight Duct") instead of checking `this.filterBy === 'type'`. This caused incorrect filter value display text. Replaced with a proper if/else block that formats the label based on `this.filterBy`.

2. **Filter Value Dropdown State Sync** — When switching `filterBy` from a specific value to "none", the filter value dropdown was not resetting to "All". Now it explicitly sets `filterValueSelect.value = 'all'` and calls `updateFilterDropdown()` to rebuild options.

3. **Title Update Logic** — Improved the title display to show proper filter labels (e.g., "Width: 16\" W") instead of raw filter values.

4. **Notes Validation** — Notes field is now optional (was incorrectly requiring notes to be filled).

5. **Ruler Modal Display Bug** — The ruler modal HTML had `display:none` specified twice in the inline style, which could cause display issues. Removed the duplicate.

6. **Chronological Sort After Filter** — Added clarification that chronological sorting preserves original add order even after filtering.

---

### 2026-12-02 — Tailscale Network Access

**Goal:** Make the dev server accessible over Tailscale for remote testing on mobile devices.

#### Changes Made
- Created `server4000.js` — standalone Node.js dev server on port 4000
- Server binds to `0.0.0.0` (all interfaces) instead of `127.0.0.1` (localhost only)
- Port 3000 server remains unchanged (localhost only)

#### Access URLs

| Method | URL |
|--------|-----|
| Local | http://127.0.0.1:4000 |
| Tailscale | http://100.123.174.17:4000 |

Any device on your Tailscale network can now access the app over the wire.

---

## How to Run

```bash
# Port 4000 — accessible locally and over Tailscale (bound to 0.0.0.0)
cd "Dsh cutlist generator/Dsh cutlist generator/dev-server"
node server4000.js

# Port 3000 — localhost only (bound to 127.0.0.1)
cd "Dsh cutlist generator/Dsh cutlist generator/dev-server"
node server.js

# Or use Python
cd "Dsh cutlist generator/Dsh cutlist generator/dev-server"
python -m http.server 4000

# Or VS Code Live Server
# Right-click index.html → "Open with Live Server"
```

Visit: **http://127.0.0.1:4000** (local) or **http://100.123.174.17:4000** (Tailscale)

---

---

### 2026-12-02 — Paper-Size Scaling Print Preview

**Goal:** Let users view the print preview scaled to actual paper proportions (as if printed), while keeping sort/filter controls active.

#### Features Added
- **Paper Size Selector** — Dropdown with 4 paper sizes: Letter (8.5×11"), A4 (210×297mm), A5 (148×210mm), Legal (8.5×14")
- **Scale to Paper Toggle** — Button switches between mobile scroll view and paper-scale view; the paper page is scaled to fit the viewport while maintaining its aspect ratio
- **Paper-Sized Preview** — White "page" with shadow, scaled proportionally so items appear as they would on real paper
- **Automatic Scaling** — Calculates optimal scale factor to fit the page in the viewport while maintaining aspect ratio (scales down to fit, never up)
- **Sort & Filter Preserved** — All existing sort (chronological, type, width, height, length) and filter (by type, width, height, length) controls work identically in both views

#### Technical Implementation
- **PrintPreview.pageSize** — Tracks selected paper size ('letter', 'a4', 'a5', 'legal')
- **PrintPreview.paperSizes** — Object mapping paper names to dimensions in pixels (72 DPI)
- **PrintPreview.updatePaperScaling()** — Calculates scale factor based on viewport size and paper dimensions, applies `transform: scale()` to the paper page
- **Paper wrapper** — New `#print-paper-wrapper` element with `#print-paper-page` that renders items at paper proportions
- **Toggle button** — `#btn-toggle-paper-scale` switches between scroll view and paper-scale view

#### Files Modified
- `index.html` — Added paper size dropdown, toggle button, and paper wrapper HTML structure
- `styles.css` — Added `.print-paper-wrapper`, `.print-paper-page`, and `.print-paper-content` styles
- `app.js` — Added paper size state, toggle handler, scaling logic to `PrintPreview` module

#### Design Decisions

| Feature | Decision | Reasoning |
|---------|----------|-----------|
| Toggle vs auto-detect | Explicit toggle button | Users may want to switch between views; auto-detection would be confusing |
| Paper sizes | Letter, A4, A5, Legal | Covers all common international paper formats |
| Scaling approach | CSS transform scale() | Preserves aspect ratio, performs well on mobile |
| Scale limit | Math.min(scaleX, scaleY, 1) | Never scale up beyond 1× to avoid pixelation |

---

### 2026-12-02 — Full-Screen Print Preview with Scale Control & Fraction-Style Connections

**Goal:** Replace `window.print()` with a custom full-screen print preview modal with sorting, filtering, scale control, and improved connection display.

#### Features Added
- **Print Preview Modal** — Full-screen overlay with header (Close/Print buttons), sort/filter toolbar, and scrollable cutlist content
- **Sort Controls** — Chronological, type, width, height, length with ascending/descending direction
- **Filter Controls** — Filter by type, width, height, or length with dynamic value options and Clear button
- **Scale Control** — Dropdown with presets (30%, 40%, 50%, 75%, 100%, 125%, 150%, 200%) and Reset button; applies CSS transform scale to cutlist items container
- **Fraction-Style Connections** — When both Side A and Side B have connections, displays as vertical fraction with horizontal divider (e.g., "S&D / D&S")
- **Quantity First** — Reordered display: Qty → Dimensions → Connections
- **Compact Layout** — Reduced typography and spacing throughout (font sizes down to 8px, tight padding)
- **Skip Flange Text** — S&D and D&S connections no longer show "(1\" flange)" text
- **Dimension Format** — Changed from `20"×10"×40"` to `20"/10"-40"` format

#### Edit Item Modal
- **Simplified Modal** — Standalone modal for editing cutlist items without switching to Input screen
- **Fraction Ruler Support** — Each dimension input has a 📏 fraction ruler button
- **Smart Flange Fields** — Flange size inputs appear only when Flange-Out or Flange-In is selected
- **Save Button** — Saves changes back to the cutlist item and re-renders

#### Technical Implementation
- **PrintPreview Module** — `getPreviewItems()`, `getFilterValues()`, `updateFilterDropdown()`, `render()`, `open()`, `close()`, `print()` methods
- **Scale Application** — CSS `transform: scale()` on `#print-cutlist-items` with `transformOrigin: top center` and width compensation
- **Fraction Layout** — Inline-block container with `display: inline` span elements for top/bottom connections and `/` separator
- **Edit Modal** — New `#edit-item-modal` with form fields, event handlers, and `saveEditedItem()` method
- **Dimension Fix** — `updateFields()` now correctly reads from `dimensionsObj` instead of string-formatted `dimensions`

---

### 2026-12-02 — Bug Fixes & Polish

**Issues Fixed**
1. **Print preview layout** — Dimensions no longer stretch across entire row (`flex: 0 0 auto`)
2. **Fraction alignment** — Changed from `display: block` to `display: inline-block` for proper inline flow
3. **S&D/D&S capitalization** — Fixed to show "S&D" instead of "Sd" via explicit check in `formatSide()`
4. **Edit item modal** — Fixed to populate from `item.dimensionsObj` instead of string-formatted `item.dimensions`
5. **Main UI dimension inputs** — Fixed `updateFields()` to read from `dimensionsObj` object instead of `dimensions` string
6. **Divider thickness** — Reduced to `0.5px` (browser minimum) for clean fraction line
7. **Scale default** — Changed from 75% to 30% for maximum content density

---

### 2026-12-03/04 — Print UI Redesign & Print Preview Fixes

**New Features**
- **Custom print modal** — Replaced native print button with clean modal offering 3 options: Print, Save as PDF, Export CSV
- **Flange display format** — Changed from "Flange Out (1" flange)" to "1" Flange Out" — size first, no leading quote
- **Raw connection fix** — Raw connections no longer show "(1" flange)" text
- **Print preview layout** — Duct detail cards left-aligned (not centered), project header centered at top
- **Blue header hidden** — `.print-preview-header` blue bar removed from print preview UI
- **Print button added** — 🖨️ Print button on toolbar next to item count

**Print Preview Fixes**
- **Missing `@media print` closing brace** — First `@media print` block was missing `}`, causing all subsequent CSS to be incorrectly inside it
- **`#print-page` wrapper removed** — Header and cutlist items now direct siblings in `.print-preview-content`
- **Scale transform removed in print** — `transform: scale()` on cutlist wrapper no longer causes page splits in print output
- **Print document container** — Print uses a dedicated `#print-document` div with clean HTML, avoiding page break issues

---

*Last updated: 2026-12-04*
