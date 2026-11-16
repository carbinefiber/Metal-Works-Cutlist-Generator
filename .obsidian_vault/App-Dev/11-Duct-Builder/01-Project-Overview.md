---
project: "Duct Builder"
status: "In Progress"
started: 2026-11-15
github: ""
docker: true
technologies: [HTML5, SVG, vanilla JS, Nginx, Docker]
---

# [[Duct Builder]]

## Goal

Single-file HTML app for HVAC professionals to visualize straight rectangular duct pieces in plan view. Users input Width × Height × Length, add multiple pieces that chain end-to-end horizontally, save named runs, and generate cut lists in format `(B) 20"/14"-40"`.

## Architecture

- **Frontend:** Single HTML file with vanilla JS, SVG rendering for plan view
- **Storage:** `localStorage` for saved runs
- **Deployment:** Nginx container (port 9092) on WSL2 Docker
- **Access:** Local network at `http://<WSL2_IP>:9092`

```
User (mobile browser) → WSL2 Docker Nginx (:9092) → index.html (vanilla JS/SVG)
                                                      ↓
                                                   localStorage (saved runs)
```

## Key Decisions

| Decision | Rationale |
|----------|-----------|
| Plan view = Width × Length (top-down) | User explicitly rejected ASHRAE-style front view; wanted true plan/top view |
| Horizontal chaining | Pieces chain end-to-end along length axis in plan view |
| Auto-labels A, B, C... | Automatic letter labels with leader lines on SVG |
| Cut list format `(X) W"/H"-L"` | User's preferred shorthand for fabrication |
| localStorage for saves | No backend needed; simple and persistent per-browser |
| Port 9092 | Port 9090 blocked by unknown service on OMV |

## References

- [[03-Session-Log]]
- [[04-Decision-Log]]
