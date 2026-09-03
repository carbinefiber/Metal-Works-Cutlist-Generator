---
name: DeepCool Task Manager
updated: 2026-09-03
---

# DeepCool Task Manager

## Overview

A categorized task management application deployed on the DeepCool PC (`192.168.1.57`). Uses a FastAPI backend with SQLite storage and a vanilla HTML/JS single-file frontend. This is the **development environment** — changes are made here first, then synced to OMV (`192.168.1.34:8080`) for production use.

## Architecture

- **Backend:** FastAPI (Python) running in Docker container `todo-app-todos`
- **Database:** SQLite (`tasks.db`) at `/home/carbinefiber47/todo_lists/tasks.db` (86KB, bind-mounted from host)
- **Frontend:** Single `index.html` file served by FastAPI via `templates/index.html`
- **Scheduler:** Background thread in `scheduler.py` for Telegram reminders
- **Container:** Custom Docker image `todo-app`

## Deployment

- **Target:** DeepCool PC at `192.168.1.57:8080`
- **Container name:** `todo-app-todos`
- **Source code:** `/home/carbinefiber47/todo-app/`
- **Update method:** `docker compose down && docker compose up -d`
- **Credentials:** SSH user `carbinefiber47`, password `rcp9002655`
- **Compose file:** `/home/carbinefiber47/todo-app/docker-compose.yml`
- **Environment:**
  - `TZ=Pacific/Honolulu`
  - Telegram bot tokens configured for reminders

## Data

- Categories stored in `categories` table (id, title, sort_order, created_at)
- Tasks stored in `tasks` table (id, category_id, title, description, done, sort_order, created_at, completed_at)
- Default categories: Ongoing Clipboard, Personal Tasks, Devonne's list, Hermes Todo, House Chores, Bugs to fix, Car Maintenance, Make Sheet Metal Channels, Personal Finance Tasks
- Current state: **13 categories, 6+ tasks** (as of 2026-09-03)
- DB path: `/home/carbinefiber47/todo_lists/tasks.db` (86KB, modified 2026-09-02)

## Cross-Server Architecture

```
DeepCool (Development)          OMV NAS (Production)
192.168.1.57:8080             192.168.1.34:8080
├── todo-app/                  └── /srv/.../compose/todo-app/
├── todo_lists/tasks.db        └── /root/todo_lists/tasks.db
└── todo-app-todos             └── todo-app-todos-1

Workflow: Code on DeepCool → Test → Sync to OMV
```

**Note:** OMV copy was refreshed on 2026-09-03 with current WSL codebase. DeepCool remains the active development environment.

## Related

- [[01-Task-Manager/]] — OMV task manager (production deployment)

--- END OF PROJECT OVERVIEW ---
