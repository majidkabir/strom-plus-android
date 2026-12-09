"""Writes the adaptive launcher icon (res/drawable/ic_launcher_*.xml) from tools/icon.svg, the iOS app's icon.

The foreground is scaled so the ring fits the adaptive icon's safe zone (66 of 108 dp).
    python3 -I tools/icon.py
"""
import os, re

here = os.path.dirname(os.path.abspath(__file__))
res = os.path.join(os.path.dirname(here), "app/src/main/res")
svg = open(os.path.join(here, "icon.svg")).read()
A = 'xmlns:android="http://schemas.android.com/apk/res/android"'
AAPT = 'xmlns:aapt="http://schemas.android.com/aapt"'

# Ring: furthest point is ray tip + half stroke; scale that to 33 dp from the middle.
lines = re.findall(r'<line x1="([\d.]+)" y1="([\d.]+)" x2="([\d.]+)" y2="([\d.]+)" stroke="(#\w+)" stroke-width="(\d+)"', svg)
reach = max(((float(x2) - 512) ** 2 + (float(y2) - 512) ** 2) ** 0.5 + float(w) / 2 for _, _, x2, y2, _, w in lines)
scale = 32.0 / reach  # dp per svg unit
off = 54 - 512 * scale

paths = []
for x1, y1, x2, y2, c, w in lines:
    paths.append(f'        <path android:pathData="M{x1},{y1} L{x2},{y2}" android:strokeColor="{c}" android:strokeWidth="{w}" android:strokeLineCap="round" />')
bolt = re.search(r'<path d="([^"]+)"', svg).group(1)
# The bolt's own transform: translate(512 512) scale(0.42) translate(-518 -515).
fg = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Written by tools/icon.py from tools/icon.svg (the iOS app's icon). -->
<vector {A} {AAPT}
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="{off:.3f}" android:translateY="{off:.3f}" android:scaleX="{scale:.5f}" android:scaleY="{scale:.5f}">
{chr(10).join(paths)}
        <group android:translateX="512" android:translateY="512" android:scaleX="0.42" android:scaleY="0.42">
            <group android:translateX="-518" android:translateY="-515">
                <path android:pathData="{bolt}">
                    <aapt:attr name="android:fillColor">
                        <gradient android:type="linear" android:startX="0" android:startY="150" android:endX="0" android:endY="880">
                            <item android:offset="0" android:color="#FFFFE46B" />
                            <item android:offset="1" android:color="#FFFFB52E" />
                        </gradient>
                    </aapt:attr>
                </path>
            </group>
        </group>
    </group>
</vector>
'''
bg = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Written by tools/icon.py: the iOS icon's blue. -->
<vector {A} {AAPT}
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="108" android:endY="108">
                <item android:offset="0" android:color="#FF14245F" />
                <item android:offset="1" android:color="#FF1473B8" />
            </gradient>
        </aapt:attr>
    </path>
</vector>
'''
# Themed (monochrome) icon: the ring and bolt in one colour.
mono_paths = [p.replace(re.search(r'strokeColor="(#\w+)"', p).group(0), 'android:strokeColor="#FFFFFFFF"') for p in paths]
mono = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Written by tools/icon.py: themed icon (Android 13+). -->
<vector {A}
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="{off:.3f}" android:translateY="{off:.3f}" android:scaleX="{scale:.5f}" android:scaleY="{scale:.5f}">
{chr(10).join(mono_paths)}
        <group android:translateX="512" android:translateY="512" android:scaleX="0.42" android:scaleY="0.42">
            <group android:translateX="-518" android:translateY="-515">
                <path android:pathData="{bolt}" android:fillColor="#FFFFFFFF" />
            </group>
        </group>
    </group>
</vector>
'''
adaptive = f'''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon {A}>
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
'''
os.makedirs(f"{res}/drawable", exist_ok=True)
os.makedirs(f"{res}/mipmap-anydpi", exist_ok=True)
open(f"{res}/drawable/ic_launcher_foreground.xml", "w").write(fg)
open(f"{res}/drawable/ic_launcher_background.xml", "w").write(bg)
open(f"{res}/drawable/ic_launcher_monochrome.xml", "w").write(mono)
open(f"{res}/mipmap-anydpi/ic_launcher.xml", "w").write(adaptive)
print(f"scale {scale:.5f}, offset {off:.2f}")
