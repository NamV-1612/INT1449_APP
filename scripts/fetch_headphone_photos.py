#!/usr/bin/env python3
"""
SOUNDIFF Curated Product Photo Fetcher (KZ IEM & Anker / Soundcore)
-------------------------------------------------------------------
Downloads official product photos from kz-audio.com and soundcore.com,
normalizes them to 512x512 square WebP images (soft studio backdrop for
transparent PNGs), and saves them into:
  smart-auto-eq/android/app/src/main/assets/headphone_photos/<photoKey>.webp
"""

from __future__ import annotations

import argparse
import io
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path
from PIL import Image, ImageOps

KZ_PAGES: dict[str, str] = {
    "kz_zsn_pro_x": "https://kz-audio.com/kz-zsn-pro-x.html",
    "kz_zsn_pro": "https://kz-audio.com/kz-zsn-pro.html",
    "kz_edx_pro": "https://kz-audio.com/kz-edx-pro.html",
    "kz_edxs": "https://kz-audio.com/kz-edxs.html",
    "kz_zs10_pro": "https://kz-audio.com/kz-zs10-pro.html",
    "kz_castor": "https://kz-audio.com/kz-castor.html",
    "kz_zst": "https://kz-audio.com/kz-zst-x.html",
    "kz_dq6": "https://kz-audio.com/kz-dq6.html",
    "kz_dq6s": "https://kz-audio.com/kz-hbb-dq6s.html",
    "kz_zex": "https://kz-audio.com/kz-zex.html",
    "kz_x_crinacle_crn": "https://kz-audio.com/kz-zex-pro.html",
    "kz_zax": "https://kz-audio.com/kz-zax.html",
    "kz_zas": "https://kz-audio.com/kz-zas.html",
    "kz_pr1": "https://kz-audio.com/kz-pr1.html",
    "kz_saga": "https://kz-audio.com/kz-saga.html",
    "kz_vader_balanced": "https://kz-audio.com/kz-vader.html",
    "kz_as10": "https://kz-audio.com/kz-as10.html",
    "kz_as16": "https://kz-audio.com/kz-as16.html",
    "kz_krila": "https://kz-audio.com/kz-krila.html",
    "kz_d_fi": "https://kz-audio.com/kz-d-fi.html",
}

SOUNDCORE_PAGES: dict[str, str] = {
    "anker_soundcore_liberty_4_nc": "https://www.soundcore.com/products/liberty-4-nc-a3947z11",
    "anker_soundcore_liberty_4": "https://www.soundcore.com/products/liberty-4-a3953z21",
    "anker_liberty_4_pro": "https://www.soundcore.com/products/a3954-liberty-4-pro-tws-earbuds",
    "anker_liberty_5": "https://www.soundcore.com/products/a3957-liberty-5-tws-earbuds",
    "anker_soundcore_liberty_2_pro": "https://www.soundcore.com/products/liberty-2-pro-renewed",
    "anker_soundcore_life_q30": "https://www.soundcore.com/au/products/life-q30-bluetooth-headphone",
    "anker_soundcore_life_q20": "https://www.soundcore.com/nz/products/life-q20",
    "anker_soundcore_space_one": "https://www.soundcore.com/products/space-one-a3035011",
    "anker_soundcore_space_q45": "https://www.soundcore.com/products/space-q45-a3040011",
    "anker_soundcore_space_a40": "https://www.soundcore.com/products/space-a40-a3936011",
    "anker_soundcore_p40i": "https://www.soundcore.com/products/p40i-a3955011",
    "anker_p3i": "https://www.soundcore.com/products/p3i",
    "anker_life_p2i": "https://www.soundcore.com/nz/products/life-p2i-true-wireless-earbuds",
    "anker_soundcore_sleep_a20": "https://www.soundcore.com/products/sleep-a20-sleeping-earbuds",
}

STUDIO_BG_RGB = (239, 236, 229)  # Matches studio_bg_mid (#EFECE5) for clean alpha compositing
TARGET_SIZE = 512
WEBP_QUALITY = 82


def fetch_bytes(url: str, timeout: int = 20) -> bytes:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/125.0 Safari/537.36"
        },
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read()


def extract_kz_image_url(page_url: str, html: str) -> str | None:
    # Prefer the first real KZ product image (skip navbar/head icons like webclip.png)
    gallery = re.findall(
        r'["\'](images/[^"\']+\.(?:webp|jpg|jpeg|png))["\']',
        html,
        re.I,
    )
    candidates = [
        g for g in dict.fromkeys(gallery)
        if not any(bad in g.lower() for bad in ("logo", "icon", "flag", "menu", "banner", "video", "webclip", "favicon", "apple-touch"))
        and any(tag in g.lower() for tag in ("kz", "dq6", "castor", "zsn", "edx", "zs10", "zex", "zax", "zas", "pr1", "saga", "vader", "as10", "as16", "krila", "d-fi", "zst"))
    ]
    if candidates:
        # Prefer main hero/gallery image (-01, -s1, img01, non-mob)
        hero = [c for c in candidates if "-mob" not in c.lower() and ("01" in c.lower() or "s1" in c.lower())]
        non_mob = [c for c in candidates if "-mob" not in c.lower()]
        chosen = hero[0] if hero else (non_mob[0] if non_mob else candidates[0])
        return urllib.parse.urljoin(page_url, chosen)
    og = re.findall(r'og:image["\']\s+content=["\']([^"\']+)["\']', html, re.I)
    return urllib.parse.urljoin(page_url, og[0]) if og else None


