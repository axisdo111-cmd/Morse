#!/usr/bin/env python3
"""Génère les images de la fiche Google Play :

  - icon.png (512 x 512) : l'icône de l'appli, convertie depuis ses dessins vectoriels
    (res/drawable/ic_launcher_foreground.xml sur le fond @color/launcher_background) ;
  - featureGraphic.png (1024 x 500) : l'image de présentation, avec la carte allumée
    reprise de la 1re capture d'écran (phoneScreenshots/1_*.png).

Le rendu passe par Chrome (ou Chromium) en mode sans écran.

Usage : python3 tools/generate_store_graphics.py
"""
import re
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
OUT = ROOT / "fastlane/metadata/android/fr-FR/images"
A = "{http://schemas.android.com/apk/res/android}"


def color(argb: str) -> str:
    """#AARRGGBB (Android) -> rgba() (SVG/CSS)."""
    h = argb.lstrip("#")
    if len(h) == 6:
        h = "FF" + h
    a, r, g, b = (int(h[i:i + 2], 16) for i in (0, 2, 4, 6))
    return f"rgba({r},{g},{b},{a / 255:.3f})"


def vector_to_svg(xml_path: Path, background: str, size: int) -> str:
    """Convertit un vector drawable (chemins, dégradés radiaux) en SVG."""
    root = ET.parse(xml_path).getroot()
    vw, vh = root.get(A + "viewportWidth"), root.get(A + "viewportHeight")
    defs, body = [], []
    for i, p in enumerate(root.iter("path")):
        attrs = [f'd="{p.get(A + "pathData")}"']
        fill = p.get(A + "fillColor")
        grad = p.find("{http://schemas.android.com/aapt}attr/gradient")
        if grad is not None:
            stops = "".join(
                f'<stop offset="{it.get(A + "offset")}" stop-color="{color(it.get(A + "color"))}"/>'
                for it in grad.iter("item")
            )
            defs.append(
                f'<radialGradient id="g{i}" gradientUnits="userSpaceOnUse" cx="{grad.get(A + "centerX")}" '
                f'cy="{grad.get(A + "centerY")}" r="{grad.get(A + "gradientRadius")}">{stops}</radialGradient>'
            )
            attrs.append(f'fill="url(#g{i})"')
        else:
            attrs.append(f'fill="{color(fill)}"' if fill else 'fill="none"')
        stroke = p.get(A + "strokeColor")
        if stroke:
            attrs += [
                f'stroke="{color(stroke)}"',
                f'stroke-width="{p.get(A + "strokeWidth", "1")}"',
                f'stroke-linecap="{p.get(A + "strokeLineCap", "butt")}"',
                f'stroke-linejoin="{p.get(A + "strokeLineJoin", "miter")}"',
            ]
        body.append(f"<path {' '.join(attrs)}/>")
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 {vw} {vh}">'
        f'<defs>{"".join(defs)}</defs><rect width="{vw}" height="{vh}" fill="{background}"/>'
        f'{"".join(body)}</svg>'
    )


def chrome() -> str:
    for name in ("google-chrome", "chromium", "chromium-browser"):
        if shutil.which(name):
            return name
    sys.exit("Chrome ou Chromium introuvable.")


def render(html: str, width: int, height: int, out: Path, mode: str = "RGB") -> None:
    with tempfile.TemporaryDirectory() as tmp:
        page = Path(tmp) / "page.html"
        page.write_text(html, encoding="utf-8")
        shot = Path(tmp) / "shot.png"
        subprocess.run(
            [chrome(), "--headless", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
             f"--window-size={width},{height}", "--virtual-time-budget=2000",
             f"--screenshot={shot}", page.as_uri()],
            check=True, capture_output=True,
        )
        Image.open(shot).convert(mode).crop((0, 0, width, height)).save(out, optimize=True)


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    bg = re.search(r'name="launcher_background">(#\w+)<', (RES / "values/colors.xml").read_text()).group(1)
    icon_svg = vector_to_svg(RES / "drawable/ic_launcher_foreground.xml", color(bg), 512)

    page = '<!DOCTYPE html><html><body style="margin:0;background:#000">{}</body></html>'
    # Icône Play : PNG 32 bits (avec canal alpha) exigé.
    render(page.format(icon_svg), 512, 512, OUT / "icon.png", mode="RGBA")

    # Image de présentation : la carte allumée de la 1re capture, le titre et le slogan.
    shots = sorted((OUT / "phoneScreenshots").glob("1_*.png"))
    if not shots:
        sys.exit("Capture 1_*.png introuvable dans phoneScreenshots.")
    card = Image.open(shots[0]).convert("RGB")
    # Carte « Morse Code » dans une capture 1080 x 1920.
    card = card.crop((240, 230, 840, 1045))
    with tempfile.TemporaryDirectory() as tmp:
        card_png = Path(tmp) / "card.png"
        card.save(card_png)
        icon_small = vector_to_svg(RES / "drawable/ic_launcher_foreground.xml", color(bg), 96)
        html = f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
body {{ margin:0; width:1024px; height:500px; overflow:hidden; font-family:'Noto Sans','DejaVu Sans',sans-serif;
  background: radial-gradient(ellipse at 72% 50%, #2a241b 0%, #12100d 55%, #080706 100%); }}
.card {{ position:absolute; right:70px; top:-10px; height:520px; transform:rotate(4deg);
  filter: drop-shadow(0 18px 30px rgba(0,0,0,.7)); border-radius:28px; }}
.txt {{ position:absolute; left:64px; top:92px; width:520px; color:#E8CF95; }}
.icon {{ width:96px; height:96px; border-radius:22px; overflow:hidden; box-shadow:0 8px 22px rgba(0,0,0,.6); }}
h1 {{ margin:26px 0 8px; font-size:78px; line-height:1; font-weight:800; letter-spacing:1px; color:#C9A867; }}
h1 span {{ color:#E8CF95; }}
p {{ margin:0; font-size:30px; line-height:1.3; color:#d9ccb2; }}
.code {{ margin-top:22px; font-size:30px; letter-spacing:6px; }}
.d {{ color:#2BFF5A; }} .t {{ color:#FF2B2B; }}
</style></head><body>
<img class="card" src="{card_png.as_uri()}">
<div class="txt">
  <div class="icon">{icon_small}</div>
  <h1>Morse <span>Pro</span></h1>
  <p>Apprendre, émettre<br>et décoder le code Morse</p>
  <div class="code"><span class="t">▬▬</span> <span class="t">▬▬▬</span> <span class="d">●</span><span class="t">▬</span><span class="d">●</span> <span class="d">●●●</span> <span class="d">●</span></div>
</div></body></html>"""
        render(html, 1024, 500, OUT / "featureGraphic.png")
    print("icon.png et featureGraphic.png écrits dans", OUT)


if __name__ == "__main__":
    main()
