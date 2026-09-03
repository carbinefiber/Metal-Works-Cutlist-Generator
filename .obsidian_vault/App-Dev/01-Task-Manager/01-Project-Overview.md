---
name: Task Manager App
updated: 2026-08-29
---

# Task Manager App

## Overview

A categorized task management application deployed on the OMV NAS server (192.168.1.34). Uses a FastAPI backend with SQLite storage and a vanilla HTML/JS single-file frontend.

## Architecture

- **Backend:** FastAPI (Python) running in Docker container `task-manager-todos-1`
- **Database:** SQLite (`tasks.db`) at `/todo_lists/tasks.db` (bind-mounted from host)
- **Frontend:** Single `index.html` file served by FastAPI via `templates/index.html`
- **Scheduler:** Background thread in `scheduler.py` for Telegram reminders
- **Container:** Custom Docker image `todo-app`

## Deployment

- **Target:** OMV NAS at `192.168.1.34:8080`
- **Container name:** `task-manager-todos-1`
- **Local source:** `~/todo-app/`
- **Update method:** SCP to OMV host, docker exec to copy into `/app/templates/index.html`, then restart

## Data

- Categories stored in `categories` table (id, title, sort_order, created_at)
- Tasks stored in `tasks` table (id, category_id, title, description, done, sort_order, created_at, completed_at)
- Default categories: Ongoing Clipboard, Personal Tasks, Devonne's list, Hermes Todo, House Chores, Bugs to fix, Car Maintenance, Make Sheet Metal Channels, Personal Finance Tasks

--- END OF PROJECT OVERVIEW ---
