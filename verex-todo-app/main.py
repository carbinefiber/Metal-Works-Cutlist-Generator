import os
import re
import json
import time
import sys
import urllib.request
import urllib.error
from pathlib import Path
from datetime import datetime, timedelta
from typing import Optional, Any
from fastapi import FastAPI, HTTPException, Request, Query
from fastapi.responses import HTMLResponse, Response
from fastapi.staticfiles import StaticFiles
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from sqlalchemy.orm import Session

BASE_DIR = os.path.dirname(os.path.abspath(__file__))

sys.path.insert(0, os.path.dirname(__file__))
from database import engine, init_db, SessionLocal, Base, get_session
from models import (
    Page as PageModel, Category as CatModel, Task as TaskModel,
    SubTask as SubTaskModel, TaskPhoto as TaskPhotoModel,
    FinishedTask as FinishedModel, CategoryOrder as CatOrderModel,
    Settings as SettingsModel, ReminderRow as ReminderModel,
    ReminderRow2 as ReminderModel2,
)

app = FastAPI(title="Verex Todo")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

TELEGRAM_BOT_TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "")
TELEGRAM_CHAT_ID = os.environ.get("TELEGRAM_CHAT_ID", "")
OTAKON_BOT_TOKEN = os.environ.get("OTAKON_BOT_TOKEN", "")
OTAKON_URL = os.environ.get("OTAKON_URL", "http://127.0.0.1:8081")

@app.on_event("startup")
def startup_event():
    init_db()
    print("[VerexTodo] Database initialized")
    with get_session() as session:
        default_page = session.query(PageModel).filter_by(id=1).first()
        if not default_page:
            default_page = PageModel(name="Default", theme="default", order_index=0)
            session.add(default_page)
            session.commit()
        for fname, name in [
            ("general.txt", "General"),
            ("personal.txt", "Personal"),
            ("shopping.txt", "Shopping"),
            ("work.txt", "Work"),
        ]:
            cat = session.query(CatModel).filter_by(filename=fname).first()
            if not cat:
                cat = CatModel(name=name, filename=fname, page_id=default_page.id)
                session.add(cat)
                session.commit()
        # Create per-page clipboard for each existing page
        pages = session.query(PageModel).all()
        for p in pages:
            clip = session.query(CatModel).filter_by(
                filename="ongoing_clipboard_" + str(p.id) + ".txt"
            ).first()
            if not clip:
                clip = CatModel(
                    name="Ongoing Clipboard",
                    filename="ongoing_clipboard_" + str(p.id) + ".txt",
                    page_id=p.id,
                    order_index=0,
                )
                session.add(clip)
                session.commit()

@app.on_event("startup")
def init_settings():
    with get_session() as session:
        for key, val in [
            ("checkbox_behavior", "move"),
            ("task_reorder", "false"),
            ("cat_reorder", "false"),
            ("otakon_enabled", "false"),
            ("otakon_bot_token", ""),
            ("otakon_url", ""),
        ]:
            s = session.query(SettingsModel).filter_by(key=key).first()
            if not s:
                s = SettingsModel(key=key, value=val)
                session.add(s)
                session.commit()

app.mount("/static", StaticFiles(directory=os.path.join(BASE_DIR, "static")), name="static")

def _read_html():
    with open(os.path.join(BASE_DIR, "templates", "index.html"), "r") as f:
        return f.read()


# ─── Pydantic models ───
class TaskItem(BaseModel):
    text: str
    done: bool = False
    added: str = ""
    deadline: str = ""
    description: str = ""
    category_filename: str = ""
    page_id: int = 1
    subtasks: list = []
    photos: list = []

class UpdateTask(BaseModel):
    task_id: int
    text: str = ""
    description: str = ""
    deadline: str = ""
    category_filename: str = ""
    page_id: int = 1
    subtasks: list = []
    photos: list = []

class SubTaskItem(BaseModel):
    id: int = 0
    text: str
    done: bool = False
    order_index: int = 0

class PhotoItem(BaseModel):
    order_index: int = 0
    data: str
    mime_type: str
    width: int = 0
    height: int = 0

class CatCreate(BaseModel):
    name: str
    page_id: int = 1

