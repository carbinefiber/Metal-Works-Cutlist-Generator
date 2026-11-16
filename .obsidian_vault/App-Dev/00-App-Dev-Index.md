---
name: App Dev Index
updated: 2026-11-15
---

# App Dev Index

## Projects
- [01-Project-Overview.md](01-Project-Overview.md)
- [02-Task-Tracker.md](02-Task-Tracker.md)
- [03-Session-Log.md](03-Session-Log.md)
- [04-Decision-Log.md](04-Decision-Log.md)
- [05-Known-Issues.md](05-Known-Issues.md)
- [06-Time-Tracker](06-Time-Tracker/)
- [07-Podcast-Generator](07-Podcast-Generator/)
- [08-LLM-Model-Control-Panel](08-LLM-Model-Control-Panel/)
||- [01-Task-Manager](01-Task-Manager/)
||- [02-DeepCool-Task-Manager](02-DeepCool-Task-Manager/)
||- [09-Whisper-WebUI](09-Whisper-WebUI/)
||- [10-Verex-Todo](10-Verex-Todo/)
||- [11-Duct-Builder](11-Duct-Builder/)

---

## Quick References

### Podcast Generator Backup
- **Backup location:** `/home/carbinefiber47/podcast-gen-backup-20260813-1855.tar.gz` (21 MB — includes SSML laughter fix)
- **Previous backup:** `/home/carbinefiber47/podcast-gen-backup-20260812-2200.tar.gz` (13 MB)
- **Backup script:** `/home/carbinefiber47/podcast-gen/backup.sh`
- **Restore command:** `tar xzf /home/carbinefiber47/podcast-gen-backup-20260813-1855.tar.gz -C /home/carbinefiber47/`
- **Container URL:** `http://localhost:8082`
- **Latest state file:** `~/.obsidian_vault/App-Dev/07-Podcast-Generator/08-App-State.md`

### Available Episodes (14 files)
- `podcast_final.mp3` — 5.1 MB (older, ~19 min, June 29)
- `podcast_interview.mp3` — 9.8 MB (current)
- 11 individual segment files (storytelling narrator, interview host/guest clips)

### Time Tracker Backup
- **Backup location:** `/home/carbinefiber47/time-tracker-backup-20260814-1030.tar.gz` (88 KB — grouped entry tap handler fix)
- **Previous backup:** `/home/carbinefiber47/time-tracker-backup-20260813-0600.tar.gz` (87 KB)
- **Restore command:** `tar xzf /home/carbinefiber47/time-tracker-backup-20260814-1030.tar.gz -C /home/carbinefiber47/`
- **Container URL:** `http://localhost:8081`
- **Latest state file:** `~/.obsidian_vault/App-Dev/06-Time-Tracker/08-App-State.md`

### LLM Control Panel Backup
- **Backup location:** `~/.obsidian_vault/App-Dev/08-LLM-Model-Control-Panel/llm-control-panel-backup-20260819-1800.tar.gz` (9.6 MB — Tailscale device list restored: server binding, API parser, frontend rendering)
- **Previous backup:** `/home/carbinefiber47/llm-control-panel-backup-20260822-2335.tar.gz` (Unicode fix checkpoint)
- **Restore command:** `tar xzf ~/.obsidian_vault/App-Dev/08-LLM-Model-Control-Panel/llm-control-panel-backup-20260819-1800.tar.gz -C /mnt/c/`
- **Container URL:** `http://100.76.135.89:8089`
- **Latest state file:** `~/.obsidian_vault/App-Dev/08-LLM-Model-Control-Panel/08-App-State.md`

### Task Manager Backup
- **Backup location:** `~/todo-app-backup-20260903-0600.tar.gz` (49M — OMV deploy refreshed, current WSL codebase deployed)
- **Previous backup:** `~/todo-app-backup-20260902-1500.tar.gz` (49 MB — page creation 500 error fixed, filename column restored, composite unique constraint)
- **Restore command:** `tar xzf ~/todo-app-backup-20260903-0600.tar.gz -C /home/carbinefiber47/`
- **Container URL:** `http://192.168.1.34:8080`
- **Latest state file:** `~/.obsidian_vault/App-Dev/01-Task-Manager/08-App-State.md`

### Duct Builder Backup
- **Backup location:** `/home/carbinefiber47/duct-catalog-backup-20261115-2135.tar.gz` (5.5 KB — save/run tabs, auto-labels A–Z, cut list page)
- **Previous backup:** N/A (first backup)
- **Restore command:** `tar xzf ~/duct-catalog-backup-20261115-2135.tar.gz -C /home/carbinefiber47/`
- **Container URL:** `http://172.26.23.147:9092`
- **Latest state file:** `~/.obsidian_vault/App-Dev/11-Duct-Builder/08-App-State.md`

---

## Notes
- Always hard-refresh (Ctrl+F5) after HTML template changes in web apps.
- WebView browsers (Hermit Android) require `style.display` instead of `classList`.
