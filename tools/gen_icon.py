#!/usr/bin/env python3
"""Génère l'icône de l'appli (vector drawables adaptatifs) : gros plan sur la carte
« Morse Code », centré sur l'antenne entre T (trait, LED rouge) et E (point, LED verte).
Coordonnées lues dans PcbLayout.kt.

Usage : python3 tools/gen_icon.py   (réécrit app/src/main/res/drawable/ic_launcher_*.xml)
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LAYOUT = ROOT / "app/src/main/java/com/morsepro/app/morse/PcbLayout.kt"
OUT = ROOT / "app/src/main/res/drawable"

# Zone sûre d'une icône adaptative : cercle de 66 dp au centre du canevas 108 dp.
CX, CY = 296.5, 128.0             # centre du cadrage : l'antenne, entre T et E
VISIBLE = 235.0                   # unités de carte couvertes par le cercle sûr de 66 dp
S = 66.0 / VISIBLE
OX, OY = 54 - CX * S, 54 - CY * S

GOLD, GOLD_L = "#FFC9A867", "#FFE8CF95"
RED, GREEN = "#FFFF2B2B", "#FF2BFF5A"
LIT = {"T": RED, "E": GREEN}

src = LAYOUT.read_text()
nodes = {m[0]: (float(m[1]), float(m[2]), m[3]) for m in
         re.findall(r"PcbNode\('(\w)', ([\d.]+)f, ([\d.]+)f, NodeShape\.(\w+)", src)}
traces = re.findall(r"Trace\(([\d.]+)f, ([\d.]+)f, ([\d.]+)f, ([\d.]+)f\)", src)


def X(v): return OX + float(v) * S
def Y(v): return OY + float(v) * S
def f(v): return f"{v:.2f}"


def rrect(cx, cy, w, h, r):
    x0, y0, W, H, R = X(cx - w / 2), Y(cy - h / 2), w * S, h * S, r * S
    return (f"M{f(x0 + R)},{f(y0)} H{f(x0 + W - R)} A{f(R)},{f(R)} 0 0 1 {f(x0 + W)},{f(y0 + R)} "
            f"V{f(y0 + H - R)} A{f(R)},{f(R)} 0 0 1 {f(x0 + W - R)},{f(y0 + H)} "
            f"H{f(x0 + R)} A{f(R)},{f(R)} 0 0 1 {f(x0)},{f(y0 + H - R)} "
            f"V{f(y0 + R)} A{f(R)},{f(R)} 0 0 1 {f(x0 + R)},{f(y0)} Z")


def circle(cx, cy, r):
    x0, y0, R = X(cx), Y(cy), r * S
    return f"M{f(x0 - R)},{f(y0)} a{f(R)},{f(R)} 0 1,0 {f(2 * R)},0 a{f(R)},{f(R)} 0 1,0 {f(-2 * R)},0 Z"


def node_path(shape, cx, cy):
    if shape == "CIRCLE":
        return circle(cx, cy, 20)
    w, h = (54, 32) if shape == "RECT_H" else (30, 54)
    return rrect(cx, cy, w, h, 4)


def path(data, fill=None, stroke=None, width=None, cap="round", join="round"):
    a = [f'android:pathData="{data}"']
    if fill: a.append(f'android:fillColor="{fill}"')
    if stroke:
        a += [f'android:strokeColor="{stroke}"', f'android:strokeWidth="{f(width * S)}"',
              f'android:strokeLineCap="{cap}"', f'android:strokeLineJoin="{join}"']
    return "    <path " + " ".join(a) + " />"


def radial(data, cx, cy, r, colors):
    stops = "\n".join(f'                <item android:offset="{o}" android:color="{c}" />' for o, c in colors)
    return f"""    <path android:pathData="{data}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="radial" android:centerX="{f(X(cx))}" android:centerY="{f(Y(cy))}"
                android:gradientRadius="{f(r * S)}">
{stops}
            </gradient>
        </aapt:attr>
    </path>"""


def letter(ch, cx, cy, h=30.0):
    """Lettres T et E tracées en traits (une police n'existe pas dans un vector drawable)."""
    w = h * 0.7
    l, r, t, b = cx - w / 2, cx + w / 2, cy - h / 2, cy + h / 2
    if ch == "T":
        return f"M{f(X(l))},{f(Y(t))} H{f(X(r))} M{f(X(cx))},{f(Y(t))} V{f(Y(b))}"
    if ch == "E":
        return (f"M{f(X(r))},{f(Y(t))} H{f(X(l))} V{f(Y(b))} H{f(X(r))} "
                f"M{f(X(l))},{f(Y(cy))} H{f(X(r - w * 0.15))}")
    raise ValueError(ch)


def build(mono=False):
    gold = "#FFFFFFFF" if mono else GOLD
    out = []
    if not mono:
        # Plaque noire avec une légère lumière au centre.
        out.append(radial("M0,0 H108 V108 H0 Z", CX, CY + 10, 190,
                          [(0, "#FF1E1B17"), (0.6, "#FF0E0D0B"), (1, "#FF050505")]))
    # Pistes (débordent du cadre : on voit que la carte continue).
    out.append(path(" ".join(f"M{f(X(a))},{f(Y(b))} L{f(X(c))},{f(Y(e))}" for a, b, c, e in traces),
                    stroke=gold, width=7))
    # Antenne : triangle, « V » intérieur et pied.
    out.append(path(f"M{f(X(274))},{f(Y(78))} L{f(X(336))},{f(Y(78))} L{f(X(305))},{f(Y(120))} Z",
                    stroke=gold, width=7))
    out.append(path(f"M{f(X(289))},{f(Y(86))} L{f(X(305))},{f(Y(110))} L{f(X(321))},{f(Y(86))} "
                    f"M{f(X(305))},{f(Y(86))} L{f(X(305))},{f(Y(110))}", stroke=gold, width=5))
    # Halos des LED allumées.
    if not mono:
        for L, c in LIT.items():
            x, y, _ = nodes[L]
            out.append(radial(circle(x, y, 52), x, y, 52,
                              [(0, "#B0" + c[3:]), (0.45, "#40" + c[3:]), (1, "#00" + c[3:])]))
    # LED.
    for L, (x, y, sh) in nodes.items():
        p = node_path(sh, x, y)
        if mono:
            out.append(path(p, fill=gold if L in LIT else None, stroke=gold, width=6))
        elif L in LIT:
            out.append(radial(p, x, y, 30, [(0, "#FFFFFFFF"), (0.45, LIT[L]), (1, LIT[L])]))
            out.append(path(p, stroke=GOLD_L, width=6))
        else:
            out.append(path(p, fill="#FF0C0C0C", stroke=gold, width=6))
    # Étiquettes T et E au-dessus de leur LED.
    out.append(path(letter("T", 248, 108) + " " + letter("E", 345, 108),
                    stroke=GOLD_L if not mono else gold, width=6.5, cap="square", join="miter"))
    body = "\n".join(out)
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Généré par tools/gen_icon.py : gros plan sur l'antenne de la carte « Morse Code »
     (ne pas éditer à la main). -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
{body}
</vector>
"""


(OUT / "ic_launcher_foreground.xml").write_text(build())
(OUT / "ic_launcher_monochrome.xml").write_text(build(mono=True))
print("ok")
