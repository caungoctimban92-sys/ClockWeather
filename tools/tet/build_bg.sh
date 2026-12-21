#!/bin/sh
# Dựng lại toàn bộ ảnh nền từ ảnh gốc của Thuong
set -e
cd /home/user
for n in 42 43 44 45 46; do cp /home/user/bgs/c$n.png /home/user/bgs/c${n}_clean.png; done
python3 tools/dewm.py 42 43 44 45 46 >/dev/null
python3 tools/proc.py >/dev/null
python3 tools/ribbon.py 46 45
python3 - <<'PY'
from PIL import Image, ImageEnhance
import sys; sys.path.insert(0,'/home/user/tools'); import border
R='/home/claude/clockweather/app/src/main/res/drawable-nodpi/'
for n in ['42','43','44','45','46']:
    im=Image.open(f'/home/user/out/bg_{n}.png'); w,h=im.size; W=1000
    # Thuong muốn nền tươi sáng hơn một chút: sáng +12%, màu +18%
    al=im.split()[3]; rgb=ImageEnhance.Color(ImageEnhance.Brightness(im.convert('RGB')).enhance(1.12)).enhance(1.18)
    im=rgb.convert('RGBA'); im.putalpha(al)
    im=border.add(im,n)
    im.resize((W,round(h*W/w)),Image.LANCZOS).save(R+f'tetw_bg_{n}.webp','WEBP',quality=90,method=6)
for n in ['43','44','45','46']:
    im=Image.open(f'/home/user/out/tetw_today_{n}.png'); w,h=im.size
    im.resize((round(w*.75),round(h*.75)),Image.LANCZOS).save(R+f'tetw_today_{n}.webp','WEBP',quality=92,method=6)
PY
