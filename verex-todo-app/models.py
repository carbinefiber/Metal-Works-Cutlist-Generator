from sqlalchemy import Column, Integer, String, Boolean, DateTime, Text, ForeignKey, Index, Float
from sqlalchemy.orm import relationship
from sqlalchemy.sql import func
from database import Base


class Page(Base):
    __tablename__ = "pages"

    id = Column(Integer, primary_key=True, index=True)
    name = Column(String, nullable=False)
    theme = Column(String, default="default", nullable=False)
    order_index = Column(Integer, default=0)
    created_at = Column(DateTime, server_default=func.now())

    categories = relationship("Category", back_populates="page", cascade="all, delete-orphan")

    def to_dict(self):
        return {
            "id": self.id,
            "name": self.name,
            "theme": self.theme,
            "order_index": self.order_index,
        }


class Category(Base):
    __tablename__ = "categories"
    __table_args__ = (
        Index('ix_unique_filename_page', 'filename', 'page_id', unique=True),
    )

    id = Column(Integer, primary_key=True, index=True)
    name = Column(String, nullable=False)
    filename = Column(String, nullable=False)
    created_at = Column(DateTime, server_default=func.now())
    updated_at = Column(DateTime, server_default=func.now(), onupdate=func.now())
    page_id = Column(Integer, ForeignKey("pages.id"), nullable=True)
    page = relationship("Page", back_populates="categories")
    tasks = relationship("Task", back_populates="category", cascade="all, delete-orphan")
    order_index = Column(Integer, default=0)

    def to_dict(self):
        return {
            "id": self.id,
            "name": self.name,
            "filename": self.filename,
            "page_id": self.page_id,
            "order_index": self.order_index,
        }


class CategoryOrder(Base):
    __tablename__ = "category_order"

    id = Column(Integer, primary_key=True)
    order = Column(Text, nullable=False)
    page_id = Column(Integer, ForeignKey("pages.id"), nullable=True)


class Task(Base):
    __tablename__ = "tasks"

    id = Column(Integer, primary_key=True, index=True)
    text = Column(Text, nullable=False)
    done = Column(Boolean, default=False)
    added = Column(DateTime, nullable=True)
    deadline = Column(DateTime, nullable=True)
    description = Column(Text, nullable=True)
    created_at = Column(DateTime, server_default=func.now())
    updated_at = Column(DateTime, server_default=func.now(), onupdate=func.now())
    order_index = Column(Integer, default=0)
    category_id = Column(Integer, ForeignKey("categories.id"), nullable=False)
    source_category = Column(Text, nullable=True)
    finished_at = Column(DateTime, nullable=True)

    category = relationship("Category", back_populates="tasks")
    finished_record = relationship("FinishedTask", back_populates="task", uselist=False)
    subtasks = relationship("SubTask", back_populates="task", cascade="all, delete-orphan", order_by="SubTask.order_index")
    photos = relationship("TaskPhoto", back_populates="task", cascade="all, delete-orphan")

    def to_dict(self):
        result = {
            "id": self.id,
            "text": self.text,
            "done": self.done,
            "added": self.added.strftime("%Y-%m-%d %H:%M:%S") if self.added else "",
            "deadline": self.deadline.strftime("%Y-%m-%d %H:%M:%S") if self.deadline else "",
            "description": self.description or "",
            "order_index": self.order_index,
            "category_id": self.category_id,
            "category_filename": self.category.filename if self.category else "",
            "category_name": self.category.name if self.category else "",
            "page_id": self.category.page_id if self.category else None,
            "pinned": self.source_category is not None,
            "source_category": self.source_category,
            "finished_at": self.finished_at.strftime("%Y-%m-%d %H:%M:%S") if self.finished_at else None,
            "subtasks": [st.to_dict() for st in self.subtasks] if self.subtasks else [],
            "photos": [p.to_dict() for p in self.photos] if self.photos else [],
        }
        return result


class SubTask(Base):
    __tablename__ = "subtasks"

    id = Column(Integer, primary_key=True, index=True)
    text = Column(Text, nullable=False)
    done = Column(Boolean, default=False)
    order_index = Column(Integer, default=0)
    task_id = Column(Integer, ForeignKey("tasks.id"), nullable=False)
    task = relationship("Task", back_populates="subtasks")

    def to_dict(self):
        return {
            "id": self.id,
            "text": self.text,
            "done": self.done,
            "order_index": self.order_index,
            "task_id": self.task_id,
        }


class TaskPhoto(Base):
    __tablename__ = "task_photos"

    id = Column(Integer, primary_key=True, index=True)
    task_id = Column(Integer, ForeignKey("tasks.id"), nullable=False)
    order_index = Column(Integer, default=0)
    data = Column(Text, nullable=False)  # base64 data URL
    mime_type = Column(String, nullable=False)
    width = Column(Integer, default=0)
    height = Column(Integer, default=0)
    task = relationship("Task", back_populates="photos")

    def to_dict(self):
        return {
            "id": self.id,
            "order_index": self.order_index,
            "data": self.data,
            "mime_type": self.mime_type,
            "width": self.width,
            "height": self.height,
        }


class FinishedTask(Base):
    __tablename__ = "finished_tasks"

    id = Column(Integer, primary_key=True, index=True)
    task_id = Column(Integer, ForeignKey("tasks.id"), unique=True)
    task_text = Column(Text, nullable=True)
    original_filename = Column(String, nullable=True)
    original_category_name = Column(String, nullable=True)
    original_page_id = Column(Integer, nullable=True)
    finished_at = Column(DateTime, server_default=func.now())

    task = relationship("Task", back_populates="finished_record")

    def to_dict(self):
        return {
            "id": self.id,
            "task_id": self.task_id,
            "task_text": self.task_text,
            "original_filename": self.original_filename,
            "original_category_name": self.original_category_name,
            "original_page_id": self.original_page_id,
            "finished_at": self.finished_at.strftime("%Y-%m-%d %H:%M:%S") if self.finished_at else "",
        }


class Settings(Base):
    __tablename__ = "settings"

    id = Column(Integer, primary_key=True, index=True)
    key = Column(String, nullable=False, unique=True)
    value = Column(Text, nullable=True)


class ReminderRow(Base):
    __tablename__ = "reminder_rows"

    id = Column(Integer, primary_key=True, index=True)
    task_id = Column(String, unique=True, nullable=False)
    task_text = Column(Text, nullable=False)
    due_date = Column(DateTime, nullable=False)
    reminders_sent = Column(Text, nullable=False)


class ReminderRow2(Base):
    __tablename__ = "reminder_rows2"

    id = Column(Integer, primary_key=True, index=True)
    task_id = Column(String, unique=True, nullable=False)
    task_text = Column(Text, nullable=False)
    due_date = Column(DateTime, nullable=False)
    reminders_sent = Column(Text, nullable=False)


class PageCategory(Base):
    __tablename__ = "page_categories"
    page_id = Column(Integer, ForeignKey("pages.id"), primary_key=True)
    category_filename = Column(String, primary_key=True)
