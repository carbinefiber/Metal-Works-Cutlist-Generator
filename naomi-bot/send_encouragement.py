#!/usr/bin/env python3
"""Send the newest encouragement-style voice to Telegram."""
import os
import requests
from pathlib import Path
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")
TELEGRAM_BOT_TOKEN = os.getenv("TELEGRAM_BOT_TOKEN")
TELEGRAM_CHAT_ID = os.getenv("TELEGRAM_CHAT_ID", "8540633969")

ogg_path = "/tmp/naomi_encouragement.ogg"

url = f"https://api.telegram.org/bot{TELEGRAM_BOT_TOKEN}/sendVoice"
with open(ogg_path, 'rb') as f:
    resp = requests.post(url, data={'chat_id': TELEGRAM_CHAT_ID}, files={'voice': f})

result = resp.json()
if result.get('ok'):
    print(f"✅ SENT: msg_id={result['result']['message_id']}")
else:
    print(f"ERROR: {result}")
