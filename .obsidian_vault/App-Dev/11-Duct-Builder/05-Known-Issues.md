---
project: "Duct Builder"
status: "In Progress"
updated: 2026-11-15
---

# Duct Builder — Known Issues

## Current Issues

- **Port 9090 conflict** — Port 9090 on OMV serves stale 11,567-byte HTML from unknown source. Deployed on port 9092 instead. Root cause: unknown service/old container claiming port 9090 on OMV.
- **Port 9092 not reachable from OMV IP** — Container runs on WSL2 Docker, accessible only via WSL2 IP (`172.26.23.147:9092`). OMV IP (`192.168.1.34:9092`) returns connection refused.
- **No persistent cross-device state** — Saved runs stored in browser `localStorage`, not synced between devices.

## Future Considerations

- Need OMV deployment path that bypasses port 9090 conflict (SSH + manual deploy, or different port)
- Consider server-side backend for cross-device sync of saved runs
