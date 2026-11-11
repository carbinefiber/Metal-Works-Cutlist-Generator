---
name: Verex Todo App
updated: 2026-11-11
---

# Verex Todo App

## Overview

A standalone todo application deployed as the `verex-todo-app` Docker container on the OMV NAS (192.168.1.34:8091). Separate from the Task Manager — uses a custom FastAPI backend with drag-and-drop task reordering, no clipboard or page-scoping features.

## Architecture

- **Backend:** FastAPI (Python) running in Docker container `verex-todo-app`
- **Database:** SQLite (internal to container)
- **Frontend:** Single `index.html` file (~66KB vanilla HTML/JS) served by FastAPI
- **Container:** `verex-todo-verex-todo` on OMV NAS

## Deployment

- **Target:** OMV NAS at `192.168.1.34:8091`
- **Container name:** `verex-todo-app`
- **Compose directory:** `/srv/dev-disk-by-uuid-01a82a80-a319-404e-9dac-9282d3e3cc7d/compose/verex-todo/`
- **HTML size:** 66,008 bytes (original working version)
- **CSS size:** 16,600 bytes (original working version)

## Key Differences from Task Manager

- No page scoping, no categories system
- Single clipboard (no per-page clipboards)
- Simpler drag-and-drop (no highlight/visual feedback — drag works but no reorder visual)
- Separate codebase, separate container, separate backend

--- END OF PROJECT OVERVIEW ---
