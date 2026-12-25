# Security Policy

## Supported Versions
| Version | Supported |
|---|---|
| `v1.0.x` (latest signed release) | ✅ Yes |
| Older / unsigned debug builds | ❌ No |

## Reporting a Vulnerability
PocketBoot runs privileged **root shell** operations (`ConfigFS`, loop mounting, block device flashing). If you discover a security vulnerability — such as command injection, path traversal, unsafe block-device targeting, or HTTPS/checksum bypass — **please do not open a public issue**.

Instead, report it privately via **GitHub Private Vulnerability Reporting**:
1. Go to the **Security** tab of this repository.
2. Click **Report a vulnerability**.
3. Include the affected file/component, reproduction steps, and impact.

Please allow reasonable time for a fix and coordinated release before public disclosure.

## Hardening Notes
- Download URLs are HTTPS-checked against downgrade redirects on trusted hosts.
- Bundled static ARM64 binaries are compiled from upstream source in GitHub Actions with SHA-256 provenance recorded on every build.
- Official release APKs include SHA-256 checksums on the [Releases](https://github.com/bilered/PocketBoot/releases) page.
