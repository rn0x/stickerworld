# Security Policy

## Reporting a vulnerability

Please report security issues privately instead of opening a public issue.
Use GitHub's private vulnerability reporting on this repository:

<https://github.com/rn0x/stickerworld/security/advisories/new>

Include the affected version, Android version, reproduction steps, and any
proof-of-concept file (for example a malformed `.stkpack`). Do not attach
personal media or signing keys.

We aim to acknowledge reports within 72 hours and ship a fix in the next
release when the issue is confirmed.

## Scope

Security-relevant areas of this project include:

- `app/src/main/AndroidManifest.xml` (exported components, permissions)
- `core/whatsapp/` (sticker ContentProvider, whitelist check, add intent)
- `core/pack-format/` (`.stkpack` parsing and archive hardening)
- `core/native/` (WebP/Opus JNI)
- `library-data/server.mjs` (public library and admin panel)
- network configuration, backup rules, and logging in release builds

The threat model and current defenses are documented in
[`docs/04-security.md`](docs/04-security.md).
