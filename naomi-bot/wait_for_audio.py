#!/usr/bin/env python3
import json
import time
import urllib.request

gen_id = "6b9d18f5-bf36-4d73-992f-5eba389fae23"
url = f"http://localhost:17493/generate/{gen_id}/status"
end = time.time() + 180
while time.time() < end:
    try:
        req = urllib.request.Request(url, method='GET')
        req.add_header('Accept', 'application/json')
        with urllib.request.urlopen(req, timeout=10) as r:
            raw = r.read().decode()
            # Parse SSE or plain JSON
            for line in raw.split('\n'):
                if line.startswith('data: '):
                    s = json.loads(line[6:])
                    status = s.get('status')
                    if status in ('done', 'completed'):
                        wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
                        print(wav_path)
                        exit(0)
                    elif status in ('failed', 'cancelled'):
                        print(f"FAILED: {status}", flush=True)
                        exit(1)
                    print(f"status={status}", flush=True)
                elif line.strip():
                    try:
                        s = json.loads(line)
                        status = s.get('status')
                        if status in ('done', 'completed'):
                            wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
                            print(wav_path)
                            exit(0)
                    except:
                        pass
    except Exception as e:
        pass
    time.sleep(2)

# If not found via status, just check if file appeared
wav_path = f"/home/carbinefiber47/voicebox/data/generations/{gen_id}.wav"
import os
if os.path.exists(wav_path):
    print(wav_path)
else:
    print("TIMED OUT", flush=True)
    exit(1)
