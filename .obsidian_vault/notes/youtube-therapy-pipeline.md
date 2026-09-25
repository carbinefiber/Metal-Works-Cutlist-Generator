---
type: documentation
tags: [youtube, pipeline, therapy]
created: 2026-09-25
---
# YouTube Therapy Pipeline

Automated pipeline to fetch YouTube channel videos, transcribe, summarize with Qwen3.6, and save to Open Notebook.

## Usage
- `--outline-only` — just list video titles/dates
- `--transcribe direct` — fetch captions directly (no download)
- `--transcribe whisperx` — GPU transcription via OMV WhisperX
- `--summarize` — send to Qwen3.6 for summary
- `--notebook <name>` — save to Open Notebook (e.g., Therapy)

## Files
- ~/youtube-therapy-pipeline.py — main pipeline script
- ~/yt-timeline.sh — quick timeline fetcher (shell)

## Dependencies
- youtube-transcript-api
- yt-dlp
- requests

## How to Run
```bash
python3 ~/youtube-therapy-pipeline.py "@channel" "AIzaSy..." --outline-only
```
