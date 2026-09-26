#!/usr/bin/env python3
"""
YouTube Therapy Channel Pipeline
==================================
Fetch channel videos → Transcribe → Summarize → Save to Open Notebook

Usage:
    python3 /home/carbinefiber47/youtube-therapy-pipeline.py <channel_id|handle> <youtube_api_key> [--videos N] [--no-summarize] [--no-notebook] [--notebook NAME]

Prerequisites:
    - YouTube Data API v3 key (free, 10K units/day)
    - LLM at 172.26.16.1:8700 (Qwen3.6)
    - Open Notebook at localhost:5055
    - WhisperX at 127.0.0.1:7860 (whisper-webui-wrapper, proxies to Windows AMD GPU)
    - yt-dlp (pip install yt-dlp) — for audio download when no YouTube captions exist
"""

import argparse
import json
import os
import sys
import time
import urllib.request
import urllib.error
from pathlib import Path

# ── Configuration ──────────────────────────────────────────────────────────
YT_API_BASE = "https://www.googleapis.com/youtube/v3"
LLM_URL = "http://172.26.16.1:8700"
ON_URL = "http://localhost:5055"
WHISPERX_URL = "http://127.0.0.1:7860"
OUTPUT_DIR = Path("/tmp/therapy-pipeline")
OUTPUT_DIR.mkdir(exist_ok=True)
API_KEY_FILE = os.path.expanduser("~/.youtube-api-key")


def get_api_key(key=None):
    """Get API key from argument or local file."""
    if key:
        return key
    try:
        with open(API_KEY_FILE) as f:
            return f.read().strip()
    except FileNotFoundError:
        print("ERROR: No API key found. Run pipeline with --api-key <key> or create ~/.youtube-api-key")
        sys.exit(1)


def api_request(url):
    """Generic API GET with error handling."""
    req = urllib.request.Request(url, headers={"User-Agent": "TherapyPipeline/1.0"})
    try:
        with urllib.request.urlopen(req) as r:
            data = json.loads(r.read().decode())
            if data.get("error"):
                print(f"  API error: {data['error'].get('message', 'Unknown')}")
                return None
            return data
    except urllib.error.HTTPError as e:
        print(f"  API HTTP error: {e.code} - {e.reason}")
        return None
    except Exception as e:
        print(f"  API request error: {e}")
        return None


def resolve_handle(handle, api_key):
    """Convert @handle to channel ID via YouTube API.
    Uses videosList API to get the channel from a recent video.
    """
    url = f"{YT_API_BASE}/search?part=snippet&q={handle}&type=video&order=date&maxResults=1&key={api_key}"
    data = api_request(url)
    if data and data.get("items"):
        snippet = data["items"][0].get("snippet", {})
        cid = snippet.get("channelId")
        if cid:
            return cid
        resource = data["items"][0].get("id", {})
        return resource.get("channelId", "")
    print(f"  ERROR: Could not resolve handle '{handle}'")
    sys.exit(1)


def fetch_channel_videos(channel_id, api_key, max_videos=50):
    """Fetch video list from channel uploads playlist (paginated)."""
    # Get uploads playlist ID (include snippet for channel name)
    url = f"{YT_API_BASE}/channels?part=snippet,contentDetails&id={channel_id}&key={api_key}"
    data = api_request(url)
    if not data or not data.get("items"):
        print(f"  ERROR: No channel found for ID '{channel_id}'")
        if data:
            print(f"  Debug - API returned: {json.dumps(data)[:300]}")
        sys.exit(1)

    ch = data["items"][0]
    channel_name = ch["snippet"]["title"]
    playlist_id = ch["contentDetails"]["relatedPlaylists"]["uploads"]
    print(f"  Channel: {channel_name}")
    print(f"  Uploads playlist: {playlist_id}")

    # Paginate through playlist items
    videos = []
    page_token = None
    while len(videos) < max_videos:
        base = f"{YT_API_BASE}/playlistItems?part=snippet&playlistId={playlist_id}&maxResults=50&key={api_key}"
        if page_token:
            base += f"&pageToken={page_token}"
        data = api_request(base)
        if not data or not data.get("items"):
            break

        for item in data["items"]:
            snippet = item["snippet"]
            video_id = snippet["resourceId"]["videoId"]
            video = {
                "title": snippet["title"].strip(),
                "published": snippet["publishedAt"][:10],
                "video_id": video_id,
                "url": f"https://youtu.be/{video_id}",
                "description": snippet.get("description", "")[:500],
            }
            videos.append(video)

        page_token = data.get("nextPageToken")
        if not page_token:
            break

    print(f"  Found {len(videos)} videos")
    return channel_name, videos


