---
project: "Duct Builder"
status: "In Progress"
updated: 2026-11-15
---

# Duct Builder — Decision Log

| Date | Decision | Rationale | Alternatives Considered | Status |
|------|----------|-----------|------------------------|--------|
| 2026-11-15 | Plan view = top-down (Width × Length) | User explicitly rejected ASHRAE-style front view | Front view (Width × Height) | ✅ |
| 2026-11-15 | Horizontal end-to-end chaining | Pieces connect along length axis in plan view | Vertical stacking | ✅ |
| 2026-11-15 | Auto-labels A, B, C... with SVG leader lines | Automatic identification without manual input | Manual label input | ✅ |
| 2026-11-15 | Cut list format `(X) W"/H"-L"` | User's fabrication shorthand | CSV export, table format | ✅ |
| 2026-11-15 | localStorage for saved runs | No backend needed, persistent per-browser | Server-side database | ✅ |
| 2026-11-15 | Port 9092 (not 9090) | Port 9090 on OMV served stale content from unknown source | Port 9090, 9091 | ✅ |
| 2026-11-15 | Single-tab 3-view UI (Build/Saved/CutList) | Simple navigation without new pages | Multiple HTML pages, URL routing | ✅ |
