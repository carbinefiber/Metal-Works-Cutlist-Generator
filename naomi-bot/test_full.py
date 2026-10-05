#!/usr/bin/env python3
"""Generate and send a test voice message with encouragement style."""
import sys
import os
import json
import requests
from pathlib import Path
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")
TELEGRAM_BOT_TOKEN = os.getenv("TELEGRAM_BOT_TOKEN")
TELEGRAM_CHAT_ID = "8540633969"
VOICEBOX_URL = "http://localhost:17493"
NAOMI_PROFILE = "72a93ac1-bec0-481d-9e27-f401000fb486"

def build_script(habit_data):
    data = json.loads(habit_data) if habit_data.strip() else {}
    habits = data.get("habits", [])
    active = [h for h in habits if h.get("rate", 0) > 0]
    zero = [h for h in habits if h.get("rate", 0) == 0]
    
    script = "Hey! Naomi here, your weekly habit check-in.\n\n"
    script += "First off, I want you to know that showing up and trying is what matters most. "
    script += "Every single day you make a choice to improve, and that is worth celebrating.\n\n"
    
    if active:
        script += "Let's talk about the habits you are doing well with this week.\n\n"
        for h in active:
            name = h.get("name", "Unnamed")
            rate = h.get("rate", 0)
            completed = h.get("completed", 0)
            total = h.get("total", 1)
            script += f"{name}: You completed {completed} out of {total} days, that is {rate} percent.\n"
            if rate >= 80:
                script += "That is amazing work! You are really crushing this one.\n"
            elif rate >= 50:
                script += "You are doing great — you are more than halfway there.\n"
            else:
                script += "Every bit counts, and you are building the habit step by step.\n"
            script += "\n"
    else:
        script += "I know some weeks can be tough, and it is okay. "
        script += "What matters is that you are still here, still trying.\n\n"
    
    if active:
        script += "Here are a few tips to keep your momentum going:\n\n"
        script += "Tip one: Try linking your new habit to something you already do every day. "
        script += "For example, if you are working on medication, take your pill right after you brush your teeth at night. "
        script += "The existing habit becomes the trigger, and the new one follows naturally.\n\n"
        script += "Tip two: Make the first step so small it feels almost silly. "
        script += "If you want to start exercising, do not think about a full workout. Just think about putting on your sneakers. "
        script += "Once you are out the door, you will likely keep going — but the goal is just the sneakers.\n\n"
        script += "Tip three: Be kind to yourself when you miss a day. "
        script += "One missed day does not erase all the progress you have made. "
        script += "It is not about being perfect — it is about being consistent over time.\n\n"
    else:
        script += "Here are a few tips that might help:\n\n"
        script += "Tip one: Start with just one habit. Do not try to change everything at once. "
        script += "Pick the thing that, if you nailed it, would make the biggest difference in your day.\n\n"
        script += "Tip two: Tie it to something you already do. Brush your teeth, then take your pill. "
        script += "Make the bed, then do ten burpies. Existing habits are the best anchors.\n\n"
        script += "Tip three: Be gentle with yourself. Some weeks just get overwhelming, "
        script += "and that is completely normal. You do not have to restart from zero — you just pick up where you left off.\n\n"
    
    script += "Remember: you are stronger than you think, and every small step counts. "
    script += "I believe in you, and I am proud of you for making the effort. "
    script += "You have got this — and you are not doing it alone. "
    script += "I will be right here next week to check in again. Take care, and keep going.\n"
    return script

def send_voice(audio_path):
    ogg_path = str(audio_path).replace('.wav', '.ogg')
    os.system(f'ffmpeg -y -i "{audio_path}" -acodec libopus -application audio -ac 1 -ar 24000 "{ogg_path}" 2>/dev/null')
    if not Path(ogg_path).exists():
        raise ValueError("Failed to convert to OGG")
    url = f"https://api.telegram.org/bot{TELEGRAM_BOT_TOKEN}/sendVoice"
    with open(ogg_path, 'rb') as f:
        resp = requests.post(url, data={'chat_id': TELEGRAM_CHAT_ID}, files={'voice': f})
    result = resp.json()
    if result.get('ok'):
        print(f"SENT: Voice note delivered (msg_id={result['result']['message_id']})")
        return True
    else:
        raise ValueError(f"Telegram API error: {result}")

def main():
    # Sample habit data (would come from beaver habits website in production)
    habit_data = '{"habits": [{"name": "Brush teeth night", "completed": 2, "total": 7, "rate": 28}, {"name": "Take pill", "completed": 4, "total": 7, "rate": 57}]}'
    
    script = build_script(habit_data)
    print(f"[VoiceScript] Built {len(script)} characters", file=sys.stderr)
    
    # Generate via VoiceBox
    resp = requests.post(
        f"{VOICEBOX_URL}/speak",
        json={"text": script, "profile": NAOMI_PROFILE},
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
    for i in range(120):
        try:
            sresp = requests.get(status_url, timeout=5)
            for line in sresp.text.strip().split("\n"):
                if line.startswith("data: "):
                    s = json.loads(line[6:])
                    status = s.get("status")
                    if status in ("done", "completed"):
                        print(f"[VoiceBox] Done after {i+1} polls", file=sys.stderr)
                        import time
                        time.sleep(5)
                        wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
                        if Path(wav_path).exists():
                            print(f"[VoiceBox] Generated: {wav_path}", file=sys.stderr)
                            send_voice(wav_path)
                            return
                        else:
                            print(f"ERROR: Audio file not found: {wav_path}", file=sys.stderr)
                            break
                    elif status in ("failed", "cancelled"):
                        print(f"ERROR: VoiceBox failed: {status}", file=sys.stderr)
                        sys.exit(1)
        except Exception:
            pass
        time.sleep(2)
    
    print("ERROR: Timed out", file=sys.stderr)
    sys.exit(1)

if __name__ == "__main__":
    main()
