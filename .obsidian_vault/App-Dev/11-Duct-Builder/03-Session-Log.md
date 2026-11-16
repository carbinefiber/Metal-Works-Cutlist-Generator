---
project: "Duct Builder"
status: "In Progress"
updated: 2026-11-15
---

# Duct Builder — Session Log

## Session History

### Session: 2026-11-15 21:35 — Checkpoint: Save/run tabs, auto-labels, cut list

### Background
User confirmed the plan view app was good after multiple iterations. Requested new features: save named runs, open in different tabs, auto-label ducts, and a cut list page.

### What was done
- Rewrote `index.html` with 3-tab UI: Build, Saved Runs, Cut List
- Added auto-labeling: pieces get letters A, B, C... with leader lines on SVG
- Added save functionality: name a run, store in `localStorage`
- Added Saved Runs list: Open, Cut List, Delete buttons per saved run
- Added Cut List page: shows each piece as `(B) 20"/14"-40"` format with totals
- Rebuilt Docker image and redeployed on port 9092 (port 9090 blocked)

### Status
- ✅ Plan view rendering (Width × Length, horizontal chaining)
- ✅ Auto-labeling with SVG labels
- ✅ Save/load runs via localStorage
- ✅ Cut list display
- ✅ Docker container on port 9092
- ⚠️ Port 9090 conflict unresolved — deployed on 9092

--- END OF SESSION LOG ---
