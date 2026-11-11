---
name: Decision Log
updated: 2026-11-11
---

# Decision Log

| Date | Decision | Rationale | Status |
|------|----------|-----------|--------|
| 2026-11-11 | Restore OMV Verex via `docker export` from old image layer | Docker image was garbage collected during rebuild; old untagged layer `9bd6f5c9288d` still in cache | ✅ |
| 2026-11-11 | Keep Task Manager (port 8080) and Verex (port 8091) separate | Different codebases, different use cases — don't merge | ✅ |
| 2026-11-11 | Restore CSS from image layer, not from Task Manager codebase | Verex uses its own CSS (~16KB), not the Task Manager's (~41KB) | ✅ |

--- END OF DECISION LOG ---
