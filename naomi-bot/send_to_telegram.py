#!/usr/bin/env python3
"""Send a voice note to Telegram using Naomi's bot token."""
import os
import json
import requests
from pathlib import Path
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")
TELEGRAM_BOT_TOKEN = os.getenv("TELEGRAM_BOT_TOKEN")
TELEGRAM_CHAT_ID = os.getenv("TELEGRAM_CHAT_ID", "8540633969")

def send_telegram_voice(audio_path):
    """Send audio file as voice note to Telegram."""
    # Telegram only accepts OGG or M4P for voice notes (not MP3/WAV)
    # Convert to OGG — always write to /tmp/ to avoid restricted directories
    ogg_path = f"/tmp/voice_{Path(audio_path).stem}.ogg"
    if not Path(ogg_path).exists():
        rc = os.system(
            f'ffmpeg -y -i "{audio_path}" -acodec libopus '
            f'-application audio -ac 1 -ar 24000 "{ogg_path}" 2>&1 | tail -1'
        )
        if rc != 0 or not Path(ogg_path).exists():
            raise ValueError(f"Failed to convert to OGG (rc={rc})")
    
    # Send via Telegram Bot API
    url = f"https://api.telegram.org/bot{TELEGRAM_BOT_TOKEN}/sendVoice"
    with open(ogg_path, 'rb') as f:
        resp = requests.post(url, data={'chat_id': TELEGRAM_CHAT_ID}, files={'voice': f})
    
    result = resp.json()
    if result.get('ok'):
        msg_id = result['result']['message_id']
        print(f"✅ SENT: msg_id={msg_id}")
        return True
    else:
        raise ValueError(f"Telegram API error: {result}")

if __name__ == "__main__":
    import sys
    if len(sys.argv) > 1:
        audio_path = sys.argv[1]
    else:
        print("Usage: send_to_telegram.py <audio_path>")
        sys.exit(1)
    
    if not Path(audio_path).exists():
        print(f"ERROR: File not found: {audio_path}")
        sys.exit(1)
    
    print(f"Sending: {audio_path} ({Path(audio_path).stat().st_size} bytes)")
    send_telegram_voice(audio_path)