class CatRename(BaseModel):
    filename: str
    name: str

class CatDelete(BaseModel):
    filename: str

class CatReorder(BaseModel):
    order: list
    page_id: int = 1

class TaskReorder(BaseModel):
    order: list
    category_filename: str

class PageCreate(BaseModel):
    name: str
    theme: str = "default"

class PageUpdate(BaseModel):
    theme: str

class TaskMoveFinished(BaseModel):
    task_id: int

class TaskRestore(BaseModel):
    task_id: int

class FinishedItem(BaseModel):
    task_id: int

class ReminderCreate(BaseModel):
    task_id: str
    task_text: str
    due_date: str
    reminders_sent: str = ""


# ─── Settings helpers ───
def get_setting(key):
    with get_session() as session:
        s = session.query(SettingsModel).filter_by(key=key).first()
        return s.value if s else None

def set_setting(key, value):
    with get_session() as session:
        s = session.query(SettingsModel).filter_by(key=key).first()
        if not s:
            s = SettingsModel(key=key, value=value)
            session.add(s)
        else:
            s.value = value
        session.commit()


# ─── OTakon notifier helper ───
def notify_otakon(message):
    if not get_setting("otakon_enabled") or get_setting("otakon_enabled") != "true":
        return
    token = get_setting("otakon_bot_token") or OTAKON_BOT_TOKEN
    url = get_setting("otakon_url") or OTAKON_URL
    if not token or not url:
        return
    try:
        data = json.dumps({"bot_token": token, "message": message}).encode()
        req = urllib.request.Request(url + "/notify", data=data, headers={"Content-Type": "application/json"})
        resp = urllib.request.urlopen(req, timeout=5)
        return resp.read().decode()
    except Exception as e:
        print(f"[VerexTodo] Otakon notify failed: {e}")
        return None


# ════════════════════════════════════════════════
# HTML Template Route
# ════════════════════════════════════════════════
@app.get("/", response_class=HTMLResponse)
def index():
    return HTMLResponse(content=_read_html())


# ════════════════════════════════════════════════
# Settings
# ════════════════════════════════════════════════
@app.get("/api/settings")
def api_settings():
    result = {}
    with get_session() as session:
        for s in session.query(SettingsModel):
            result[s.key] = s.value
    return result

@app.post("/api/settings")
def api_save_settings(body: dict):
    with get_session() as session:
        for key, val in body.items():
            s = session.query(SettingsModel).filter_by(key=key).first()
            if not s:
                s = SettingsModel(key=key, value=str(val))
                session.add(s)
            else:
                s.value = str(val)
        session.commit()
    return {"ok": True}


# ════════════════════════════════════════════════
# Pages
# ════════════════════════════════════════════════
@app.get("/api/pages")
def api_pages():
    with get_session() as session:
        pages = session.query(PageModel).order_by(PageModel.order_index).all()
        return [p.to_dict() for p in pages]

@app.post("/api/pages")
def api_create_page(body: PageCreate):
    with get_session() as session:
        max_ord = session.query(PageModel).count()
        page = PageModel(name=body.name, theme=body.theme, order_index=max_ord)
        session.add(page)
        session.commit()
        return page.to_dict()

@app.put("/api/pages/{page_id}")
def api_update_page(page_id: int, body: PageUpdate):
    with get_session() as session:
        page = session.query(PageModel).get(page_id)
        if not page:
            raise HTTPException(404, "Page not found")
        page.theme = body.theme
        session.commit()
        return page.to_dict()

@app.delete("/api/pages/{page_id}")
def api_delete_page(page_id: int):
    with get_session() as session:
        page = session.query(PageModel).get(page_id)
        if not page:
            raise HTTPException(404, "Page not found")
        # Cascade delete: finished records, tasks, subtasks, photos, categories
        for ft in session.query(FinishedModel).filter_by(original_page_id=page_id).all():
            task = session.query(TaskModel).get(ft.task_id)
            if task:
                session.delete(task)
            session.delete(ft)
        for cat in session.query(CatModel).filter_by(page_id=page_id).all():
            for t in cat.tasks:
                session.delete(t)
            session.delete(cat)
        session.delete(page)
        session.commit()
    return {"ok": True}

