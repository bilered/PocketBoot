#!/usr/bin/env python3
"""
Updates PocketBoot's GitHub Pages manifests:
  - site/distros.json   (probed from official distro APIs / SHA256SUMS / GitHub releases)
  - site/engine.json    (latest official Ventoy release + verified SHA-256 checksum)
  - site/index.html     (lightweight dark-graphite status page)

Every network probe fails gracefully: unreachable sources preserve their previous entry
so a temporary mirror outage never breaks the live catalog.
"""

from __future__ import annotations

import argparse
import datetime as dt
import html
import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

USER_AGENT = "PocketBoot-PagesUpdater/1.0 (+https://github.com/bilered/PocketBoot)"
TIMEOUT = 20
SHA256_RE = re.compile(r"\b([0-9a-fA-F]{64})\b")


def http_get_text(url: str, accept: str | None = None, github_auth: bool = False) -> str | None:
    if not url.startswith("https://"):
        return None
    headers = {"User-Agent": USER_AGENT}
    if accept:
        headers["Accept"] = accept
    if github_auth:
        token = os.environ.get("GITHUB_TOKEN", "").strip()
        if token:
            headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
            if not resp.geturl().startswith("https://"):
                return None
            return resp.read().decode("utf-8", errors="replace")
    except Exception as exc:
        print(f"WARN GET {url}: {exc}", file=sys.stderr)
        return None


def http_head_info(url: str) -> tuple[bool, int]:
    if not url.startswith("https://"):
        return False, 0
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT}, method="HEAD")
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
            if not resp.geturl().startswith("https://"):
                return False, 0
            length = int(resp.headers.get("Content-Length") or "0")
            return (200 <= resp.status < 400), length
    except urllib.error.HTTPError as exc:
        # Some CDNs block HEAD with 403/405 even when GET works; don't mark fatal
        return exc.code in (403, 405), 0
    except Exception:
        return False, 0


def format_size(num_bytes: int) -> str:
    if num_bytes <= 0:
        return ""
    gb = num_bytes / (1024 ** 3)
    if gb >= 1.0:
        return f"{gb:.1f} GB"
    mb = num_bytes / (1024 ** 2)
    return f"{round(mb)} MB"


def parse_sha256sums(text: str) -> dict[str, str]:
    result: dict[str, str] = {}
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        m = re.match(r"^([0-9a-fA-F]{64})\s+\*?(.+)$", line)
        if m:
            result[m.group(2).strip()] = m.group(1).lower()
    return result


def parse_semver_tuple(ver: str) -> tuple[int, ...]:
    nums = [int(p) for p in re.findall(r"\d+", ver)]
    return tuple(nums) if nums else (0,)


def update_entry_fields(entry: dict[str, Any], *, url: str | None = None, file_name: str | None = None,
                        sha256: str | None = None, size_bytes: int | None = None,
                        label: str | None = None) -> bool:
    changed = False
    if url and url.startswith("https://") and entry.get("url") != url:
        entry["url"] = url
        changed = True
    if file_name and entry.get("fileName") != file_name:
        entry["fileName"] = file_name
        changed = True
    if sha256 and SHA256_RE.fullmatch(sha256):
        norm = sha256.lower()
        if entry.get("sha256", "").lower() != norm:
            entry["sha256"] = norm
            changed = True
    if size_bytes and size_bytes > 1_000_000:
        prev = int(entry.get("approxBytes") or 0)
        # Update if missing or changed noticeably (> 0.5%)
        if prev == 0 or abs(size_bytes - prev) / max(prev, 1) > 0.005:
            entry["approxBytes"] = size_bytes
            entry["sizeLabel"] = format_size(size_bytes)
            changed = True
    if label and entry.get("label") != label:
        entry["label"] = label
        changed = True
    return changed


