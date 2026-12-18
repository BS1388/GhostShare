<p align="center">
  <img src="Logo/logo.png" width="128" alt="GhostShare Logo" />
</p>

<h1 align="center">GhostShare</h1>

<p align="center">
  <strong>System-level LSPosed module that removes tracking parameters from URLs in real time.</strong>
</p>

<p align="center">
  <a href="https://github.com/BS1388/GhostShare/releases/latest"><img src="https://img.shields.io/github/v/release/BS1388/GhostShare?label=Version&color=0A66C2&style=flat-square" alt="Latest Release" /></a>
  <img src="https://img.shields.io/badge/Platform-Android%209%2B-3DDC84?style=flat-square" alt="Android 9+" />
  <img src="https://img.shields.io/badge/API-libxposed%20102-4285F4?style=flat-square" alt="libxposed API 102" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-F57C00?style=flat-square" alt="GPLv3 License" /></a>
</p>

## Overview

**GhostShare** (`io.github.bs1388.ghostshare`) is an LSPosed privacy module that runs directly inside `system_server`. Rather than running a persistent background service or accessibility listener, it intercepts link operations at the system level and strips tracking, referral, and affiliate parameters while preserving functional query parameters.

## How It Works

### 1. Clipboard Interception
GhostShare hooks `ClipboardService` (`setPrimaryClip` variants) inside `system_server`:
- Clips that do not contain a URL are bypassed immediately on a fast path.
- Text, HTML, and `http`/`https` URI items in the `ClipData` are sanitized before being committed to the system clipboard.
- Re-entrancy is isolated with `ThreadLocal` guards, and restored clips are tagged with an internal bypass flag so tapping **Undo** restores the exact original link without re-cleaning.
- When enabled, a silent 5-second notification allows restoring the original link with one tap.

### 2. Share Sheet Interception (Optional, Off by Default)
GhostShare hooks activity-start entry points (`ActivityTaskManagerService` / `ActivityManagerService`) inside `system_server`:
- When the toggle is off, calls proceed immediately without inspection.
- When enabled, `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, and `ACTION_CHOOSER` intents are inspected before delivery to the receiving app.
- URLs inside `EXTRA_TEXT`, `EXTRA_HTML_TEXT`, `ClipData`, and nested `EXTRA_INTENT` (with a recursion depth limit) are cleaned without altering media streams or custom `Parcelable` extras.

### 3. Instagram `/share/` Resolution (Optional, Off by Default)
Instagram `/share/` links hide tracking parameters behind server-side redirects:
- When enabled and a clipboard entry contains an `instagram.com/share/` URL, resolution runs asynchronously on a dedicated background thread so the clipboard is never blocked.
- The resolver sends a cookie-free `HTTPS` `HEAD` request with strict connect/read timeouts, a hop cap, and an `instagram.com` domain allowlist. If redirected to a login page, the destination is extracted from the `next` parameter.
- A monotonic sequence counter and clipboard comparison ensure that a resolved link never overwrites a newer copy or an undone clip, and the original link remains available for Undo.

## Cleaning & Rule Priority Logic

Every URL passes through a deterministic pipeline in strict priority order:

1. **App Scope:** Checks the calling package against *Per-App Mode* (clean only selected apps) and *Bypass Mode* (never clean selected apps).
2. **Exception Domains:** If the URL's host matches an excluded domain or any of its subdomains, the link is left untouched across clipboard cleaning, redirect unwrapping, short-link resolution, and share interception.
3. **Redirect Unwrapping:** If enabled, matching wrapper URLs (such as `l.facebook.com`, `google.com/url`, `youtube.com/redirect`, `out.reddit.com`) are unwrapped using regular expressions (up to 3 nested levels within a 40 ms total time budget) and the extracted destination is cleaned.
4. **Site Rules:** Per-domain (and subdomain) **Always Keep** and **Also Remove** rules are evaluated next. **Always Keep** always takes precedence over **Also Remove** and the global parameter list. A lone `*` matches all parameters on that site.
5. **Tracking Parameters:** Remaining query and fragment parameters (including nested URL values) are checked against the active parameter list (exact names and trailing-`*` prefix wildcards, backed by [`Parameters/Parameters`](Parameters/Parameters)). Functional parameters (such as YouTube `v`, `t`, `start`, `list`, `index` and Reddit `context`) are protected, and any default parameter deleted by the user stays suppressed even after online list updates.

## Capabilities

- **Rule Management:** Add, edit, pin, and bulk-manage parameters, exception domains, site rules, and redirect regex rules.
- **Online Rule Sources:** Fetch rules on demand from built-in sources (GhostShare, AdGuard, ClearURLs) or custom URLs; network access occurs only when triggered by the user (or when short-link resolution is enabled).
- **Link Tester:** Preview the exact cleaned output, removed parameters, unwrapped redirects, and short-link resolution using the active configuration.
- **JSON Backup & Restore:** Export and import configuration via the system file picker in Overwrite or Merge mode.
- **Quick Settings Tile:** Toggle the 5-second restore notification directly from Android Quick Settings.
- **Localization & Updates:** Full Persian and English interface with an in-app GitHub Releases version check.

## Requirements & Installation

### Requirements
- **Android 9.0 (API 28)** or higher (`compileSdk` / `targetSdk` 35)
- An LSPosed-compatible framework supporting **libxposed API 101–102** (such as [LSPosed](https://github.com/LSPosed/LSPosed))

### Installation
1. Download and install the APK from the [latest release](https://github.com/BS1388/GhostShare/releases/latest).
2. Enable **GhostShare** in **LSPosed Manager** with scope set to **System Framework (`system`)** only.
3. Reboot once to load the module into `system_server`.

## Building from Source

Requires **JDK 17** and Android SDK 35. Automated builds are defined in [`.github/workflows/build.yml`](.github/workflows/build.yml).

```bash
./gradlew :app:assembleRelease
```

The release APK is written to:

```text
app/build/outputs/apk/release/app-release.apk
```

## License

Copyright (C) 2026 [BS1388](https://github.com/BS1388). Licensed under the **GNU General Public License v3.0 (GPLv3)**. See [LICENSE](LICENSE) for details.
