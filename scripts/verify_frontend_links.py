import os
import re
from pathlib import Path

FRONTEND_DIR = Path("c:/Users/nikhi/OneDrive/Desktop/CodeSync/frontend")

def verify_frontend():
    print("=== Scanning Frontend Pages for Broken Links & Assets ===")
    html_files = list(FRONTEND_DIR.glob("*.html"))
    total_issues = 0

    for html_file in html_files:
        content = html_file.read_text(encoding="utf-8")
        rel_name = html_file.name

        # 1. Check href links
        hrefs = re.findall(r'href=["\']([^"\']+)["\']', content)
        for href in hrefs:
            if href.startswith("http://") or href.startswith("https://") or href.startswith("#") or href.startswith("mailto:"):
                continue
            # Strip query params
            clean_href = href.split("?")[0].split("#")[0]
            if not clean_href:
                continue
            target_path = FRONTEND_DIR / clean_href
            if not target_path.exists():
                print(f"[ERROR in {rel_name}] Broken href: '{href}' (target '{clean_href}' not found)")
                total_issues += 1

        # 2. Check script srcs
        scripts = re.findall(r'<script[^>]+src=["\']([^"\']+)["\']', content)
        for src in scripts:
            if src.startswith("http://") or src.startswith("https://"):
                continue
            clean_src = src.split("?")[0].split("#")[0]
            target_path = FRONTEND_DIR / clean_src
            if not target_path.exists():
                print(f"[ERROR in {rel_name}] Broken script src: '{src}'")
                total_issues += 1

        # 3. Check local image srcs
        imgs = re.findall(r'<img[^>]+src=["\']([^"\']+)["\']', content)
        for img in imgs:
            if img.startswith("http://") or img.startswith("https://") or img.startswith("data:"):
                continue
            clean_img = img.split("?")[0].split("#")[0]
            target_path = FRONTEND_DIR / clean_img
            if not target_path.exists():
                print(f"[ERROR in {rel_name}] Broken img src: '{img}'")
                total_issues += 1

    if total_issues == 0:
        print(f"✓ All {len(html_files)} frontend HTML pages have 100% valid internal links and asset paths!")
    else:
        print(f"Found {total_issues} issues in frontend links.")

if __name__ == "__main__":
    verify_frontend()