def sync_ubuntu_sha256(distro: dict[str, Any]) -> bool:
    changed = False
    sums_cache: dict[str, dict[str, str]] = {}
    for v in distro.get("versions", []):
        url = v.get("url", "")
        m = re.match(r"^(https://releases\.ubuntu\.com/[^/]+/)(ubuntu-[0-9.]+-(?:desktop|live-server)-amd64\.iso)$", url)
        if not m:
            continue
        base_url, old_fname = m.group(1), m.group(2)
        if base_url not in sums_cache:
            raw = http_get_text(base_url + "SHA256SUMS")
            sums_cache[base_url] = parse_sha256sums(raw) if raw else {}
        sums = sums_cache[base_url]
        kind = "desktop" if "-desktop-" in old_fname else "live-server"
        pat = re.compile(rf"^ubuntu-([0-9.]+)-{kind}-amd64\.iso$")
        candidates = [(parse_semver_tuple(pm.group(1)), fname, h) for fname, h in sums.items() if (pm := pat.match(fname))]
        if candidates:
            candidates.sort(reverse=True)
            _, best_fname, best_hash = candidates[0]
            new_url = base_url + best_fname
            ok, sz = http_head_info(new_url)
            if ok:
                new_label = v.get("label")
                if best_fname != old_fname:
                    new_ver = pat.match(best_fname).group(1)
                    old_ver = pat.match(old_fname).group(1)
                    if old_ver in str(new_label):
                        new_label = str(new_label).replace(old_ver, new_ver)
                changed |= update_entry_fields(v, url=new_url, file_name=best_fname, sha256=best_hash, size_bytes=sz, label=new_label)
    return changed


def sync_debian(distro: dict[str, Any]) -> bool:
    changed = False
    sums_cache: dict[str, dict[str, str]] = {}
    for v in distro.get("versions", []):
        url = v.get("url", "")
        m = re.match(r"^(https://cdimage\.debian\.org/debian-cd/[^/]+/amd64/[^/]+/)(debian-(?:live-)?[0-9.]+-amd64-[^/]+\.iso)$", url)
        if not m:
            continue
        base_url, old_fname = m.group(1), m.group(2)
        if base_url not in sums_cache:
            raw = http_get_text(base_url + "SHA256SUMS")
            sums_cache[base_url] = parse_sha256sums(raw) if raw else {}
        sums = sums_cache[base_url]
        flavor_m = re.match(r"^debian-(live-)?[0-9.]+-amd64-([^/]+)\.iso$", old_fname)
        if not flavor_m:
            continue
        live_prefix = flavor_m.group(1) or ""
        flavor = re.escape(flavor_m.group(2))
        pat = re.compile(rf"^debian-{live_prefix}([0-9.]+)-amd64-{flavor}\.iso$")
        candidates = [(parse_semver_tuple(pm.group(1)), fname, h) for fname, h in sums.items() if (pm := pat.match(fname))]
        if candidates:
            candidates.sort(reverse=True)
            _, best_fname, best_hash = candidates[0]
            new_url = base_url + best_fname
            ok, sz = http_head_info(new_url)
            if ok:
                new_label = v.get("label")
                if best_fname != old_fname:
                    old_ver = re.search(r"[0-9]+\.[0-9]+(?:\.[0-9]+)?", old_fname)
                    new_ver = re.search(r"[0-9]+\.[0-9]+(?:\.[0-9]+)?", best_fname)
                    if old_ver and new_ver and old_ver.group(0) in str(new_label):
                        new_label = str(new_label).replace(old_ver.group(0), new_ver.group(0))
                changed |= update_entry_fields(v, url=new_url, file_name=best_fname, sha256=best_hash, size_bytes=sz, label=new_label)
    return changed


def sync_arch(distro: dict[str, Any]) -> bool:
    raw = http_get_text("https://geo.mirror.pkgbuild.com/iso/latest/sha256sums.txt")
    sums = parse_sha256sums(raw) if raw else {}
    h = sums.get("archlinux-x86_64.iso")
    changed = False
    for v in distro.get("versions", []):
        if v.get("fileName") == "archlinux-x86_64.iso":
            ok, sz = http_head_info(v.get("url", ""))
            if ok:
                changed |= update_entry_fields(v, sha256=h, size_bytes=sz)
    return changed