@app.get("/api/page/{page_id}")
def api_get_page(page_id: int):
    with get_session() as session:
        page = session.query(PageModel).get(page_id)
        if not page:
            raise HTTPException(404, "Page not found")
        return page.to_dict()

@app.put("/api/page/{page_id}/theme")
def api_update_page_theme(page_id: int, body: dict):
    with get_session() as session:
        page = session.query(PageModel).get(page_id)
        if not page:
            raise HTTPException(404, "Page not found")
        page.theme = body.get("theme", "default")
        session.commit()
    return {"ok": True, "theme": page.theme}

@app.put("/api/pages/sort")
def api_sort_pages(body: dict):
    with get_session() as session:
        for i, pid in enumerate(body.get("order", [])):
            page = session.query(PageModel).get(pid)
            if page:
                page.order_index = i
        session.commit()
    return {"ok": True}


# ════════════════════════════════════════════════
# Categories
# ════════════════════════════════════════════════
@app.get("/api/categories")
def api_categories(page_id: int = 1):
    with get_session() as session:
        cats = (
            session.query(CatModel)
            .filter_by(page_id=page_id)
            .order_by(CatModel.order_index)
            .all()
        )
        result = []
        # Per-page clipboard — always first
        clip = session.query(CatModel).filter_by(
            filename="ongoing_clipboard_" + str(page_id) + ".txt"
        ).first()
        if clip:
            d = clip.to_dict()
            d["tasks"] = [t.to_dict() for t in
                          session.query(TaskModel).filter_by(category_id=clip.id)
                                  .order_by(TaskModel.order_index).all()]
            d["is_clipboard"] = True
            d["locked"] = True
            result.insert(0, d)
        for c in cats:
            # Skip the old global clipboard if a per-page one exists
            if c.filename == "ongoing_clipboard.txt" and c.page_id == page_id:
                continue
            # Skip per-page clipboard (it's already added as locked at the top)
            if c.filename == "ongoing_clipboard_" + str(page_id) + ".txt":
                continue
            d = c.to_dict()
            d["tasks"] = [t.to_dict() for t in
                          session.query(TaskModel).filter_by(category_id=c.id)
                                  .order_by(TaskModel.order_index).all()]
            result.append(d)
        return result

@app.post("/api/category-create")
def api_create_category(body: CatCreate):
    with get_session() as session:
        existing = session.query(CatModel).filter_by(page_id=body.page_id).count()
        filename = body.name.lower().replace(" ", "_") + ".txt"
        while session.query(CatModel).filter_by(filename=filename, page_id=body.page_id).first():
            filename += "_1"
        cat = CatModel(name=body.name, filename=filename, page_id=body.page_id, order_index=existing)
        session.add(cat)
        session.commit()
        return cat.to_dict()

@app.post("/api/category-rename")
def api_rename_category(body: CatRename):
    with get_session() as session:
        cat = session.query(CatModel).filter_by(filename=body.filename).first()
        if not cat:
            raise HTTPException(404, "Category not found")
        # Prevent renaming the clipboard
        if cat.filename.startswith("ongoing_clipboard_"):
            raise HTTPException(403, "Cannot rename clipboard")
        cat.name = body.name
        session.commit()
        return cat.to_dict()

@app.post("/api/category-delete")
def api_delete_category(body: CatDelete):
    with get_session() as session:
        cat = session.query(CatModel).filter_by(filename=body.filename).first()
        if not cat:
            raise HTTPException(404, "Category not found")
        # Prevent deleting the per-page clipboard
        if cat.filename.startswith("ongoing_clipboard_"):
            raise HTTPException(403, "Cannot delete clipboard")
        # Unpin all pinned tasks first
        for t in cat.tasks:
            if t.source_category:
                t.source_category = None
        session.delete(cat)
        session.commit()
    return {"ok": True}

@app.post("/api/category-reorder")
def api_reorder_categories(body: CatReorder):
    with get_session() as session:
        order = body.order
        for i, fname in enumerate(order):
            cat = session.query(CatModel).filter_by(filename=fname, page_id=body.page_id).first()
            if cat:
                cat.order_index = i
        session.commit()
    return {"ok": True}

