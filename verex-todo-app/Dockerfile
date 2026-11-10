FROM python:3.12-slim-bookworm

RUN pip install --no-cache-dir fastapi uvicorn sqlalchemy pydantic

WORKDIR /app

COPY requirements.txt /app/requirements.txt
RUN pip install --no-cache-dir -r /app/requirements.txt

COPY . /app/

RUN mkdir -p /app/todo_lists /app/data

ENTRYPOINT ["/bin/bash", "/app/entrypoint.sh"]