def fetch_transcript_direct(video_id):
    """Fetch transcript directly using youtube-transcript-api (no audio download needed)."""
    try:
        from youtube_transcript_api import YouTubeTranscriptApi, YouTubeTranscriptApiException
        api = YouTubeTranscriptApi()

        # Try multiple language combinations
        for lang_combo in [["en", "en-gb"], ["en"], ["en-au", "en-gb"], None]:
            try:
                transcript = api.fetch(video_id, languages=lang_combo)
                full_text = " ".join(segment.text for segment in transcript.snippets)
                if full_text.strip():
                    segments = [
                        {"text": segment.text, "start": segment.start, "duration": segment.duration}
                        for segment in transcript.snippets
                    ]
                    return {
                        "text": full_text,
                        "segments": segments,
                        "language": "en",
                    }
            except YouTubeTranscriptApiException:
                continue

        return None
    except Exception:
        return None


def download_audio(video_id, output_dir=OUTPUT_DIR):
    """Download audio using yt-dlp (requires yt-dlp installed)."""
    output_path = output_dir / f"{video_id}.m4a"
    if output_path.exists():
        print(f"  Audio already exists: {output_path}")
        return str(output_path)

    try:
        import subprocess
        result = subprocess.run(
            [
                "yt-dlp",
                "--extract-audio",
                "--audio-format", "m4a",
                "-o", str(output_path),
                f"https://youtu.be/{video_id}",
            ],
            capture_output=True,
            text=True,
            timeout=300,
        )
        if result.returncode == 0 and output_path.exists():
            print(f"  Downloaded: {output_path}")
            return str(output_path)
        else:
            print(f"  yt-dlp failed: {result.stderr[:200]}")
            return None
    except FileNotFoundError:
        print("  ERROR: yt-dlp not installed. Install with: pip install yt-dlp")
        return None
    except Exception as e:
        print(f"  Download error: {e}")
        return None


def transcribe_with_whisperx(audio_path, whisperx_url=WHISPERX_URL):
    """Send audio to local WhisperX API for transcription."""
    try:
        import requests
    except ImportError:
        print("  ERROR: requests not installed")
        return None

    if not audio_path or not os.path.exists(audio_path):
        print("  ERROR: Audio file not found")
        return None

    try:
        with open(audio_path, "rb") as f:
            response = requests.post(
                f"{whisperx_url}/api/transcribe",
                files={"file": (os.path.basename(audio_path), f, "audio/m4a")},
                timeout=300,
            )
        if response.status_code == 200:
            data = response.json()
            # Handle both API formats:
            if "text" in data and "segments" in data:
                full_text = " ".join(seg["text"] for seg in data["segments"])
                result = {
                    "text": full_text or data["text"],
                    "segments": data["segments"],
                    "duration": 0,
                    "language": "en",
                }
                print(f"    WhisperX transcribed ({len(data['segments'])} segments)")
                return result
            elif "transcript" in data:
                full_text = " ".join(seg["text"] for seg in data["transcript"])
                return {
                    "text": full_text,
                    "segments": data["transcript"],
                    "duration": data.get("duration", 0),
                    "language": data.get("language", "en"),
                }
            else:
                print(f"  WhisperX unexpected response: {list(data.keys())}")
                return None
        else:
            print(f"  WhisperX error: {response.status_code} - {response.text[:200]}")
            return None
    except Exception as e:
        print(f"  Transcription failed: {e}")
        return None


