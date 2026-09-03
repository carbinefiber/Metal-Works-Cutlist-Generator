---
name: DeepCool Task Manager — Known Issues
updated: 2026-09-03
---

# Known Issues — DeepCool

| Issue | Severity | Description | Status |
|-------|----------|-------------|--------|
| Data Duplication | Medium | Categories and tasks may appear multiple times in the UI (e.g., "Personal Tasks" appears 3x, tasks duplicated across categories). Likely caused by SQLite migration creating duplicate entries. | 🔴 Open |
| JS Exceptions | Low | 3 silent JS exceptions appear in browser console despite page rendering correctly. Source unclear — may be related to duplicate DOM elements or orphaned event handlers. | 🔴 Open |

--- END OF KNOWN ISSUES ---
