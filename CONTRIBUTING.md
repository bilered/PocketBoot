# Contributing to PocketBoot

Thanks for your interest in improving **PocketBoot**!

## Ways to Contribute
- **Report Device Compatibility:** Open a [Bug / Device Report](https://github.com/bilered/PocketBoot/issues/new?template=bug_report.yml) or post in [Discussions](https://github.com/bilered/PocketBoot/discussions) with your phone model, Android version, root manager, and **Pre-Flight Diagnostics → Share** output.
- **Submit Code / Fixes:** Fork the repository, create a feature branch, and open a Pull Request targeting `main`.
- **Add / Fix OS Catalog Entries:** Check `distros.json` and include official HTTPS download URLs and SHA-256 checksums whenever available.

## Development & Safety Guidelines
- **Shell safety is mandatory:** Always quote dynamic paths/arguments with `ShellSafety.shellQuote(...)` and validate URLs with `ShellSafety.isValidHttpUrl(...)`.
- **Keep operations reversible & safe:** Never target internal phone block devices from OTG flashing flows.
- **Tests:** Run or add JVM unit tests under `app/src/test/`. GitHub Actions automatically runs unit tests, Android Lint, static binary verification, and R8 Release build verification on every PR to `main`.
- **No secrets in commits:** Never commit keystores, passwords, or personal data.

## License
By submitting a pull request, you agree that your contribution will be licensed under the [GNU General Public License v3.0](LICENSE).
