#!/usr/bin/env bash
# yt-timeline.sh - Simple YouTube channel timeline
# Usage: ./yt-timeline.sh <CHANNEL_ID|HANDLE> <API_KEY> [NUM_VIDEOS]
#
# Example:
#   ./yt-timeline.sh UCNvAKqESW4CgpTEMBfJSYxA AIzaSy... 20
set -euo pipefail

CHANNEL="${1:?Usage: yt-timeline.sh <CHANNEL_ID|HANDLE> <API_KEY> [NUM_VIDEOS]}"
API_KEY="$2"
NUM="${3:-50}"

# Resolve @handle to channel ID
CHANNEL_ID="$CHANNEL"
if [[ "$CHANNEL" == @* ]]; then
  CHANNEL_ID=$(curl -s "https://www.googleapis.com/youtube/v3/search?part=snippet&q=${CHANNEL}&type=video&order=date&maxResults=1&key=$API_KEY" \
    | python3 -c "
import sys, json
data = json.load(sys.stdin)
if data.get('items'):
    print(data['items'][0]['id']['channelId'])
else:
    print('ERROR: Could not resolve channel handle', file=sys.stderr)
    sys.exit(1)
")
fi

echo "Channel ID: $CHANNEL_ID"
echo "---"

# Fetch channel info
CHANNEL_INFO=$(curl -s "https://www.googleapis.com/youtube/v3/channels?part=snippet,contentDetails&id=$CHANNEL_ID&key=$API_KEY")

# Get uploads playlist ID
UPLOADS Playlist=$(echo "$CHANNEL_INFO" | python3 -c "
import sys, json
data = json.load(sys.stdin)
print(data['items'][0]['contentDetails']['relatedPlaylists']['uploads'])
")

# Fetch videos
VIDEOS=$(curl -s "https://www.googleapis.com/youtube/v3/playlistItems?part=snippet&playlistId=$UPLOADS_PLAYLIST_ID&maxResults=$NUM&key=$API_KEY")

echo "$VIDEOS" | python3 -c "
import sys, json

data = json.load(sys.stdin)
for i, item in enumerate(data['items'], 1):
    snippet = item['snippet']
    title = snippet['title'].strip()
    published = snippet['publishedAt'][:10]
    video_id = snippet['resourceId']['videoId']
    print(f'{published} | {title} | https://youtu.be/{video_id}')
"

echo "---"
echo "Done."
