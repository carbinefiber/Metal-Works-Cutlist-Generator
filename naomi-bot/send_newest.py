#!/usr/bin/env python3
"""Send newest VoiceBox audio to Telegram."""
import os
import requests
from pathlib import Path
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")
TELEGRAM_BOT_TOKEN = os.getenv("TELEGRAM_BOT_TOKEN")
TELEGRAM_CHAT_ID = os.getenv("TELEGRAM_CHAT_ID", "8540633969")

audio_path = "/home/carbinefiber47/voicebox/data/generations/b16d6bde-5f8e-4d44-bccc-642745ee8720.wav"
ogg_path = audio_path.replace('.wav', '.ogg')

os.system(f'ffmpeg -y -i "{audio_path}" -acodec libopus -application audio -ac 1 -ar 24000 "{ogg_path}" 2>/dev/null')

if Path(ogg_path).exists():
    url = f"https://api.telegram.org/bot{TELEGRAM_BOT_TOKEN}/sendVoice"
    with open(ogg_path, 'rb') as f:
        resp = requests.post(url, data={'chat_id': TELEGRAM_CHAT_ID}, files={'voice': f})
    result = resp.json()
    if result.get('ok'):
        print(f"✅ SENT: msg_id={result['result']['message_id']}")
    else:
        print(f"ERROR: {result}")
else:
    print(f"ERROR: {ogg_path} not found")