def sync_alpine(distro: dict[str, Any]) -> bool:
    raw = http_get_text("https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/x86_64/latest-releases.yaml")
    if not raw:
        return False
    # Minimal YAML parse for alpine-standard entry without requiring PyYAML
    blocks = re.split(r"(?m)^-\s+", raw)
    best: dict[str, str] | None = None
    for blk in blocks:
        if "flavor: alpine-standard" in blk:
            fields: dict[str, str] = {}
            for line in blk.splitlines():
                if ":" in line:
                    k, val = line.split(":", 1)
                    fields[k.strip()] = val.strip().strip("'\"")
            if fields.get("file") and fields.get("version"):
                best = fields
                break
    if not best:
        return False
    ver = best["version"]
    branch = "v" + ".".join(ver.split(".")[:2])
    fname = best["file"]
    new_url = f"https://dl-cdn.alpinelinux.org/alpine/{branch}/releases/x86_64/{fname}"
    sha = best.get("sha256", "")
    sz = int(best.get("size") or "0") if best.get("size", "").isdigit() else 0
    ok, head_sz = http_head_info(new_url)
    if not ok:
        return False
    sz = sz or head_sz
    changed = False
    versions = distro.get("versions", [])
    if versions:
        v0 = versions[0]
        if "standard" in v0.get("fileName", ""):
            changed |= update_entry_fields(
                v0, url=new_url, file_name=fname, sha256=sha, size_bytes=sz,
                label=f"{ver} Standard (Latest)"
            )
    return changed


def sync_kali(distro: dict[str, Any]) -> bool:
    raw = http_get_text("https://cdimage.kali.org/current/SHA256SUMS")
    sums = parse_sha256sums(raw) if raw else {}
    if not sums:
        return False
    changed = False
    for v in distro.get("versions", []):
        fn = v.get("fileName", "")
        if "kali-linux-" not in fn:
            continue
        suffix = "live-amd64.iso" if "live-amd64.iso" in fn else "installer-amd64.iso" if "installer-amd64.iso" in fn else ""
        if not suffix:
            continue
        pat = re.compile(rf"^kali-linux-([0-9.a-z]+)-{re.escape(suffix)}$")
        candidates = [(parse_semver_tuple(pm.group(1)), fname, h) for fname, h in sums.items() if (pm := pat.match(fname))]
        if candidates:
            candidates.sort(reverse=True)
            _, best_fname, best_hash = candidates[0]
            rel_ver = pat.match(best_fname).group(1)
            new_url = f"https://cdimage.kali.org/kali-{rel_ver}/{best_fname}"
            ok, sz = http_head_info(new_url)
            if ok:
                new_label = v.get("label")
                old_m = pat.match(fn)
                if old_m and old_m.group(1) in str(new_label):
                    new_label = str(new_label).replace(old_m.group(1), rel_ver)
                changed |= update_entry_fields(v, url=new_url, file_name=best_fname, sha256=best_hash, size_bytes=sz, label=new_label)
    return changed


def sync_github_iso_release(distro: dict[str, Any], repo: str, asset_ext: str, must_contain: str = "") -> bool:
    raw = http_get_text(
        f"https://api.github.com/repos/{repo}/releases/latest",
        accept="application/vnd.github+json",
        github_auth=True,
    )
    if not raw:
        return False
    try:
        rel = json.loads(raw)
    except json.JSONDecodeError:
        return False
    tag = str(rel.get("tag_name", "")).strip()
    assets = rel.get("assets", []) or []
    best = None
    for a in assets:
        name = str(a.get("name", ""))
        if name.endswith(asset_ext) and (not must_contain or must_contain in name.lower()):
            best = a
            break
    if not best:
        return False
    dl_url = str(best.get("browser_download_url", "")).strip()
    fname = str(best.get("name", "")).strip()
    sz = int(best.get("size") or 0)
    digest = str(best.get("digest") or "")
    sha = digest.removeprefix("sha256:") if digest.startswith("sha256:") else ""
    if not dl_url.startswith("https://"):
        return False
    versions = distro.get("versions", [])
    if not versions:
        return False
    v0 = versions[0]
    new_label = v0.get("label")
    if tag and v0.get("fileName") != fname:
        new_label = f"{tag.lstrip('v')} (Latest)"
    return update_entry_fields(v0, url=dl_url, file_name=fname, sha256=sha or None, size_bytes=sz, label=new_label)