@app.get("/api/categories/all")
def api_all_categories():
    with get_session() as session:
        cats = session.query(CatModel).all()
        return [c.to_dict() for c in cats]


# ════════════════════════════════════════════════
# Tasks
# ════════════════════════════════════════════════
@app.post("/api/add-task")
def api_add_task(body: TaskItem):
    with get_session() as session:
        cat = session.query(CatModel).filter_by(
            filename=body.category_filename, page_id=body.page_id
        ).first()
        if not cat:
            raise HTTPException(404, "Category not found")
        max_ord = session.query(TaskModel).filter_by(category_id=cat.id).count()
        task = TaskModel(
            text=body.text, done=False, added=datetime.now(),
            deadline=datetime.fromisoformat(body.deadline) if body.deadline and body.deadline.strip() else None,
            description=body.description or "",
            category_id=cat.id,
            order_index=max_ord,
        )
        session.add(task)
        session.flush()

        # Add subtasks
        if body.subtasks:
            for i, st in enumerate(body.subtasks):
                sub = SubTaskModel(text=st["text"], done=st.get("done", False),
                                   order_index=i, task_id=task.id)
                session.add(sub)

        # Add photos
        if body.photos:
            for i, p in enumerate(body.photos):
                photo = TaskPhotoModel(task_id=task.id, order_index=i,
                                       data=p["data"], mime_type=p.get("mime_type", "image/jpeg"),
                                       width=p.get("width", 0), height=p.get("height", 0))
                session.add(photo)

        session.commit()
        return task.to_dict()

@app.put("/api/update-task")
def api_update_task(body: UpdateTask):
    with get_session() as session:
        task = session.query(TaskModel).get(body.task_id)
        if not task:
            raise HTTPException(404, "Task not found")
        task.text = body.text or task.text
        task.description = body.description
        task.deadline = datetime.fromisoformat(body.deadline) if body.deadline and body.deadline.strip() else None

        # Move category if changed
        if body.category_filename and body.category_filename != task.category.filename:
            new_cat = session.query(CatModel).filter_by(
                filename=body.category_filename, page_id=body.page_id
            ).first()
            if new_cat:
                old_cat = task.category
                old_cat.tasks.remove(task)
                task.category_id = new_cat.id

        # Update subtasks
        if body.subtasks is not None:
            # Remove subtasks no longer in list
            existing_st = session.query(SubTaskModel).filter_by(task_id=task.id).all()
            existing_ids = {st.id for st in existing_st}
            incoming_ids = {st.get("id") for st in body.subtasks if st.get("id")}
            to_remove = existing_ids - incoming_ids
            for st_id in to_remove:
                st = session.query(SubTaskModel).get(st_id)
                if st:
                    session.delete(st)

            # Update or add subtasks
            for i, st in enumerate(body.subtasks):
                if st.get("id") and st["id"] > 0:
                    obj = session.query(SubTaskModel).get(st["id"])
                    if obj:
                        obj.text = st["text"]
                        obj.done = st["done"]
                        obj.order_index = i
                else:
                    new_st = SubTaskModel(text=st["text"], done=st.get("done", False),
                                          order_index=i, task_id=task.id)
                    session.add(new_st)

        # Update photos
        if body.photos is not None:
            existing_photos = session.query(TaskPhotoModel).filter_by(task_id=task.id).all()
            existing_pids = {p.id for p in existing_photos}
            incoming_pids = {p.get("id") for p in body.photos if p.get("id")}
            to_remove = existing_pids - incoming_pids
            for pid in to_remove:
                p = session.query(TaskPhotoModel).get(pid)
                if p:
                    session.delete(p)
            for i, p in enumerate(body.photos):
                if p.get("id") and p["id"] > 0:
                    obj = session.query(TaskPhotoModel).get(p["id"])
                    if obj:
                        obj.data = p["data"]
                        obj.mime_type = p.get("mime_type", "image/jpeg")
                        obj.width = p.get("width", 0)
                        obj.height = p.get("height", 0)
                else:
                    photo = TaskPhotoModel(task_id=task.id, order_index=i,
                                           data=p["data"], mime_type=p.get("mime_type", "image/jpeg"),
                                           width=p.get("width", 0), height=p.get("height", 0))
                    session.add(photo)

        session.commit()
        return task.to_dict()

