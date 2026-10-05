#!/usr/bin/env python3
"""
Naomi Bot - Telegram bot for voice messages using VoiceBox TTS.

Similar to the Tony Stark bot but uses Naomi's cloned voice (Metal Gear Solid 1).
Handles: VoiceBox TTS → Voice note delivery to Telegram.

Usage:
  1. Edit .env with your token and config
  2. python naomi_bot.py
"""

import os
import asyncio
import json
import tempfile
import subprocess
import requests
import re
import time as time_mod
from pathlib import Path
from dotenv import load_dotenv

# Load env from file
load_dotenv(Path(__file__).parent / ".env")
BOT_TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN")
if not BOT_TOKEN:
    print("ERROR: Set TELEGRAM_BOT_TOKEN in .env")
    exit(1)

# ─── Config ──────────────────────────────────────────────────────────────────
VOICEBOX_URL = os.environ.get("VOICEBOX_URL", "http://localhost:17493")
VOICEBOX_PROFILE_ID = os.environ.get("VOICEBOX_PROFILE_ID", "72a93ac1-bec0-481d-9e27-f401000fb486")
LLM_URL = os.environ.get("LLM_URL", "http://172.26.16.1:8700")
LLM_MODEL = os.environ.get("LLM_MODEL", "unsloth/Qwen3.6-35B-A3B-GGUF:UD-IQ3_XXS")

# ─── Dependencies ────────────────────────────────────────────────────────────
from telegram import Update, InputFile
from telegram.ext import ApplicationBuilder, CommandHandler, MessageHandler, filters, ContextTypes

FFMPEG_BIN = "/usr/bin/ffmpeg"


def convert_audio(input_path: str, output_path: str, format: str = "ogg",
                  ac: int = 1, ar: str = "16k") -> bool:
    """Convert audio to format expected by Telegram (16kHz mono OGG)."""
    cmd = [FFMPEG_BIN, "-y", "-i", input_path,
           "-ac", str(ac), "-ar", ar,
           "-f", format, output_path]
    result = subprocess.run(cmd, capture_output=True, text=True)
    return result.returncode == 0


def synthesize_voicetext(text: str) -> str:
    """Send text to VoiceBox TTS and wait for audio file to be generated.
    Returns the gen_id."""
    url = f"{VOICEBOX_URL}/speak"
    payload = {"text": text}
    if VOICEBOX_PROFILE_ID:
        payload["profile"] = VOICEBOX_PROFILE_ID

    resp = requests.post(url, json=payload, timeout=30)
    resp.raise_for_status()

    gen = json.loads(resp.text)
    gen_id = gen.get("id")
    if not gen_id:
        raise RuntimeError(f"Could not get generation ID: {gen}")
    print(f"[VoiceBox] Started generation {gen_id}")

    status_url = f"{VOICEBOX_URL}/generate/{gen_id}/status"
    max_retries = 120
    for i in range(max_retries):
        try:
            sresp = requests.get(status_url, timeout=5)
            for line in sresp.text.strip().split("\n"):
                if line.startswith("data: "):
                    s = json.loads(line[6:])
                    status = s.get("status")
                    if status in ("done", "completed"):
                        print(f"[VoiceBox] Generation {gen_id} done after {i+1} polls")
                        time_mod.sleep(5)  # wait for file to appear
                        wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
                        for check in range(10):
                            if Path(wav_path).exists():
                                print(f"[VoiceBox] Audio file verified after {check+1} checks")
                                return gen_id
                            time_mod.sleep(0.5)
                        raise FileNotFoundError(f"Audio file still not found after completion: {wav_path}")
                    elif status in ("failed", "cancelled"):
                        raise RuntimeError(f"VoiceBox generation failed: {status}")
        except Exception:
            pass
        time_mod.sleep(1)

    raise RuntimeError(f"VoiceBox generation timed out for gen_id={gen_id}")


def read_voicebox_audio(gen_id: str) -> bytes:
    """Read the generated WAV file directly from VoiceBox's mounted data directory."""
    wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
    if not Path(wav_path).exists():
        raise FileNotFoundError(f"Audio file not found: {wav_path}")
    with open(wav_path, "rb") as f:
        return f.read()


def summarize_output(text: str) -> str:
    """Summarize long text for voice output."""
    url = f"{LLM_URL}/v1/chat/completions"
    payload = {
        "model": LLM_MODEL,
        "messages": [
            {
                "role": "system",
                "content": "You are a concise voice-output summarizer. Summarize this text to be speakable in under 60 seconds (roughly 150 words or fewer). Preserve the original tone and key points. Do NOT add any commentary — just output the summary text directly."
            },
            {
                "role": "user",
                "content": f"Summarize this for voice output (max ~150 words, keep it natural and concise):\n\n{text}"
            }
        ],
        "temperature": 0.3,
        "max_tokens": 512
    }
    try:
        resp = requests.post(url, json=payload, timeout=120)
        resp.raise_for_status()
        result = resp.json()
        summary = result["choices"][0].get("message", {}).get("content", "").strip()
        return summary or text
    except Exception as e:
        print(f"[Summarize] LLM summarization failed: {e}, using original")
        return text


