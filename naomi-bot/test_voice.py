#!/usr/bin/env python3
"""Test VoiceBox generation with Naomi's profile."""
import sys
sys.path.insert(0, '/home/carbinefiber47/naomi-bot')
from generate_voice import main as gen_main
import io
import sys

# Override stdin
test_text = "This is a test of Naomi's voice. Hello Jared, this is your weekly habit review."
old_stdin = sys.stdin
sys.stdin = io.StringIO(test_text)
sys.argv = ['test', '-p', '72a93ac1-bec0-481d-9e27-f401000fb486']

try:
    gen_main()
except SystemExit as e:
    if e.code == 0:
        pass  # success - path was printed
    else:
        print(f"Exit code: {e.code}", file=sys.stderr)