def check_whisperx_running():
    """Check if the WhisperX service at port 7860 is running."""
    try:
        import requests
        r = requests.get(f"{WHISPERX_URL}/api/health", timeout=5)
        return r.status_code == 200
    except Exception:
        return False


def start_whisperx():
    """Start the WhisperX service if it's not running."""
    if check_whisperx_running():
        print("  WhisperX already running")
        return True

    print("  WhisperX service not running, attempting to start...")
    try:
        import subprocess
        # Find the python executable and app.py location
        # The service runs whisper-webui-wrapper/app.py
        app_py = os.path.expanduser("~/whisper-webui-wrapper/app.py")
        if not os.path.exists(app_py):
            print("  ERROR: whisper-webui-wrapper/app.py not found")
            return False

        # Try to find a python interpreter
        python_path = os.path.expanduser("~/.local/share/uv/python/cpython-3.11.15-linux-x86_64-gnu/bin/python3.11")
        if not os.path.exists(python_path):
            # Try other python paths
            for candidate in [
                os.path.expanduser("~/.local/share/uv/python/cpython-3.12.*/linux-x86_64-gnu/bin/python3.12"),
                "/usr/bin/python3",
            ]:
                import glob
                matches = glob.glob(candidate)
                if matches and os.path.exists(matches[0]):
                    python_path = matches[0]
                    break
            else:
                python_path = None

        if not python_path or not os.path.exists(python_path):
            print("  ERROR: No suitable Python interpreter found")
            return False

        # Start the service in the background
        env = os.environ.copy()
        env["WHISPER_PROXY_URL"] = "http://172.26.16.1:18700/whisper-gpu"

        proc = subprocess.Popen(
            [python_path, app_py],
            cwd=os.path.dirname(app_py),
            env=env,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )

        # Wait for service to be ready
        for attempt in range(20):
            if check_whisperx_running():
                print("  WhisperX started successfully")
                return True
            time.sleep(1)

        print("  WARNING: WhisperX process started but didn't become ready in time")
        return False
    except Exception as e:
        print(f"  ERROR starting WhisperX: {e}")
        return False


def auto_transcribe(video):
    """Auto-transcribe a video: try direct captions first, fall back to WhisperX.

    Returns:
        dict with 'transcript' (text), 'source' ('direct' or 'whisperx'), or None
    """
    video_id = video["video_id"]

    # Step 1: Try YouTube captions (fast, no download needed)
    print(f"    Attempting YouTube caption fetch...")
    result = fetch_transcript_direct(video_id)
    if result:
        print(f"    ✅ YouTube caption found")
        return {"transcript": result["text"], "source": "direct"}

    # Step 2: No caption — try WhisperX (requires audio download + GPU transcription)
    print(f"    No caption — attempting WhisperX transcription...")

    # Check and start WhisperX if needed
    if not check_whisperx_running():
        print(f"    WhisperX not running, starting...")
        if not start_whisperx():
            print(f"    ⚠ WhisperX could not start, skipping WhisperX fallback")
            return None

    # Download audio
    audio_path = download_audio(video_id)
    if not audio_path:
        print(f"    Audio download failed, skipping")
        return None

    # Transcribe
    whisper_result = transcribe_with_whisperx(audio_path)

    # Clean up audio file
    try:
        os.remove(audio_path)
    except:
        pass

    if whisper_result:
        print(f"    ✅ WhisperX transcription complete")
        return {"transcript": whisper_result["text"], "source": "whisperx"}
    else:
        print(f"    WhisperX transcription failed")
        return None


