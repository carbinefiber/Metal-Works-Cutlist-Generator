#!/usr/bin/env python3
"""
Generate voice audio via VoiceBox with encouragement and tips style.

Usage:
  echo "<text>" | python3 generate_voice.py
  echo "<text>" | python3 generate_voice.py -p <profile_id>

Outputs: the full filesystem path to the generated WAV file (for MEDIA: delivery)
"""

import sys
import json
import requests
import time
from pathlib import Path
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")

VOICEBOX_URL = "http://localhost:17493"
DEFAULT_PROFILE = "72a93ac1-bec0-481d-9e27-f401000fb486"  # Naomi

def main():
    # Parse args
    args = sys.argv[1:]
    profile = DEFAULT_PROFILE
    while args:
        if args[0] == "-p" and len(args) > 1:
            profile = args[1]
            args = args[2:]
        else:
            break

    # Read text from stdin
    text = open("/tmp/voice_script.txt").read().strip()

    # Send to VoiceBox
    resp = requests.post(
        f"{VOICEBOX_URL}/speak",
        json={"text": text, "profile": profile},
        timeout=30
    )
    resp.raise_for_status()
    gen = json.loads(resp.text)
    gen_id = gen.get("id")
    if not gen_id:
        print(f"ERROR: No gen_id in response: {gen}", file=sys.stderr)
        sys.exit(1)

    print(f"[VoiceBox] Started gen_id={gen_id}", file=sys.stderr)

    # Poll for completion
    status_url = f"{VOICEBOX_URL}/generate/{gen_id}/status"
    for i in range(300):  # 5 min max
        try:
            sresp = requests.get(status_url, timeout=5)
            for line in sresp.text.strip().split("\n"):
                if line.startswith("data: "):
                    s = json.loads(line[6:])
                    status = s.get("status")
                    if status in ("done", "completed"):
                        print(f"[VoiceBox] Done after {i+1} polls", file=sys.stderr)
                        time.sleep(5)  # wait for file
                        wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
                        for check in range(10):
                            if Path(wav_path).exists():
                                print(wav_path)
                                sys.exit(0)
                            time.sleep(0.5)
                        print(f"ERROR: Audio file not found: {wav_path}", file=sys.stderr)
                        sys.exit(1)
                    elif status in ("failed", "cancelled"):
                        print(f"ERROR: VoiceBox failed: {status}", file=sys.stderr)
                        sys.exit(1)
        except Exception:
            pass
        time.sleep(1)

    print("ERROR: Timed out", file=sys.stderr)
    sys.exit(1)

if __name__ == "__main__":
    main()
