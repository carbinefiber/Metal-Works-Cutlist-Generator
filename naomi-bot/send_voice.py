#!/usr/bin/env python3
"""Send Naomi's voice note directly to Telegram via the bot API."""

import os
import sys
import requests
from dotenv import load_dotenv
from pathlib import Path

# Load environment variables
env_path = Path(__file__).parent / ".env"
load_dotenv(env_path)

# Telegram Bot Token (Naomi's bot)
TOKEN = os.getenv("TELEGRAM_BOT_TOKEN")
if not TOKEN:
    print("ERROR: TELEGRAM_BOT_TOKEN not found in .env", file=sys.stderr)
    sys.exit(1)

# Your Telegram chat ID (from the current session)
CHAT_ID = "8540633969"

def send_voice_note(file_path):
    """Send a voice note directly to Telegram."""
    url = f"https://api.telegram.org/bot{TOKEN}/sendVoice"
    
    with open(file_path, 'rb') as f:
        files = {'voice': f}
        data = {
            'chat_id': CHAT_ID,
            'voice': f  # File object
        }
        
        response = requests.post(url, files=data)
        result = response.json()
        
        if result.get('ok'):
            print(f"Voice note sent successfully! Message ID: {result['result']['message_id']}")
            return True
        else:
            print(f"Failed to send voice note: {result}", file=sys.stderr)
            return False

def main():
    # Path to the generated WAV file
    wav_path = sys.argv[1] if len(sys.argv) > 1 else "/home/carbinefiber47/voicebox/data/generations/6b9d18f5-bf36-4d73-992f-5eba389fae23.wav"
    
    # Convert WAV to MP3 if needed (Telegram prefers OGG or MP3)
    output_mp3 = wav_path.replace('.wav', '.mp3')
    if not os.path.exists(output_mp3):
        # Convert WAV to MP3
        os.system(f'ffmpeg -y -i "{wav_path}" -ac 1 -ar 24000 "{output_mp3}" 2>/dev/null')
    
    # Send as voice note
    send_voice_note(output_mp3)

if __name__ == "__main__":
    main()
