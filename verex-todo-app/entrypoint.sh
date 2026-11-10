#!/bin/bash
set -e

mkdir -p /app/todo_lists /app/data

cd /app
exec uvicorn main:app --host 0.0.0.0 --port 8000 --reload