def summarize_with_llm(title, transcript, llm_url=LLM_URL):
    """Summarize transcript using local LLM."""
    if not transcript:
        return None

    try:
        import requests
    except ImportError:
        print("  ERROR: requests not installed")
        return None

    # Truncate if too long for LLM
    truncated = transcript[:8000] if len(transcript) > 8000 else transcript

    prompt = f"""You are a clinical psychology expert analyzing therapy session transcripts.

Title: {title}
Transcript: {truncated}

Please provide a structured analysis with the following sections:

## Key Themes
[List the main themes discussed in this session]

## Therapeutic Approach
[Identify the therapeutic modalities/techniques used]

## Clinical Insights
[Notable psychological concepts, interventions, or frameworks mentioned]

## Key Takeaways
[Bullet points of the most important points]

## Target Audience
[Who would benefit most from this content]

Keep the analysis professional, clinical, and well-structured. Use markdown formatting."""

    try:
        response = requests.post(
            f"{llm_url}/v1/chat/completions",
            json={
                "model": "Qwen3.6-35B-A3B",
                "messages": [
                    {"role": "system", "content": "You are an expert clinical psychologist summarizing therapy content for educational purposes."},
                    {"role": "user", "content": prompt},
                ],
                "max_tokens": 2000,
                "temperature": 0.3,
            },
            timeout=120,
        )
        if response.status_code == 200:
            data = response.json()
            return data["choices"][0]["message"]["content"]
        else:
            print(f"  LLM error: {response.status_code} - {response.text[:200]}")
            return None
    except Exception as e:
        print(f"  Summarization failed: {e}")
        return None


def create_notebook(channel_name, notebook_base=None):
    """Create or find an Open Notebook per channel.

    Naming convention: 'Therapy (ChannelName)' or just channel slug.
    Falls back to base name if none found.
    """
    import requests
    try:
        response = requests.get(f"{ON_URL}/api/notebooks", timeout=10)
        if response.status_code != 200:
            return None
        notebooks = response.json()

        # Derive a clean slug from channel name
        slug = channel_name.lower().strip().replace(" ", "-").replace(",", "").replace(".", "").replace("'", "")
        slug = slug[:30]  # max length

        # Check if channel already has a notebook
        words = channel_name.lower().split()
        key_words = [w for w in words if len(w) > 2 and w not in ('the', 'and', 'for')]

        for nb in notebooks:
            nb_lower = nb["name"].lower()
            # Check if any key word from channel name appears in notebook name
            match = any(kw in nb_lower for kw in key_words) or channel_name.lower().split(",")[0] in nb_lower
            if match:
                print(f"  Using existing notebook: {nb['name']}")
                return nb

        # Create new notebook
        nb_name = f"Therapy ({channel_name[:30]})"
        response = requests.post(
            f"{ON_URL}/api/notebooks",
            json={"name": nb_name, "description": f"Therapy content from YouTube channel: {channel_name}"},
            timeout=10
        )
        if response.status_code in (201, 200):
            nb = response.json()
            print(f"  Created new notebook: {nb['name']} (id: {nb['id']})")
            return nb
        else:
            print(f"  Notebook creation failed: {response.status_code} - {response.text[:200]}")
            return None
    except Exception as e:
        print(f"  Notebook creation error: {e}")
        return None


def save_to_open_notebook(title, summary, notebook=None):
    """Save summary as a note in the specified Open Notebook."""
    try:
        import requests
    except ImportError:
        print("  ERROR: requests not installed")
        return False

    try:
        if not notebook:
            print(f"  No notebook specified — skipping save")
            return False

        # Create note content
        content = f"""# {title}

{summary}

---
*Generated by YouTube Therapy Pipeline*
"""

        # Create source in Open Notebook (multipart form data)
        response = requests.post(
            f"{ON_URL}/api/sources",
            files={
                "type": (None, "text"),
                "title": (None, title),
                "content": (None, content),
            },
            timeout=60,
        )

        if response.status_code == 200:
            data = response.json()
            source_id = data.get("id", data.get("source_id", "unknown"))
            print(f"  Source created: {source_id}")

            # Link to notebook
            link_response = requests.post(
                f"{ON_URL}/api/notebooks/{notebook['id']}/sources/{source_id}"
            )
            if link_response.status_code == 200:
                print(f"  Linked to notebook: {notebook['name']}")
                return True
            else:
                print(f"  Link warning: {link_response.status_code} - {link_response.text[:200]}")
                return True  # Source created even if link failed
        else:
            print(f"  ON upload error: {response.status_code} - {response.text[:200]}")
            return False
    except Exception as e:
        print(f"  Open Notebook error: {e}")
        return False