def sync_distros(distros_path: Path) -> tuple[dict[str, Any], bool, list[str]]:
    data = json.loads(distros_path.read_text(encoding="utf-8"))
    distros = data.get("distros", [])
    any_changed = False
    warnings: list[str] = []

    for d in distros:
        title = d.get("title", "")
        tl = title.lower()
        d_changed = False
        try:
            if tl in ("ubuntu desktop", "ubuntu server"):
                d_changed = sync_ubuntu_sha256(d)
            elif tl == "debian":
                d_changed = sync_debian(d)
            elif tl == "arch linux":
                d_changed = sync_arch(d)
            elif tl == "alpine linux":
                d_changed = sync_alpine(d)
            elif tl == "kali linux":
                d_changed = sync_kali(d)
            elif tl == "rescuezilla":
                d_changed = sync_github_iso_release(d, "rescuezilla/rescuezilla", ".iso", "64bit")
            elif tl.startswith("shredos"):
                d_changed = sync_github_iso_release(d, "PartialVolume/shredos.x86_64", ".img", "x86-64")
            else:
                # Lightweight HEAD check to refresh size where supported without altering URLs
                for v in d.get("versions", []):
                    u = v.get("url", "")
                    if "api.pop-os.org" in u or u.endswith(".json"):
                        continue
                    ok, sz = http_head_info(u)
                    if ok and sz > 1_000_000:
                        d_changed |= update_entry_fields(v, size_bytes=sz)
                    elif not ok:
                        warnings.append(f"Unreachable: {title} ({v.get('label', '?')}) -> {u}")
        except Exception as exc:
            warnings.append(f"Error probing {title}: {exc}")

        # Keep top-level mirror fields synchronized with versions[0]
        versions = d.get("versions", [])
        if versions:
            v0 = versions[0]
            for key in ("url", "fileName", "sizeLabel", "approxBytes"):
                if key in v0 and d.get(key) != v0[key]:
                    d[key] = v0[key]
                    d_changed = True
            if v0.get("sha256") and d.get("sha256") != v0["sha256"]:
                d["sha256"] = v0["sha256"]
                d_changed = True

        if d_changed:
            print(f"UPDATED distro: {title}")
            any_changed = True

    if any_changed:
        data["version"] = int(data.get("version") or 1) + 1
        data["updated"] = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d")

    return data, any_changed, warnings


def fetch_ventoy_engine() -> dict[str, Any]:
    raw = http_get_text(
        "https://api.github.com/repos/ventoy/Ventoy/releases/latest",
        accept="application/vnd.github+json",
        github_auth=True,
    )
    if not raw:
        raise RuntimeError("Could not query ventoy/Ventoy latest release from GitHub API")
    rel = json.loads(raw)
    tag = str(rel.get("tag_name", "")).strip()
    version = tag.lstrip("vV").strip()
    if not version:
        raise RuntimeError("Ventoy release missing tag_name")

    assets = rel.get("assets", []) or []
    tar_asset = None
    sha_asset = None
    for a in assets:
        name = str(a.get("name", ""))
        if name.endswith("-linux.tar.gz"):
            tar_asset = a
        elif name.lower() == "sha256.txt":
            sha_asset = a

    if not tar_asset:
        raise RuntimeError(f"Ventoy {tag} missing -linux.tar.gz asset")

    asset_name = str(tar_asset["name"])
    dl_url = str(tar_asset["browser_download_url"])
    size_bytes = int(tar_asset.get("size") or 0)
    if not dl_url.startswith("https://"):
        raise RuntimeError("Ventoy download URL must be HTTPS")

    sha256 = ""
    digest = str(tar_asset.get("digest") or "")
    if digest.startswith("sha256:") and SHA256_RE.fullmatch(digest.removeprefix("sha256:")):
        sha256 = digest.removeprefix("sha256:").lower()

    if not sha256 and sha_asset:
        sha_url = str(sha_asset.get("browser_download_url", ""))
        sha_text = http_get_text(sha_url)
        if sha_text:
            sums = parse_sha256sums(sha_text)
            sha256 = sums.get(asset_name, "")

    return {
        "schemaVersion": 1,
        "engine": "ventoy",
        "version": version,
        "tagName": tag,
        "assetName": asset_name,
        "downloadUrl": dl_url,
        "sha256": sha256,
        "sizeBytes": size_bytes,
        "releaseNotesUrl": str(rel.get("html_url") or f"https://github.com/ventoy/Ventoy/releases/tag/{tag}"),
        "publishedAt": str(rel.get("published_at") or "").split("T")[0],
        "updated": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d"),
    }


