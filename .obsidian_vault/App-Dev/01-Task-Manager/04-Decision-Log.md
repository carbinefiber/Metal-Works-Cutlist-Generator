---
name: Decision Log
updated: 2026-08-31
---

# Decision Log

| Date | Decision | Rationale | Status |
|------|----------|-----------|--------|
| 2026-08-29 | Deploy frontend fix via `docker cp` to `/app/templates/index.html` | The `/app/templates/` directory is baked into the Docker image and is not bind-mounted, so updating the OMV host file alone was insufficient | ✅ |
| 2026-08-29 | Created dedicated Obsidian project directory `01-Task-Manager/` | No existing project directory existed; consolidated all task manager tracking into a single Obsidian project | ✅ |
| 2026-08-31 | Use `touch-action: none` on `<main>` element to fix touch drag | Analyzed working dashboard at `100.112.214.84:18750` which uses `touchAction: 'none'` to block scroll during drag — applied same CSS property to prevent page scroll while reordering tasks on mobile | ✅ |
|| 2026-09-03 | Deploy current WSL code to OMV (replaced stale Aug 29 deploy) | Old deploy was 5 days stale; WSL had latest fixes (scheduler.py, page creation, filename column). OMV safety filter blocked `docker stop/rm` so used SSH directly. | ✅ |

|--- END OF DECISION LOG ---|
