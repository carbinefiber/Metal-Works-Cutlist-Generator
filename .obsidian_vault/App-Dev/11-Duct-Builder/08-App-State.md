---
project: "Duct Builder"
status: "In Progress"
updated: 2026-11-15
---

# Duct Builder — App State

## Current State

- **Single HTML file** with vanilla JS, SVG rendering, no build step
- **3 tabs:** Build, Saved Runs, Cut List
- **Auto-labeling:** Pieces labeled A, B, C... with SVG leader lines
- **Cut list format:** `(B) 20"/14"-40"` — label, width, height, length
- **Persistence:** `localStorage` for saved runs
- **File size:** ~15 KB

## Deployment

- **Container:** `duct-catalog` on WSL2 Docker
- **Port:** 9092
- **URL:** `http://172.26.23.147:9092`
- **Image:** `duct-catalog-duct-catalog` (rebuilt with --no-cache)
- **File:** `~/.obsidian_vault/App-Dev/11-Duct-Builder/` (Obsidian notes)
- **Code:** `/home/carbinefiber47/duct-catalog/` (WSL2)

## State Change Log

### 2026-11-15
- **Checkpoint: Save/run tabs, auto-labels, cut list**
- Added 3-tab UI (Build, Saved Runs, Cut List)
- Auto-labels A, B, C... with SVG leader lines
- localStorage save/load for named runs
- Cut list page with `(X) W"/H"-L"` format
- Rebuilt Docker image and deployed on port 9092

### 2026-11-15
- **Initial plan view rendering**
- Removed ASHRAE complexity
- Plan view = Width × Length (top-down)
- Horizontal end-to-end chaining
- Docker container on port 9090 (later moved to 9092)