def render_index_html(distros_data: dict[str, Any], engine_data: dict[str, Any] | None) -> str:
    distros = distros_data.get("distros", [])
    rows = []
    for d in distros:
        v0 = (d.get("versions") or [d])[0]
        sha_badge = '<span class="badge ok">SHA-256</span>' if v0.get("sha256") else '<span class="badge">Live</span>'
        rows.append(
            f"<tr>"
            f"<td><strong>{html.escape(str(d.get('title', '')))}</strong><div class='sub'>{html.escape(str(v0.get('label', d.get('fileName', ''))))}</div></td>"
            f"<td>{html.escape(str(d.get('category', '')))}</td>"
            f"<td class='mono'>{html.escape(str(v0.get('sizeLabel', d.get('sizeLabel', ''))))}</td>"
            f"<td>{sha_badge}</td>"
            f"</tr>"
        )
    engine_ver = html.escape(str(engine_data.get("version", "—"))) if engine_data else "Unavailable"
    engine_sha = html.escape(str(engine_data.get("sha256", "")[:16]) + "…") if (engine_data and engine_data.get("sha256")) else "—"
    engine_date = html.escape(str(engine_data.get("publishedAt", ""))) if engine_data else ""
    cat_ver = html.escape(str(distros_data.get("version", "")))
    cat_upd = html.escape(str(distros_data.get("updated", "")))

    return f"""<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>PocketBoot Live Catalog &amp; Engine Feed</title>
  <style>
    :root {{
      color-scheme: dark;
      --bg: #111113; --card: #1A1A1E; --border: #2C2C33;
      --text: #F4F4F5; --muted: #A1A1AA; --accent: #F59E0B;
      --ok: #22C55E; --okbg: rgba(34,197,94,.12);
    }}
    * {{ box-sizing: border-box; }}
    body {{
      margin: 0; padding: 28px 16px 48px;
      font-family: Inter, system-ui, -apple-system, sans-serif;
      background: var(--bg); color: var(--text);
    }}
    .wrap {{ max-width: 820px; margin: 0 auto; }}
    h1 {{ margin: 0 0 6px; font-size: 24px; letter-spacing: -.02em; }}
    .lead {{ margin: 0 0 22px; color: var(--muted); font-size: 14px; }}
    .grid {{ display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; margin-bottom: 22px; }}
    .card {{ background: var(--card); border: 1px solid var(--border); border-radius: 14px; padding: 16px; }}
    .label {{ color: var(--muted); font-size: 12px; margin-bottom: 6px; }}
    .val {{ font-size: 20px; font-weight: 700; color: var(--text); }}
    .val.amber {{ color: var(--accent); }}
    .mono {{ font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; font-variant-numeric: tabular-nums; }}
    .links {{ display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; }}
    a.pill {{
      display: inline-block; padding: 5px 10px; border-radius: 8px;
      border: 1px solid var(--border); background: #222227; color: var(--accent);
      text-decoration: none; font-size: 12px; font-weight: 600;
    }}
    table {{ width: 100%; border-collapse: collapse; background: var(--card); border: 1px solid var(--border); border-radius: 14px; overflow: hidden; }}
    th, td {{ padding: 11px 14px; text-align: left; border-bottom: 1px solid var(--border); font-size: 13px; }}
    th {{ color: var(--muted); font-weight: 600; font-size: 12px; }}
    tr:last-child td {{ border-bottom: none; }}
    .sub {{ color: var(--muted); font-size: 11.5px; margin-top: 2px; }}
    .badge {{ display: inline-block; padding: 2px 7px; border-radius: 999px; font-size: 11px; border: 1px solid var(--border); color: var(--muted); }}
    .badge.ok {{ border-color: rgba(34,197,94,.4); background: var(--okbg); color: var(--ok); }}
    footer {{ margin-top: 18px; color: var(--muted); font-size: 12px; }}
  </style>
</head>
<body>
  <div class="wrap">
    <h1>PocketBoot Live Feed</h1>
    <p class="lead">CDN-cached distro catalog &amp; verified Multi-Boot (Ventoy) engine manifest, auto-updated daily via GitHub Actions.</p>
    <div class="grid">
      <div class="card">
        <div class="label">Multi-Boot Engine (Ventoy)</div>
        <div class="val amber">v{engine_ver}</div>
        <div class="sub mono">SHA-256: {engine_sha} {("· " + engine_date) if engine_date else ""}</div>
        <div class="links"><a class="pill" href="./engine.json">engine.json</a></div>
      </div>
      <div class="card">
        <div class="label">Distro Catalog</div>
        <div class="val">{len(distros)} distros <span class="sub mono">v{cat_ver}</span></div>
        <div class="sub">Updated {cat_upd}</div>
        <div class="links"><a class="pill" href="./distros.json">distros.json</a></div>
      </div>
    </div>
    <table>
      <thead><tr><th>Distribution</th><th>Category</th><th>Size</th><th>Checksum</th></tr></thead>
      <tbody>{''.join(rows)}</tbody>
    </table>
    <footer>Actual ISO downloads stream directly from official upstream mirrors. Source: <a style="color:#F59E0B" href="https://github.com/bilered/PocketBoot">bilered/PocketBoot</a>.</footer>
  </div>
</body>
</html>
"""


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--distros", default="distros.json")
    parser.add_argument("--out", default="site")
    parser.add_argument("--update-repo-distros", action="store_true")
    parser.add_argument("--skip-engine", action="store_true")
    args = parser.parse_args()

    distros_path = Path(args.distros)
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    distros_data, changed, warnings = sync_distros(distros_path)
    for w in warnings:
        print(f"::warning::{w}")

    serialized_distros = json.dumps(distros_data, indent=2, ensure_ascii=False) + "\n"
    (out_dir / "distros.json").write_text(serialized_distros, encoding="utf-8")
    if args.update_repo_distros and changed:
        distros_path.write_text(serialized_distros, encoding="utf-8")

    engine_data: dict[str, Any] | None = None
    if not args.skip_engine:
        try:
            engine_data = fetch_ventoy_engine()
            (out_dir / "engine.json").write_text(json.dumps(engine_data, indent=2) + "\n", encoding="utf-8")
            print(f"Engine manifest ready: Ventoy v{engine_data['version']} (sha256={engine_data['sha256'][:16]}...)")
        except Exception as exc:
            print(f"::warning::Could not refresh engine.json: {exc}")
            prev_engine = out_dir / "engine.json"
            if prev_engine.exists():
                engine_data = json.loads(prev_engine.read_text(encoding="utf-8"))

    (out_dir / "index.html").write_text(render_index_html(distros_data, engine_data), encoding="utf-8")
    print(f"Built {out_dir}/ cleanly (distros={len(distros_data.get('distros', []))}, version={distros_data.get('version')}, changed={changed}).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
