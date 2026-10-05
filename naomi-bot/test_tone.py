#!/usr/bin/env python3
"""Generate a short test voice message to verify Naomi's encouragement tone."""
import json, requests, time, sys
from pathlib import Path

VOICEBOX_URL = "http://localhost:17493"
NAOMI_PROFILE = "72a93ac1-bec0-481d-9e27-f401000fb486"

# Short test script with encouragement style
test_script = """Hey! Naomi here, your weekly habit check-in. First off, I want you to know that showing up and trying is what matters most. Every single day you make a choice to improve, and that is worth celebrating.

You've been doing great with taking your pill — you've completed 4 out of 7 days, that is 57 percent. You are doing great, you are more than halfway there!

Brush teeth night — you completed 2 out of 7 days, that is 28 percent. Every bit counts, and you are building the habit step by step.

Here is a quick tip: Try linking your new habit to something you already do every day. For example, take your pill right after you brush your teeth at night. The existing habit becomes the trigger, and the new one follows naturally.

Remember: you are stronger than you think, and every small step counts. I believe in you, and I am proud of you for making the effort. You have got this — and you are not doing it alone. I will be right here next week to check in again. Take care, and keep going."""

print("Sending to VoiceBox...")
resp = requests.post(
    f"{VOICEBOX_URL}/speak",
    json={"text": test_script, "profile": NAOMI_PROFILE},
    timeout=30
)
resp.raise_for_status()
gen = json.loads(resp.text)
gen_id = gen.get("id")
print(f"Started gen_id={gen_id}")

# Poll for completion
status_url = f"{VOICEBOX_URL}/generate/{gen_id}/status"
for i in range(120):
    try:
        sresp = requests.get(status_url, timeout=5)
        for line in sresp.text.strip().split("\n"):
            if line.startswith("data: "):
                s = json.loads(line[6:])
                status = s.get("status")
                if status in ("done", "completed"):
                    print(f"Done after {i+1} polls")
                    time.sleep(5)
                    wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
                    for check in range(10):
                        if Path(wav_path).exists():
                            print(wav_path)
                            sys.exit(0)
                        time.sleep(0.5)
                    print(f"ERROR: Audio file not found: {wav_path}")
                    break
                elif status in ("failed", "cancelled"):
                    print(f"ERROR: VoiceBox failed: {status}")
                    sys.exit(1)
    except Exception:
        pass
    time.sleep(2)

print("ERROR: Timed out")
sys.exit(1)
