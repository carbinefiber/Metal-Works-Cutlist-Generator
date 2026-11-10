import os
from contextlib import contextmanager
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker, scoped_session, declarative_base

DB_PATH = os.environ.get("DB_PATH", "/app/todo_lists/tasks.db")
DATABASE_URL = f"sqlite:///{DB_PATH}"

engine = create_engine(
    DATABASE_URL,
    connect_args={"check_same_thread": False},
    pool_pre_ping=True,
    echo=False,
)

SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)
SessionLocalSession = scoped_session(SessionLocal)
Base = declarative_base()


@contextmanager
def get_session():
    """Yield a database session for request."""
    session = SessionLocal()
    try:
        yield session
    finally:
        session.close()


def init_db():
    """Create all tables. Safe to call multiple times."""
    import models  # noqa: F401 — registers models with Base
    Base.metadata.create_all(bind=engine)
    return engine