@app.post("/api/toggle")
def api_toggle(body: TaskMoveFinished):
    with get_session() as session:
        task = session.query(TaskModel).get(body.task_id)
        if not task:
            raise HTTPException(404, "Task not found")
        behavior = get_setting("checkbox_behavior") or "move"
        if behavior == "just_check":
            task.done = not task.done
            session.commit()
            return task.to_dict()

        # Move to finished (or un-finish if already finished)
        finished = session.query(FinishedModel).filter_by(task_id=task.id).first()
        if finished:
            # Already finished → restore it
            session.delete(finished)
            task.done = False
            task.finished_at = None
            task.source_category = None
            for st in task.subtasks:
                st.done = False
        else:
            # Not finished yet → mark done
            task.done = True
            task.finished_at = datetime.now()
            if not task.source_category:
                task.source_category = task.category.filename
            finished = FinishedModel(
                task_id=task.id,
                task_text=task.text,
                original_filename=task.category.filename,
                original_category_name=task.category.name,
                original_page_id=task.category.page_id if task.category else None,
            )
            session.add(finished)
            # Also mark subtasks as done
            for st in task.subtasks:
                st.done = True

        session.commit()

        # Notify Otakon
        notify_otakon(f"Task completed: {task.text}")

        return task.to_dict()

@app.post("/api/restore")
def api_restore(body: TaskRestore):
    with get_session() as session:
        finished = session.query(FinishedModel).filter_by(task_id=body.task_id).first()
        if finished:
            session.delete(finished)
        task = session.query(TaskModel).get(body.task_id)
        if not task:
            raise HTTPException(404, "Task not found")

        task.done = False
        task.finished_at = None
        task.source_category = None

        # Restore subtasks
        for st in task.subtasks:
            st.done = False

        session.commit()
        return task.to_dict()

@app.post("/api/clear-finished")
def api_clear_finished(body: Any = None):
    with get_session() as session:
        finished_list = session.query(FinishedModel).all()
        for ft in finished_list:
            if ft.task_id:
                task = session.query(TaskModel).get(ft.task_id)
                if task:
                    session.delete(task)
            session.delete(ft)
        session.commit()
    return {"ok": True}

@app.get("/api/finished")
def api_finished(page_id: int = 1):
    with get_session() as session:
        finished_list = (
            session.query(FinishedModel)
            .filter_by(original_page_id=page_id)
            .order_by(FinishedModel.finished_at.desc())
            .all()
        )
        return [f.to_dict() for f in finished_list]

@app.post("/api/reorder")
def api_reorder_tasks(body: TaskReorder):
    with get_session() as session:
        cat = session.query(CatModel).filter_by(filename=body.category_filename).first()
        if not cat:
            raise HTTPException(404, "Category not found")
        for i, tid in enumerate(body.order):
            task = session.query(TaskModel).get(tid)
            if task and task.category_id == cat.id:
                task.order_index = i
        session.commit()
    return {"ok": True}

@app.post("/api/reorder-categories")
def api_reorder_cats(body: dict):
    with get_session() as session:
        order = body.get("order", [])
        page_id = body.get("page_id", 1)
        for i, fname in enumerate(order):
            cat = session.query(CatModel).filter_by(filename=fname, page_id=page_id).first()
            if cat:
                cat.order_index = i
        session.commit()
    return {"ok": True}

@app.post("/api/move-to-clipboard")
def api_move_to_clipboard(body: dict):
    task_id = body.get("task_id")
    page_id = body.get("page_id", 1)
    with get_session() as session:
        task = session.query(TaskModel).get(task_id)
        if not task:
            raise HTTPException(404, "Task not found")
        # Use per-page clipboard
        clip = session.query(CatModel).filter_by(
            filename="ongoing_clipboard_" + str(page_id) + ".txt"
        ).first()
        if not clip:
            raise HTTPException(404, "Clipboard not found")
        # If task is in another category's clipboard, move it back
        if task.category and task.category.filename.startswith("ongoing_clipboard_"):
            pass  # stays in its own clipboard
        task.category_id = clip.id
        session.commit()
    return {"ok": True}