async def send_voice_message(bot, chat_id: int, audio_bytes: bytes):
    """Send audio as a voice message (not a regular audio file)."""
    from io import BytesIO
    try:
        await bot.send_chat_action(chat_id, "record_voice_note")
        await bot.send_voice(
            chat_id,
            voice=InputFile(BytesIO(audio_bytes), filename="naomi_voice.ogg"),
        )
    except Exception as e:
        print(f"[Error] Failed to send voice: {e}")
        # Fallback: send as a regular audio note
        try:
            await bot.send_audio(
                chat_id,
                audio=InputFile(BytesIO(audio_bytes), filename="naomi_voice.ogg"),
            )
        except Exception as e2:
            print(f"[Error] Fallback audio also failed: {e2}")
            await bot.send_message(chat_id, f"❌ Voice note failed: {e2}")


async def handle_send_voice(update: Update, context: ContextTypes.DEFAULT_HANDLER):
    """Handle /send_voice <text> command."""
    chat_id = update.effective_chat.id
    text = context.args
    if not text:
        await update.message.reply_text("Usage: /send_voice <text to speak>")
        return

    text = " ".join(text)
    try:
        print(f"[Naomi] Synthesizing voice for: {text[:60]}...")
        gen_id = synthesize_voicetext(text)
        audio_bytes = read_voicebox_audio(gen_id)
        await send_voice_message(bot=context.bot, chat_id=chat_id, audio_bytes=audio_bytes)
        print(f"[Naomi] Voice sent successfully (gen_id={gen_id})")
    except Exception as e:
        print(f"[Naomi] Voice generation failed: {e}")
        await update.message.reply_text(f"❌ Voice failed: {str(e)}")


async def handle_voice(update: Update, context: ContextTypes.DEFAULT_HANDLER):
    """Handle incoming voice messages — transcribe → LLM → voice response."""
    pass  # Naomi doesn't do transcription, just responds


async def handle_message(update: Update, context: ContextTypes.DEFAULT_HANDLER):
    """Handle text messages — LLM → Voice response using Naomi's voice."""
    chat_id = update.effective_chat.id
    text = update.message.text if update.message.text else update.message.caption

    if not text or text.startswith("/"):
        return

    try:
        # Generate response via LLM
        url = f"{LLM_URL}/v1/chat/completions"
        payload = {
            "model": LLM_MODEL,
            "messages": [
                {
                    "role": "system",
                    "content": "You are Naomi, a caring and thoughtful assistant. Your personality is warm, helpful, and engaging. You speak naturally and conversationally. Keep responses concise enough to speak in under 60 seconds."
                },
                {"role": "user", "content": text}
            ],
            "temperature": 0.7,
            "max_tokens": 1024
        }
        resp = requests.post(url, json=payload, timeout=120)
        resp.raise_for_status()
        result = resp.json()
        response_text = result["choices"][0]["message"]["content"].strip()
        if not response_text:
            await update.message.reply_text("Hmm, I didn't get a response. Try again?")
            return

        # Summarize if too long
        response_text = summarize_output(response_text)

        # Synthesize voice
        print(f"[Naomi] Synthesizing response: {response_text[:60]}...")
        gen_id = synthesize_voicetext(response_text)
        audio_bytes = read_voicebox_audio(gen_id)
        await send_voice_message(bot=context.bot, chat_id=chat_id, audio_bytes=audio_bytes)

    except Exception as e:
        print(f"[Naomi] Error: {e}")
        await update.message.reply_text(f"❌ Error: {str(e)}")


async def handle_command(update: Update, context: ContextTypes.DEFAULT_HANDLER):
    """Handle /commands."""
    cmd = context.command
    if cmd == "help":
        await update.message.reply_text(
            "I'm Naomi! 🤖\n"
            "• /help - Show this help\n"
            "• /send_voice <text> - Send a voice message with that text\n"
            "• Just type a message and I'll respond with my voice"
        )
    elif cmd == "send_voice":
        await handle_send_voice(update, context)
    else:
        await update.message.reply_text("Unknown command. Try /help")


if __name__ == "__main__":
    print("=" * 60)
    print("🤖 Naomi Bot starting...")
    print(f"   Profile: Naomi ({VOICEBOX_PROFILE_ID[:8]}...)")
    print(f"   VoiceBox: {VOICEBOX_URL}")
    print(f"   LLM: {LLM_URL}")
    print("=" * 60)

    # Test VoiceBox first
    try:
        test_resp = requests.post(
            f"{VOICEBOX_URL}/speak",
            json={"text": "Hello, this is a test of Naomi's voice."},
            timeout=10
        )
        test_data = json.loads(test_resp.text)
        print(f"✅ VoiceBox connection OK (gen_id: {test_data.get('id', 'unknown')})")
    except Exception as e:
        print(f"❌ VoiceBox connection failed: {e}")
        print("   Make sure VoiceBox is running and Naomi's profile exists.")

    app = ApplicationBuilder().token(BOT_TOKEN).build()

    # Handlers
    app.add_handler(CommandHandler("help", handle_command))
    app.add_handler(CommandHandler("send_voice", handle_send_voice))
    app.add_handler(MessageHandler(filters.TEXT & ~filters.COMMAND, handle_message))

    print("🎤 Naomi is listening for messages...")
    app.run_polling()