def extract_soundcore_image_url(page_url: str, html: str) -> str | None:
    og = re.findall(r'og:image["\']\s+content=["\']([^"\']+)["\']', html, re.I)
    if og:
        return urllib.parse.urljoin(page_url, og[0])
    cdn = re.findall(r'https://cdn\.shopify\.com/s/files/[^"\'\s]+?\.(?:png|webp|jpg|jpeg)', html, re.I)
    return cdn[0] if cdn else None


def to_square_webp(raw_bytes: bytes, dest_path: Path) -> int:
    img = Image.open(io.BytesIO(raw_bytes))
    img = ImageOps.exif_transpose(img)

    if img.mode in ("RGBA", "LA") or ("transparency" in img.info):
        rgba = img.convert("RGBA")
        # Composite onto Soft Stone Studio neutral backdrop so transparent product renders look natural
        bg = Image.new("RGBA", rgba.size, STUDIO_BG_RGB + (255,))
        bg.alpha_composite(rgba)
        rgb = bg.convert("RGB")
    else:
        rgb = img.convert("RGB")

    # Center-crop square if aspect ratio is near square, or pad onto clean backdrop if wide
    w, h = rgb.size
    ratio = max(w, h) / max(1, min(w, h))
    if ratio <= 1.35:
        out = ImageOps.fit(rgb, (TARGET_SIZE, TARGET_SIZE), method=Image.Resampling.LANCZOS, centering=(0.5, 0.5))
    else:
        # Wide banner/photo: crop centered square slightly zoomed or pad cleanly
        side = min(w, h)
        left = (w - side) // 2
        top = (h - side) // 2
        cropped = rgb.crop((left, top, left + side, top + side))
        out = cropped.resize((TARGET_SIZE, TARGET_SIZE), Image.Resampling.LANCZOS)

    dest_path.parent.mkdir(parents=True, exist_ok=True)
    out.save(dest_path, format="WEBP", quality=WEBP_QUALITY, method=6)
    return dest_path.stat().st_size


def main() -> int:
    parser = argparse.ArgumentParser(description="Fetch & compress KZ + Soundcore product WebPs")
    parser.add_argument(
        "--out-dir",
        default="smart-auto-eq/android/app/src/main/assets/headphone_photos",
        help="Target assets directory",
    )
    parser.add_argument("--overwrite", action="store_true", help="Re-download existing files")
    args = parser.parse_args()

    out_dir = Path(args.out_dir).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)

    jobs: list[tuple[str, str, str]] = []
    for key, url in KZ_PAGES.items():
        jobs.append(("kz", key, url))
    for key, url in SOUNDCORE_PAGES.items():
        jobs.append(("soundcore", key, url))

    ok = 0
    failed: list[tuple[str, str]] = []
    total_bytes = 0

    for brand, key, page_url in jobs:
        dest = out_dir / f"{key}.webp"
        if dest.exists() and dest.stat().st_size > 0 and not args.overwrite:
            ok += 1
            total_bytes += dest.stat().st_size
            print(f"[SKIP] {key}.webp ({dest.stat().st_size // 1024} KB)")
            continue
        try:
            html = fetch_bytes(page_url).decode("utf-8", errors="ignore")
            img_url = extract_kz_image_url(page_url, html) if brand == "kz" else extract_soundcore_image_url(page_url, html)
            if not img_url:
                raise RuntimeError("No image URL found")
            # Request a reasonable width from Shopify CDN if applicable
            if "cdn.shopify.com" in img_url and "width=" not in img_url:
                sep = "&" if "?" in img_url else "?"
                img_url = f"{img_url}{sep}width=900"
            img_bytes = fetch_bytes(img_url)
            written = to_square_webp(img_bytes, dest)
            ok += 1
            total_bytes += written
            print(f"[OK] {key}.webp <- {img_url} ({written // 1024} KB)")
        except Exception as exc:
            failed.append((key, str(exc)))
            print(f"[FAIL] {key}: {exc}", file=sys.stderr)

    print(f"\nDone: {ok}/{len(jobs)} WebP files ready ({total_bytes / 1024:.1f} KB total).")
    if failed:
        print("Failed entries:", failed, file=sys.stderr)
    return 0 if ok > 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