@app.post("/api/pin")
def api_pin(body: TaskMoveFinished):
    with get_session() as session:
        task = session.query(TaskModel).get(body.task_id)
        if not task:
            raise HTTPException(404, "Task not found")
        # Pin = move to page's own clipboard (hide from source)
        page_id = task.category.page_id if task.category else 1
        clip = session.query(CatModel).filter_by(
            filename="ongoing_clipboard_" + str(page_id) + ".txt"
        ).first()
        if clip:
            task.category_id = clip.id
        task.source_category = task.category.filename if task.category else None
        session.commit()
    return {"ok": True}

@app.post("/api/unpin")
def api_unpin(body: TaskMoveFinished):
    with get_session() as session:
        task = session.query(TaskModel).get(body.task_id)
        if not task:
            raise HTTPException(404, "Task not found")
        # Unpin = move back to source category
        if task.source_category:
            orig_cat = session.query(CatModel).filter_by(filename=task.source_category).first()
            if orig_cat:
                task.category_id = orig_cat.id
        task.source_category = None
        session.commit()
    return {"ok": True}


# ════════════════════════════════════════════════
# Reminders / Telegram notifications
# ════════════════════════════════════════════════
def _send_reminder(text, due_date_str):
    if not TELEGRAM_BOT_TOKEN or not TELEGRAM_CHAT_ID:
        return
    try:
        import urllib.request
        url = f"https://api.telegram.org/bot{TELEGRAM_BOT_TOKEN}/sendMessage"
        data = json.dumps({
            "chat_id": TELEGRAM_CHAT_ID,
            "text": f"⏰ Task due: {text} (due: {due_date_str})",
        }).encode()
        req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
        urllib.request.urlopen(req, timeout=10)
    except Exception as e:
        print(f"[VerexTodo] Reminder send failed: {e}")

@app.post("/api/schedule-reminder")
def api_schedule_reminder(body: ReminderCreate):
    with get_session() as session:
        existing = session.query(ReminderModel).filter_by(task_id=body.task_id).first()
        if existing:
            existing.due_date = datetime.fromisoformat(body.due_date) if isinstance(body.due_date, str) else body.due_date
            existing.task_text = body.task_text
            existing.reminders_sent = body.reminders_sent
        else:
            r = ReminderModel(
                task_id=body.task_id, task_text=body.task_text,
                due_date=datetime.fromisoformat(body.due_date) if isinstance(body.due_date, str) else body.due_date,
                reminders_sent=body.reminders_sent,
            )
            session.add(r)
        session.commit()
    _send_reminder(body.task_text, body.due_date)
    return {"ok": True}

@app.post("/api/cancel-reminder")
def api_cancel_reminder(body: dict):
    task_id = body.get("task_id")
    with get_session() as session:
        r = session.query(ReminderModel).filter_by(task_id=task_id).first()
        if r:
            session.delete(r)
            session.commit()
    return {"ok": True}

@app.get("/api/reminders")
def api_reminders():
    with get_session() as session:
        rows = session.query(ReminderModel).all()
        return [{"task_id": r.task_id, "task_text": r.task_text,
                 "due_date": r.due_date.isoformat() if r.due_date else "",
                 "reminders_sent": r.reminders_sent} for r in rows]


# ════════════════════════════════════════════════
# Settings page
# ════════════════════════════════════════════════
@app.get("/settings")
def settings_page():
    with get_session() as session:
        settings = {s.key: s.value for s in session.query(SettingsModel)}
    return HTMLResponse(content=_read_html().replace(
        "<!-- SETTINGS_DATA -->", json.dumps(settings)
    ))

@app.post("/settings")
def settings_post(body: dict):
    with get_session() as session:
        for key, val in body.items():
            s = session.query(SettingsModel).filter_by(key=key).first()
            if not s:
                s = SettingsModel(key=key, value=str(val))
                session.add(s)
            else:
                s.value = str(val)
        session.commit()
    return {"ok": True}