def build_outline(videos):
    """Create a structured outline of all videos."""
    outline = []
    for i, v in enumerate(videos, 1):
        outline.append(f"{i}. [{v['published']}] [{v['video_id']}] {v['title']}")
    return "\n".join(outline)


def main():
    parser = argparse.ArgumentParser(description="YouTube Therapy Channel Pipeline")
    parser.add_argument("channel", help="YouTube channel ID or @handle")
    parser.add_argument("api_key", nargs="?", default=None, help="YouTube API key (or ~/.youtube-api-key is used)")
    parser.add_argument("--videos", type=int, default=50, help="Max videos to process (default: 50)")
    parser.add_argument("--no-summarize", action="store_true", help="Skip LLM summarization")
    parser.add_argument("--no-notebook", action="store_true", help="Skip saving to Open Notebook")
    parser.add_argument("--batch", type=int, default=5,
                        help="Batch size: process N videos, then save. "
                             "Recommended: 5-10 (avg ~7.5KB transcript × N fits in 81k context). Default: 5")
    parser.add_argument("--notebook", help="Target notebook name in Open Notebook (if --auto-notebook is off)")
    parser.add_argument("--outline-only", action="store_true", help="Only fetch video list and save outline")
    parser.add_argument("--batched", action="store_true",
                        help="Process in batches of --batch size, saving to ON after each batch")
    parser.add_argument("--whisperx-only", action="store_true",
                        help="Skip YouTube caption fetch, only use WhisperX for audio transcription")
    args = parser.parse_args()

    print("=" * 60)
    print("YouTube Therapy Pipeline")
    print("=" * 60)

    # Step 1: Resolve channel
    print(f"\n[1/6] Resolving channel...")
    api_key = get_api_key(args.api_key)
    if args.channel.startswith("@"):
        channel_id = resolve_handle(args.channel, api_key)
    else:
        channel_id = args.channel
    print(f"  Channel ID: {channel_id}")

    # Step 2: Fetch video list (respect --videos limit)
    print(f"\n[2/6] Fetching video list (max {args.videos})...")
    channel_name, all_videos = fetch_channel_videos(channel_id, api_key, args.videos)
    videos = all_videos[:args.videos]
    print(f"  Channel: {channel_name}")
    print(f"  Processing {len(videos)} videos")

    # Step 2.5: Create/find per-channel notebook
    if not args.no_notebook:
        print(f"\n[2.5/6] Setting up per-channel notebook...")
        channel_notebook = create_notebook(channel_name)
        if not channel_notebook:
            print(f"  WARNING: Could not create/find notebook. Saving to ON will be skipped.")
    else:
        channel_notebook = None

    # Save outline
    outline_path = OUTPUT_DIR / f"{channel_id}_outline.txt"
    with open(outline_path, "w") as f:
        f.write(build_outline(videos))
    print(f"\n  Outline saved to: {outline_path}")

    # If outline-only, exit here
    if args.outline_only:
        print(f"\n{'=' * 60}")
        print("Outline-only mode complete.")
        print(f"{'=' * 60}")
        return

    # Check WhisperX status before starting transcription
    print(f"\n[2.8/6] WhisperX service: {'✅ Running' if check_whisperx_running() else '⚠ Not running'}")
    if not args.whisperx_only and not check_whisperx_running():
        print("  (WhisperX not needed unless captions are missing)")

    # Step 3: Auto-transcribe (direct captions → WhisperX fallback)
    print(f"\n[3/6] Auto-transcribing (caption → WhisperX fallback)...")
    for i, video in enumerate(videos, 1):
        print(f"  [{i}/{len(videos)}] {video['title'][:50]}...")
        result = auto_transcribe(video)
        if result and result.get("transcript"):
            video["transcript"] = result["transcript"]
            transcript_path = OUTPUT_DIR / f"{video['video_id']}_transcript.txt"
            with open(transcript_path, "w") as f:
                f.write(result["transcript"])
            video["transcript_source"] = result["source"]
            print(f"    Source: {result['source']}")
        else:
            video["transcript"] = None
            print(f"    Skipped (no transcript available)")
        time.sleep(1)  # Rate limit YouTube API

    # Step 4: Summarize
    if not args.no_summarize:
        print(f"\n[4/6] Summarizing with LLM...")
        for i, video in enumerate(videos, 1):
            print(f"  [{i}/{len(videos)}] {video['title'][:50]}...")
            if video.get("transcript"):
                summary = summarize_with_llm(video["title"], video["transcript"])
                video["summary"] = summary
                if summary:
                    summary_path = OUTPUT_DIR / f"{video['video_id']}_summary.txt"
                    with open(summary_path, "w") as f:
                        f.write(f"# {video['title']}\n\n{summary}")
                    print(f"    Summarized")
                else:
                    print(f"    Summarization failed")
            else:
                print(f"    Skipping (no transcript)")
            time.sleep(1)
    else:
        print(f"\n[4/6] Skipping summarization (--no-summarize)")
        for v in videos:
            v["summary"] = None

    # Step 5: Save to Open Notebook
    if not args.no_notebook:
        print(f"\n[5/6] Saving to Open Notebook...")
        if args.batched and args.batch > 0:
            for batch_start in range(0, len(videos), args.batch):
                batch = videos[batch_start:batch_start + args.batch]
                batch_num = batch_start // args.batch + 1
                print(f"\n  --- Batch {batch_num} ({len(batch)} videos) ---")
                for i, video in enumerate(batch, 1):
                    idx = batch_start + i
                    if video.get("summary"):
                        print(f"  [{idx}/{len(videos)}] Saving: {video['title'][:50]}...")
                        success = save_to_open_notebook(video["title"], video["summary"], channel_notebook)
                        if success:
                            print(f"    Saved")
                        else:
                            print(f"    Failed")
                    else:
                        print(f"  [{idx}/{len(videos)}] Skipping (no summary): {video['title'][:30]}...")
        else:
            for i, video in enumerate(videos, 1):
                if video.get("summary"):
                    print(f"  [{i}/{len(videos)}] Saving: {video['title'][:50]}...")
                    success = save_to_open_notebook(video["title"], video["summary"], channel_notebook)
                    if success:
                        print(f"    Saved")
                    else:
                        print(f"    Failed")
                else:
                    print(f"  [{i}/{len(videos)}] Skipping (no summary): {video['title'][:30]}...")
    else:
        print(f"\n[5/6] Skipping Open Notebook (--no-notebook)")

    # Final summary
    print(f"\n{'=' * 60}")
    print("Pipeline complete!")
    print(f"  Videos processed: {len(videos)}")
    with_transcript = sum(1 for v in videos if v.get("transcript"))
    with_direct = sum(1 for v in videos if v.get("transcript") and v.get("transcript_source") == "direct")
    with_whisperx = sum(1 for v in videos if v.get("transcript") and v.get("transcript_source") == "whisperx")
    with_summary = sum(1 for v in videos if v.get("summary"))
    print(f"  With YouTube captions: {with_direct}")
    print(f"  With WhisperX transcription: {with_whisperx}")
    print(f"  Total with transcripts: {with_transcript}")
    print(f"  With summaries: {with_summary}")
    print(f"  Outline saved: {outline_path}")
    if channel_notebook:
        print(f"  Notebook: {channel_notebook['name']}")
    print(f"{'=' * 60}")


if __name__ == "__main__":
    main()
