#!/bin/bash
# Renders one of these pages to a PNG of exactly its size with headless Chrome: render.sh page.html out.png WIDTH HEIGHT
CHROME="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
cd "$(dirname "$0")"
"$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 --allow-file-access-from-files \
  --default-background-color=00000000 --window-size="$3,$4" --screenshot="$2" "file://$PWD/$1" >/dev/null 2>&1
