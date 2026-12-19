#!/usr/bin/env python3
"""
Updates PocketBoot's GitHub Pages manifests:
  - site/distros.json   (auto-bumped from official APIs / SHA256SUMS / RSS / GitHub releases)
  - site/engine.json    (latest official Ventoy release + verified SHA-256 checksum)
  - site/index.html     (lightweight dark-graphite status page)

Every network probe fails gracefully with retry: unreachable sources preserve their previous
entry so a temporary mirror outage never breaks the live catalog.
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

USER_AGENT = "PocketBoot-PagesUpdater/1.1 (+https://github.com/bilered/PocketBoot)"
TIMEOUT = 22
SHA256_RE = re.compile(r"\b([0-9a-fA-F]{64})\b")


def http_get_text(url: str, accept: str | None = None, github_auth: bool = False, retries: int = 2) -> str | None:
    if not url.startswith("https://"):
        return None
    headers = {"User-Agent": USER_AGENT}
    if accept:
        headers["Accept"] = accept
    if github_auth:
        token = os.environ.get("GITHUB_TOKEN", "").strip()
        if token:
            headers["Authorization"] = f"Bearer {token}"
    for attempt in range(retries):
        req = urllib.request.Request(url, headers=headers, method="GET")
        try:
            with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
                if not resp.geturl().startswith("https://"):
                    return None
                return resp.read().decode("utf-8", errors="replace")
        except Exception as exc:
            if attempt == retries - 1:
                print(f"WARN GET {url}: {exc}", file=sys.stderr)
    return None


def http_head_info(url: str, retries: int = 2) -> tuple[bool, int]:
    if not url.startswith("https://"):
        return False, 0
    for attempt in range(retries):
        req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT}, method="HEAD")
        try:
            with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
                if not resp.geturl().startswith("https://"):
                    return False, 0
                length = int(resp.headers.get("Content-Length") or "0")
                return (200 <= resp.status < 400), length
        except urllib.error.HTTPError as exc:
            # Some CDNs block HEAD with 403/405 even when GET works; don't mark fatal
            if exc.code in (403, 405):
                return True, 0
            if exc.code < 500 or attempt == retries - 1:
                return False, 0
        except Exception:
            if attempt == retries - 1:
                return False, 0
    return False, 0


def format_size(num_bytes: int) -> str:
    if num_bytes <= 0:
        return ""
    gb = num_bytes / (1024 ** 3)
    if gb >= 1.0:
        return f"{gb:.1f} GB"
    mb = num_bytes / (1024 ** 2)
    return f"{max(1, round(mb))} MB"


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


def parse_bsd_checksums(text: str) -> tuple[dict[str, str], dict[str, int]]:
    """Parses Fedora / Rocky style CHECKSUM files: SHA256 (file) = hash and '# file: N bytes'."""
    hashes: dict[str, str] = {}
    sizes: dict[str, int] = {}
    for line in text.splitlines():
        sm = re.match(r"^#\s*([^:\s]+):\s*(\d+)\s*bytes", line.strip())
        if sm:
            sizes[sm.group(1).strip()] = int(sm.group(2))
        hm = re.match(r"^SHA256\s*\(([^)]+)\)\s*=\s*([0-9a-fA-F]{64})$", line.strip())
        if hm:
            hashes[hm.group(1).strip()] = hm.group(2).lower()
    return hashes, sizes


def parse_semver_tuple(ver: str) -> tuple[int, ...]:
    nums = [int(p) for p in re.findall(r"\d+", ver)]
    return tuple(nums) if nums else (0,)


def update_entry_fields(entry: dict[str, Any], *, url: str | None = None, file_name: str | None = None,
                        sha256: str | None = None, size_bytes: int | None = None,
                        label: str | None = None, year: str | None = None) -> bool:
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
    if size_bytes and size_bytes > 100_000:
        prev = int(entry.get("approxBytes") or 0)
        if prev == 0 or abs(size_bytes - prev) / max(prev, 1) > 0.005:
            entry["approxBytes"] = size_bytes
            entry["sizeLabel"] = format_size(size_bytes)
            changed = True
    if label and entry.get("label") != label:
        entry["label"] = label
        changed = True
    if year and entry.get("releaseYear") != year:
        entry["releaseYear"] = year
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


def sync_mint(distro: dict[str, Any]) -> bool:
    listing = http_get_text("https://mirrors.edge.kernel.org/linuxmint/stable/")
    if not listing:
        return False
    dirs = sorted(set(re.findall(r'href="(\d+(?:\.\d+)?)/"', listing)), key=parse_semver_tuple, reverse=True)
    if not dirs:
        return False
    latest_ver = dirs[0]
    sums_raw = http_get_text(f"https://mirrors.edge.kernel.org/linuxmint/stable/{latest_ver}/sha256sum.txt")
    sums = parse_sha256sums(sums_raw) if sums_raw else {}
    changed = False
    new_versions = []
    for flavor, desc in [("cinnamon", "Cinnamon · Recommended"), ("mate", "MATE"), ("xfce", "Xfce Lightweight")]:
        fname = f"linuxmint-{latest_ver}-{flavor}-64bit.iso"
        if fname in sums:
            new_url = f"https://mirrors.edge.kernel.org/linuxmint/stable/{latest_ver}/{fname}"
            ok, sz = http_head_info(new_url)
            if ok:
                new_versions.append({
                    "label": f"{latest_ver} ({desc})",
                    "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
                    "sizeLabel": format_size(sz) if sz else "2.9 GB",
                    "approxBytes": sz if sz else 3113851289,
                    "fileName": fname,
                    "url": new_url,
                    "sha256": sums[fname],
                })
    if new_versions:
        if distro.get("versions") != new_versions:
            distro["versions"] = new_versions
            changed = True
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


def sync_fedora(distro: dict[str, Any], edition: str) -> bool:
    """Probes official Fedora Workstation or KDE Plasma ISOs + CHECKSUM."""
    base = "https://download.fedoraproject.org/pub/fedora/linux/releases"
    # Probe candidate releases descending around currently known version
    known = [int(m) for v in distro.get("versions", []) for m in re.findall(r"Fedora[^\d]*(\d{2})", v.get("label", ""))]
    start = max(known or [44]) + 2
    found: list[dict[str, Any]] = []
    for rel in range(start, max(39, start - 6), -1):
        iso_dir = f"{base}/{rel}/{edition}/x86_64/iso/"
        html_idx = http_get_text(iso_dir, retries=1)
        if not html_idx:
            continue
        sum_files = sorted(set(re.findall(r'Fedora-[^"<>]*CHECKSUM', html_idx)))
        prefix = "Fedora-Workstation-Live-" if edition == "Workstation" else "Fedora-KDE-Desktop-Live-"
        isos = sorted(set(re.findall(rf'{prefix}[^"<>]+\.iso', html_idx)))
        if not isos:
            continue
        iso_name = isos[0]
        hashes: dict[str, str] = {}
        sizes: dict[str, int] = {}
        if sum_files:
            cs_text = http_get_text(iso_dir + sum_files[0], retries=1)
            if cs_text:
                hashes, sizes = parse_bsd_checksums(cs_text)
        prev_by_file = {v.get("fileName"): v for v in distro.get("versions", [])}
        sha = hashes.get(iso_name, "") or str(prev_by_file.get(iso_name, {}).get("sha256", ""))
        sz = sizes.get(iso_name, 0) or int(prev_by_file.get(iso_name, {}).get("approxBytes", 0))
        if sz == 0:
            _, sz = http_head_info(iso_dir + iso_name)
        ed_label = "Workstation" if edition == "Workstation" else "KDE Plasma"
        found.append({
            "label": f"Fedora {rel} {ed_label}" + (" (Latest)" if not found else ""),
            "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
            "sizeLabel": format_size(sz) if sz else "2.7 GB",
            "approxBytes": sz if sz else 2900000000,
            "fileName": iso_name,
            "url": iso_dir + iso_name,
            **({"sha256": sha} if sha else {}),
        })
        if len(found) >= 2:
            break
    if found and distro.get("versions") != found:
        distro["versions"] = found
        return True
    return False


def sync_manjaro(distro: dict[str, Any]) -> bool:
    html_txt = http_get_text("https://manjaro.org/products/download/x86")
    if not html_txt:
        return False
    links = sorted(set(re.findall(r'https://download\.manjaro\.org/(?:kde|xfce|gnome)/[\d.]+/manjaro-(?:kde|xfce|gnome)-[\d.-]+-linux\d+\.iso', html_txt)))
    if not links:
        return False
    order = {"kde": 0, "xfce": 1, "gnome": 2}
    links.sort(key=lambda u: order.get(u.split("/")[3], 9))
    new_versions = []
    for u in links:
        edition = u.split("/")[3].upper() if u.split("/")[3] == "kde" else u.split("/")[3].capitalize()
        ver = u.split("/")[4]
        fname = u.rsplit("/", 1)[-1]
        ok, sz = http_head_info(u)
        if not ok:
            continue
        sha_raw = http_get_text(u + ".sha256", retries=1)
        sha_m = SHA256_RE.search(sha_raw or "")
        entry: dict[str, Any] = {
            "label": f"{ver} ({edition} · Official)",
            "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
            "sizeLabel": format_size(sz) if sz else "3.8 GB",
            "approxBytes": sz if sz else 4080218931,
            "fileName": fname,
            "url": u,
        }
        if sha_m:
            entry["sha256"] = sha_m.group(1).lower()
        new_versions.append(entry)
    if new_versions and distro.get("versions") != new_versions:
        distro["versions"] = new_versions
        return True
    return False


def sync_endeavouros(distro: dict[str, Any]) -> bool:
    base = "https://mirror.alpix.eu/endeavouros/iso/"
    listing = http_get_text(base)
    if not listing:
        return False
    isos = sorted(set(re.findall(r'EndeavourOS_[A-Za-z0-9._-]+-(\d{4}\.\d{2}\.\d{2})\.iso', listing)), reverse=True)
    # Re-match full filenames sorted by date
    full = sorted(set(re.findall(r'(EndeavourOS_[A-Za-z0-9._-]+\.iso)', listing)), key=lambda n: re.findall(r"\d{4}\.\d{2}\.\d{2}", n) or ["0000"], reverse=True)
    if not full:
        return False
    latest = full[0]
    new_url = base + latest
    ok, sz = http_head_info(new_url)
    if not ok:
        return False
    date_m = re.search(r"(\d{4}\.\d{2}\.\d{2})", latest)
    lbl = f"{latest.replace('.iso', '').replace('_', ' ')} (Latest)"
    if date_m:
        lbl = f"{date_m.group(1)} ({latest.split('_')[1].split('-')[0]} · Latest)"
    return update_entry_fields(distro["versions"][0], url=new_url, file_name=latest, size_bytes=sz, label=lbl, year=date_m.group(1)[:4] if date_m else None)


def sync_zorin(distro: dict[str, Any]) -> bool:
    base = "https://mirrors.edge.kernel.org/zorinos-isos/"
    listing = http_get_text(base)
    if not listing:
        return False
    dirs = sorted(set(re.findall(r'href="(\d+)/"', listing)), key=int, reverse=True)
    if not dirs:
        return False
    maj = dirs[0]
    sums_raw = http_get_text(f"{base}{maj}/SHA256SUMS.txt")
    if not sums_raw:
        return False
    sums = parse_sha256sums(sums_raw)
    new_versions = []
    for flavor in ("Core", "Lite"):
        pat = re.compile(rf"^Zorin-OS-([0-9.]+)-{flavor}-64-bit(?:-r(\d+))?\.iso$")
        cands = []
        for fn, h in sums.items():
            m = pat.match(fn)
            if m:
                rev = int(m.group(2) or 0)
                cands.append((parse_semver_tuple(m.group(1)), rev, m.group(1), fn, h))
        if cands:
            cands.sort(reverse=True)
            _, rev, ver_str, fn, h = cands[0]
            u = f"{base}{maj}/{fn}"
            ok, sz = http_head_info(u)
            if ok:
                rev_lbl = f" r{rev}" if rev > 0 else ""
                new_versions.append({
                    "label": f"Zorin OS {ver_str}{rev_lbl} ({flavor})" + (" · Latest" if flavor == "Core" else ""),
                    "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
                    "sizeLabel": format_size(sz) if sz else "3.6 GB",
                    "approxBytes": sz if sz else 3865470566,
                    "fileName": fn,
                    "url": u,
                    "sha256": h,
                })
    if new_versions and distro.get("versions") != new_versions:
        distro["versions"] = new_versions
        return True
    return False


def sync_gentoo(distro: dict[str, Any]) -> bool:
    base = "https://distfiles.gentoo.org/releases/amd64/autobuilds/"
    raw = http_get_text(base + "latest-livegui-amd64.txt")
    if not raw:
        return False
    m = re.search(r"(?m)^(\S+/livegui-amd64-\S+\.iso)\s+(\d+)\s*$", raw)
    if not m:
        return False
    rel_path, sz_str = m.group(1), m.group(2)
    fname = rel_path.rsplit("/", 1)[-1]
    new_url = base + rel_path
    sha = ""
    dig = http_get_text(new_url + ".DIGESTS", retries=1)
    if dig:
        sm = re.search(r"(?m)^([0-9a-fA-F]{64})\s+" + re.escape(fname) + r"\s*$", dig)
        if sm:
            sha = sm.group(1).lower()
    date_m = re.search(r"(\d{4})(\d{2})(\d{2})T", fname)
    lbl = f"LiveGUI {date_m.group(1)}-{date_m.group(2)}-{date_m.group(3)} (Rolling)" if date_m else "LiveGUI (Latest Rolling)"
    return update_entry_fields(distro["versions"][0], url=new_url, file_name=fname, sha256=sha or None, size_bytes=int(sz_str), label=lbl)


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


def sync_proxmox(distro: dict[str, Any]) -> bool:
    base = "https://enterprise.proxmox.com/iso/"
    sums_raw = http_get_text(base + "SHA256SUMS")
    if not sums_raw:
        return False
    sums = parse_sha256sums(sums_raw)
    amd = [(parse_semver_tuple(m.group(1)), fn, h) for fn, h in sums.items() if (m := re.match(r"^proxmox-ve_(\d+\.\d+-\d+)\.iso$", fn))]
    arm = [(parse_semver_tuple(m.group(1)), fn, h) for fn, h in sums.items() if (m := re.match(r"^proxmox-ve_(\d+\.\d+-\d+)-arm64\.iso$", fn))]
    amd.sort(reverse=True)
    arm.sort(reverse=True)
    new_versions = []
    if amd:
        _, fn, h = amd[0]
        ver = re.search(r"(\d+\.\d+-\d+)", fn).group(1)
        ok, sz = http_head_info(base + fn)
        if ok:
            new_versions.append({
                "label": f"Proxmox VE {ver} (x86_64 · Latest)",
                "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
                "sizeLabel": format_size(sz) if sz else "1.6 GB",
                "approxBytes": sz if sz else 1717986918,
                "fileName": fn,
                "url": base + fn,
                "sha256": h,
            })
    if arm:
        _, fn, h = arm[0]
        ver = re.search(r"(\d+\.\d+-\d+)", fn).group(1)
        ok, sz = http_head_info(base + fn)
        if ok:
            new_versions.append({
                "label": f"Proxmox VE {ver} (ARM64)",
                "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
                "sizeLabel": format_size(sz) if sz else "1.5 GB",
                "approxBytes": sz if sz else 1610612736,
                "fileName": fn,
                "url": base + fn,
                "sha256": h,
            })
    if new_versions and distro.get("versions") != new_versions:
        distro["versions"] = new_versions
        return True
    return False


def sync_rocky(distro: dict[str, Any]) -> bool:
    new_versions = []
    for maj, label_suffix in [("10", "Latest"), ("9", "Enterprise LTS")]:
        iso_dir = f"https://download.rockylinux.org/pub/rocky/{maj}/isos/x86_64/"
        cs_raw = http_get_text(iso_dir + "CHECKSUM")
        if not cs_raw:
            continue
        hashes, sizes = parse_bsd_checksums(cs_raw)
        for kind, kind_lbl in [("minimal", "Minimal"), ("dvd", "DVD")]:
            if maj == "9" and kind == "dvd":
                continue
            pat = re.compile(rf"^Rocky-{maj}\.\d+-\d+\.\d+-x86_64-{kind}\.iso$")
            cands = sorted([fn for fn in hashes if pat.match(fn)], key=parse_semver_tuple, reverse=True)
            if not cands:
                continue
            fn = cands[0]
            ver_m = re.match(rf"^Rocky-({maj}\.\d+)-", fn)
            ver_s = ver_m.group(1) if ver_m else maj
            sz = sizes.get(fn, 0)
            if sz == 0:
                _, sz = http_head_info(iso_dir + fn)
            new_versions.append({
                "label": f"Rocky {ver_s} ({kind_lbl} · {label_suffix})",
                "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
                "sizeLabel": format_size(sz) if sz else "2.2 GB",
                "approxBytes": sz if sz else 2362232012,
                "fileName": fn,
                "url": iso_dir + fn,
                "sha256": hashes[fn],
            })
    if new_versions and distro.get("versions") != new_versions:
        distro["versions"] = new_versions
        return True
    return False


def sync_alpine(distro: dict[str, Any]) -> bool:
    raw = http_get_text("https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/x86_64/latest-releases.yaml")
    if not raw:
        return False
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
    if versions and "standard" in versions[0].get("fileName", ""):
        changed |= update_entry_fields(versions[0], url=new_url, file_name=fname, sha256=sha, size_bytes=sz, label=f"{ver} Standard (Latest)")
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


def sync_parrot(distro: dict[str, Any]) -> bool:
    base = "https://deb.parrot.sh/parrot/iso/"
    listing = http_get_text(base)
    if not listing:
        return False
    dirs = sorted(set(re.findall(r'href="(\d+\.\d+(?:\.\d+)?)/"', listing)), key=parse_semver_tuple, reverse=True)
    if not dirs:
        return False
    ver = dirs[0]
    hashes_txt = http_get_text(f"{base}{ver}/signed-hashes.txt") or ""
    sha_section = hashes_txt.split("\nsha256", 1)[1].split("\nsha512", 1)[0] if "\nsha256" in hashes_txt else ""
    sums = parse_sha256sums(sha_section)
    new_versions = []
    for flavor, desc in [("security", "Security Edition · Pentest"), ("home", "Home Edition · Privacy")]:
        fn = f"Parrot-{flavor}-{ver}_amd64.iso"
        u = f"{base}{ver}/{fn}"
        ok, sz = http_head_info(u)
        if ok:
            entry: dict[str, Any] = {
                "label": f"{ver} ({desc})",
                "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
                "sizeLabel": format_size(sz) if sz else "5.4 GB",
                "approxBytes": sz if sz else 5798205849,
                "fileName": fn,
                "url": u,
            }
            if fn in sums:
                entry["sha256"] = sums[fn]
            new_versions.append(entry)
    if new_versions and distro.get("versions") != new_versions:
        distro["versions"] = new_versions
        return True
    return False


def sync_sourceforge_rss(distro: dict[str, Any], rss_url: str, pattern: str, label_fn) -> bool:
    xml = http_get_text(rss_url)
    if not xml:
        return False
    matches = re.findall(rf"<link>({pattern})</link>", xml)
    if not matches:
        return False
    seen = set()
    uniq = []
    for u in matches:
        if u not in seen:
            seen.add(u)
            uniq.append(u)
    best_url = uniq[0]
    fname = best_url.rstrip("/").removesuffix("/download").rsplit("/", 1)[-1]
    ok, sz = http_head_info(best_url)
    if not ok:
        return False
    return update_entry_fields(distro["versions"][0], url=best_url, file_name=fname, size_bytes=sz, label=label_fn(fname))


def sync_systemrescue(distro: dict[str, Any]) -> bool:
    page = http_get_text("https://www.system-rescue.org/Download/")
    if not page:
        return False
    vers = sorted(set(re.findall(r"systemrescue-(\d+\.\d+(?:\.\d+)?)-amd64\.iso", page)), key=parse_semver_tuple, reverse=True)
    if not vers:
        return False
    new_versions = []
    for idx, ver in enumerate(vers[:2]):
        fn = f"systemrescue-{ver}-amd64.iso"
        u = f"https://fastly-cdn.system-rescue.org/releases/{ver}/{fn}"
        ok, sz = http_head_info(u)
        if not ok:
            continue
        sha_txt = http_get_text(u + ".sha256", retries=1)
        sha_m = SHA256_RE.search(sha_txt or "")
        entry: dict[str, Any] = {
            "label": f"{ver} (" + ("Latest amd64" if idx == 0 else "Previous amd64") + ")",
            "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
            "sizeLabel": format_size(sz) if sz else "1.2 GB",
            "approxBytes": sz if sz else 1288490188,
            "fileName": fn,
            "url": u,
        }
        if sha_m:
            entry["sha256"] = sha_m.group(1).lower()
        new_versions.append(entry)
    if new_versions and distro.get("versions") != new_versions:
        distro["versions"] = new_versions
        return True
    return False


def sync_memtest(distro: dict[str, Any]) -> bool:
    page = http_get_text("https://www.memtest.org/")
    if not page:
        return False
    vers = sorted(set(re.findall(r"/download/v(\d+\.\d+)/mt86plus_[^\"<>]+\.iso\.zip", page)), key=parse_semver_tuple, reverse=True)
    if not vers:
        return False
    ver = vers[0]
    new_versions = []
    for arch, lbl in [("x86_64", "UEFI & BIOS"), ("arm64", "ARM64 · UEFI")]:
        fn = f"mt86plus_{ver}_{arch}.iso.zip"
        u = f"https://www.memtest.org/download/v{ver}/{fn}"
        ok, sz = http_head_info(u)
        if ok:
            new_versions.append({
                "label": f"v{ver} ({arch} · {lbl})",
                "releaseYear": dt.datetime.now(dt.timezone.utc).strftime("%Y"),
                "sizeLabel": format_size(sz) if sz else "1 MB",
                "approxBytes": sz if sz else 350000,
                "fileName": fn,
                "url": u,
            })
    if new_versions and distro.get("versions") != new_versions:
        distro["versions"] = new_versions
        return True
    return False


def sync_github_iso_release(distro: dict[str, Any], repo: str, asset_ext: str, must_contain: str = "", label_suffix: str = "Latest") -> bool:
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
        new_label = f"{tag.lstrip('v')} ({label_suffix})"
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
            elif tl == "linux mint":
                d_changed = sync_mint(d)
            elif tl == "debian":
                d_changed = sync_debian(d)
            elif tl == "fedora workstation":
                d_changed = sync_fedora(d, "Workstation")
            elif tl == "fedora kde plasma":
                d_changed = sync_fedora(d, "KDE")
            elif tl == "manjaro linux":
                d_changed = sync_manjaro(d)
            elif tl == "endeavouros":
                d_changed = sync_endeavouros(d)
            elif tl == "zorin os":
                d_changed = sync_zorin(d)
            elif tl == "mx linux":
                d_changed = sync_sourceforge_rss(
                    d,
                    "https://sourceforge.net/projects/mx-linux/rss?path=/Final/Xfce",
                    r"https://sourceforge\.net/projects/mx-linux/files/Final/Xfce/MX-[\d.]+_Xfce_x64\.iso/download",
                    lambda fn: (f"{m.group(1)} Xfce (Latest)" if (m := re.search(r"MX-([\d.]+)", fn)) else fn),
                )
            elif tl == "gentoo livegui":
                d_changed = sync_gentoo(d)
            elif tl == "arch linux":
                d_changed = sync_arch(d)
            elif tl == "proxmox ve":
                d_changed = sync_proxmox(d)
            elif tl == "rocky linux":
                d_changed = sync_rocky(d)
            elif tl == "alpine linux":
                d_changed = sync_alpine(d)
            elif tl == "kali linux":
                d_changed = sync_kali(d)
            elif tl.startswith("parrot"):
                d_changed = sync_parrot(d)
            elif tl == "gparted live":
                d_changed = sync_sourceforge_rss(
                    d,
                    "https://sourceforge.net/projects/gparted/rss?path=/gparted-live-stable",
                    r"https://sourceforge\.net/projects/gparted/files/gparted-live-stable/[^<]+-amd64\.iso/download",
                    lambda fn: (f"{m.group(1)} (amd64 · Latest)" if (m := re.search(r"gparted-live-([\d.-]+)-amd64", fn)) else fn),
                )
            elif tl == "clonezilla live":
                d_changed = sync_sourceforge_rss(
                    d,
                    "https://sourceforge.net/projects/clonezilla/rss?path=/clonezilla_live_stable",
                    r"https://sourceforge\.net/projects/clonezilla/files/clonezilla_live_stable/[^<]+-amd64\.iso/download",
                    lambda fn: (f"{m.group(1)} Stable (amd64)" if (m := re.search(r"clonezilla-live-([\d.-]+)-amd64", fn)) else fn),
                )
            elif tl == "super grub2 disk":
                d_changed = sync_sourceforge_rss(
                    d,
                    "https://sourceforge.net/projects/supergrub2/rss?path=/",
                    r"https://sourceforge\.net/projects/supergrub2/files/[^<]+multiarch[^<]*\.iso/download",
                    lambda fn: (f"{m.group(1)} Multi-Arch (UEFI & BIOS)" if (m := re.search(r"([\d.]+s\d+)", fn)) else fn),
                )
            elif tl == "systemrescue":
                d_changed = sync_systemrescue(d)
            elif tl == "memtest86+":
                d_changed = sync_memtest(d)
            elif tl == "rescuezilla":
                d_changed = sync_github_iso_release(d, "rescuezilla/rescuezilla", ".iso", "64bit")
            elif tl.startswith("shredos"):
                d_changed = sync_github_iso_release(d, "PartialVolume/shredos.x86_64", ".img", "x86-64", "USB Image")
            elif tl == "ventoy livecd":
                d_changed = sync_github_iso_release(d, "ventoy/Ventoy", "-livecd.iso", "livecd", "Official LiveCD")
            else:
                for v in d.get("versions", []):
                    u = v.get("url", "")
                    if "api.pop-os.org" in u or u.endswith(".json"):
                        continue
                    ok, sz = http_head_info(u)
                    if ok and sz > 100_000:
                        d_changed |= update_entry_fields(v, size_bytes=sz)
                    elif not ok:
                        warnings.append(f"Unreachable: {title} ({v.get('label', '?')}) -> {u}")
        except Exception as exc:
            warnings.append(f"Error probing {title}: {exc}")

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
