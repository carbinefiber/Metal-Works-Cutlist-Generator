#!/usr/bin/env python3
"""
YouTube Therapy Channel Pipeline
=================================
Fetch channel videos → Transcribe → Summarize → Save to Open Notebook

Usage:
    python3 /home/carbinefiber47/youtube-therapy-pipeline.py <channel_id|handle> <youtube_api_key> [--videos N] [--no-summarize] [--no-notebook] [--notebook NAME]

Prerequisites:
    - YouTube Data API v3 key (free, 10K units/day)
    - LLM at 172.26.16.1:8700 (Qwen3.6)
    - Open Notebook at localhost:5055
    - yt-dlp (pip install yt-dlp) — optional, only for audio download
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
OUTPUT_DIR = Path("/tmp/therapy-pipeline")
OUTPUT_DIR.mkdir(exist_ok=True)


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
    # Search for a recent video by this channel
    url = f"{YT_API_BASE}/search?part=snippet&q={handle}&type=video&order=date&maxResults=1&key={api_key}"
    data = api_request(url)
    if data and data.get("items"):
        snippet = data["items"][0].get("snippet", {})
        # Check if channelId is in the snippet (newer API format)
        cid = snippet.get("channelId")
        if cid:
            return cid
        # Fallback: use resource's channel ID if available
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
        import youtube_transcript_api
    except ImportError:
        print("  ERROR: youtube_transcript_api not installed. Run: pip install youtube-transcript-api")
        return None

    try:
        transcript_list = youtube_transcript_api.YouTubeTranscriptApi.list_transcripts(video_id)
        # Get English transcript, fall back to any
        try:
            transcript = transcript_list.find_manually_created_transcript(["en", "en-gb"]).fetch()
        except youtube_transcript_api.YouTubeTranscriptAPI.Error:
            try:
                transcript = transcript_list.find_generated_transcript(["en"]).fetch()
            except youtube_transcript_api.YouTubeTranscriptAPI.Error:
                transcript = transcript_list.find_generated_transcript(["en", "en-gb"]).fetch()
                if not transcript:
                    transcript = transcript_list.find_manually_created_transcript(None).fetch()

        full_text = ""
        segments = []
        for entry in transcript:
            full_text += entry["text"] + " "
            segments.append({
                "text": entry["text"],
                "duration": entry.get("duration", 0),
            })

        return {
            "text": full_text.strip(),
            "segments": segments,
            "language": "en",
        }
    except Exception as e:
        print(f"  Transcript error: {e}")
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


def transcribe_with_whisperx(audio_path, whisperx_url="http://192.168.1.34:8080"):
    """Send audio to WhisperX API for transcription."""
    try:
        import requests
    except ImportError:
        print("  ERROR: requests not installed. Install with: pip install requests")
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
            full_text = " ".join(seg["text"] for seg in data.get("transcript", []))
            return {
                "text": full_text,
                "segments": data.get("transcript", []),
                "duration": data.get("duration", 0),
                "language": data.get("language", "en"),
            }
        else:
            print(f"  WhisperX error: {response.status_code} - {response.text[:200]}")
            return None
    except Exception as e:
        print(f"  Transcription failed: {e}")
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


def save_to_open_notebook(title, summary, notebook_name=None):
    """Save summary as a note in Open Notebook."""
    try:
        import requests
    except ImportError:
        print("  ERROR: requests not installed")
        return False

    try:
        # Get notebooks
        response = requests.get(f"{ON_URL}/api/notebooks", timeout=10)
        if response.status_code != 200:
            print(f"  Open Notebook error: {response.status_code}")
            return False

        notebooks = response.json()
        # Find target notebook or use first
        target_nb = None
        if notebook_name:
            for nb in notebooks:
                if notebook_name.lower() in nb["name"].lower():
                    target_nb = nb
                    break
            if not target_nb:
                print(f"  Notebook '{notebook_name}' not found. Available:")
                for nb in notebooks:
                    print(f"    - {nb['name']}")
                return False
        else:
            target_nb = notebooks[0] if notebooks else None

        if not target_nb:
            print("  No notebooks available")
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
                f"{ON_URL}/api/notebooks/{target_nb['id']}/sources/{source_id}"
            )
            if link_response.status_code == 200:
                print(f"  Linked to notebook: {target_nb['name']}")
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
    parser.add_argument("api_key", help="YouTube Data API v3 key")
    parser.add_argument("--videos", type=int, default=50, help="Max videos to process (default: 50)")
    parser.add_argument("--transcribe", choices=["direct", "whisperx"], default="direct",
                        help="Transcription method: direct (youtube-transcript-api) or whisperx (OMV GPU)")
    parser.add_argument("--no-summarize", action="store_true", help="Skip LLM summarization")
    parser.add_argument("--no-notebook", action="store_true", help="Skip saving to Open Notebook")
    parser.add_argument("--notebook", help="Target notebook name in Open Notebook")
    parser.add_argument("--outline-only", action="store_true", help="Only fetch video list and save outline")
    args = parser.parse_args()

    print("=" * 60)
    print("YouTube Therapy Pipeline")
    print("=" * 60)

    # Step 1: Resolve channel
    print(f"\n[1/6] Resolving channel...")
    if args.channel.startswith("@"):
        channel_id = resolve_handle(args.channel, args.api_key)
    else:
        channel_id = args.channel
    print(f"  Channel ID: {channel_id}")

    # Step 2: Fetch video list
    print(f"\n[2/6] Fetching video list (max {args.videos})...")
    channel_name, videos = fetch_channel_videos(channel_id, args.api_key, args.videos)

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

    # Step 3: Transcribe
    print(f"\n[3/6] Transcribing via {args.transcribe}...")
    if args.transcribe == "whisperx":
        for i, video in enumerate(videos, 1):
            print(f"  [{i}/{len(videos)}] {video['title'][:50]}...")
            audio_path = download_audio(video["video_id"])
            if audio_path:
                result = transcribe_with_whisperx(audio_path)
                if result:
                    video["transcript"] = result["text"]
                    transcript_path = OUTPUT_DIR / f"{video['video_id']}_transcript.txt"
                    with open(transcript_path, "w") as f:
                        f.write(result["text"])
                    print(f"    Transcribed ({result['duration']}s): {video['title'][:40]}...")
                    try:
                        os.remove(audio_path)
                    except:
                        pass
                else:
                    video["transcript"] = None
            else:
                video["transcript"] = None
            time.sleep(2)
    else:
        # Direct transcript fetch (no audio download needed)
        for i, video in enumerate(videos, 1):
            print(f"  [{i}/{len(videos)}] {video['title'][:50]}...")
            result = fetch_transcript_direct(video["video_id"])
            if result:
                video["transcript"] = result["text"]
                transcript_path = OUTPUT_DIR / f"{video['video_id']}_transcript.txt"
                with open(transcript_path, "w") as f:
                    f.write(result["text"])
                print(f"    Transcript fetched: {video['title'][:40]}...")
            else:
                video["transcript"] = None
                print(f"    No transcript available")
            time.sleep(1)

    # Step 4: Summarize
    if not args.no_summarize:
        print(f"\n[4/6] Summarizing with LLM...")
        for i, video in enumerate(videos, 1):
            print(f"  [{i}/{len(videos)}] {video['title'][:50]}...")
            if video.get("transcript"):
                summary = summarize_with_llm(video["title"], video["transcript"])
                video["summary"] = summary
                if summary:
                    # Save summary to file
                    summary_path = OUTPUT_DIR / f"{video['video_id']}_summary.txt"
                    with open(summary_path, "w") as f:
                        f.write(f"# {video['title']}\n\n{summary}")
                    print(f"    Summarized: {video['title'][:40]}...")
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
        for i, video in enumerate(videos, 1):
            if video.get("summary"):
                print(f"  [{i}/{len(videos)}] Saving: {video['title'][:50]}...")
                success = save_to_open_notebook(video["title"], video["summary"], args.notebook)
                if success:
                    print(f"    Saved to Open Notebook")
                else:
                    print(f"    Failed to save")
            else:
                print(f"  [{i}/{len(videos)}] Skipping (no summary): {video['title'][:30]}...")
            time.sleep(1)
    else:
        print(f"\n[5/6] Skipping Open Notebook (--no-notebook)")

    # Final summary
    print(f"\n{'=' * 60}")
    print("Pipeline complete!")
    print(f"  Videos processed: {len(videos)}")
    with_transcript = sum(1 for v in videos if v.get("transcript"))
    with_summary = sum(1 for v in videos if v.get("summary"))
    print(f"  With transcripts: {with_transcript}")
    print(f"  With summaries: {with_summary}")
    print(f"  Outline saved: {outline_path}")
    print(f"{'=' * 60}")


if __name__ == "__main__":
    main()
