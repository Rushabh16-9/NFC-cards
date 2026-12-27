# TapForge — Unified NFC + QR + Hardware Card Automation Studio

**TapForge** fuses the **220-task NFC automation & chip-forensics engine** of **NFCraft** with the **styled QR studio, CameraX scanner, Flipper Zero BLE bridge, and cyber-terminal Material 3 UI** of **EMITT**, and expands them with **100+ new automation, QR design, hardware, and security features**.

Build multi-step automations triggered either by **tapping an NFC tag** OR by **scanning a normal QR code**, bind existing NFC UIDs or barcodes to custom rules, design print-ready smart cards, and customize every visual detail.

---

## Core Capabilities & Unified Bridge

- **247-Task Automation Engine (`:feature-tasks`)**:
  - 11 categories: Network/Wi-Fi, Bluetooth, Phone, Alarm & Files, Sound, Screen, Configuration, Apps & Misc, Conditions (`if`/`else`/`end`), **Smart & Webhooks**, and Root/Dangerous (guarded by Settings + per-run confirmation).
  - **QR-Embedded Automation Codec (`WorkflowUriCodec`)**: Encodes multi-step workflows into standard scannable QR URIs (`tapforge://run?v=1&d=...`) and decodes them on scan.
  - **Smart Trigger Rules (`TriggerRulesRepository`)**: Bind *any* NFC Tag UID (even read-only keycards) or *any* QR/Barcode string (exact, prefix, contains, regex) to a custom workflow with A/B flip-flop toggle and cooldown protection.
  - **Runtime Variables & Counters (`VariableStore`)**: `{{uid}}`, `{{qr_text}}`, `{{date}}`, `{{time}}`, `{{battery}}`, `{{wifi_ssid}}`, `{{counter}}`, plus persistent named user variables.
  - **Dry-Run Simulator & Audit Log**: Step-by-step simulated execution, full execution history, and CSV log export.
- **Styled QR Studio & CameraX Scanner**:
  - **16 Payload Types**: Automation Workflow, URL, Wi-Fi, Text, vCard, Email, SMS, Phone, Geo, App, Calendar Event (`VEVENT`), MeCard, UPI/Crypto Payment, Bookmark (`MEBKM`), Bluetooth URI, Markdown Note.
  - **10 Module Shapes**, **7 Finder Eye Shapes**, **6 Card Frame Templates**, flat/linear/radial gradients, center badges, WCAG contrast meter, ZXing round-trip self-test, PNG export up to 4096 px, **SVG vector export**, **Batch QR Generator**, and **Printable A4 9-Card Sheet** renderer.
  - **Scanner**: Offline CameraX + ZXing live decoder, continuous batch scan queue, gallery image decode, URL tracker stripper & safety check, EAN/UPC checksum & GS1 origin inspector.
- **NFC Hardware, HCE & Flipper Zero**:
  - Multi-chip identification + NXP `secp128r1` originality signature verification.
  - Batch multi-tag writer, copy/erase/lock, NTAG password protection, full memory hex dump, tag compare diff, raw APDU hex console, Type 4 HCE Phone-as-a-Tag emulation, and Flipper Zero `.nfc` v4 + BLE RPC upload.
- **Cyber-Material 3 Customization**:
  - **20 Colourways** + 5-slot live HSV/Hex palette editor + saved theme presets.
  - **12 Animated Backdrops** (Circuit, Comets, Signal, Code Rain, Oscilloscope, Radar, Dot Matrix, Warp, Spectrum, Pulsar, Perspective Grid, Aurora).
  - **4 Control Styles** (Blade, Segment, Bracket, Classic), CRT scanlines/vignette/flicker, glow, corner geometry, PIN lock, Kiosk Presentation mode, Home Widget, Quick Settings tile, and **AES-256-GCM encrypted backup/restore**.

---

## Building

Requires JDK 17+ and Android SDK (`compileSdk 36`).

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

---

## Open-Source Attribution & License Notice

TapForge is a modified and unified derivative work combining:

1. **NFCraft** — MIT License © Yahya Efe Kuruçay (`https://github.com/efekurucay/nfcraft`)
2. **EMITT** — GNU General Public License v3 (with Additional Terms) © 2026 StarlightJulie (`https://github.com/starlightjulie/EMITT`)

In accordance with GPLv3 and EMITT's Additional Terms:
- TapForge retains StarlightJulie's copyright and attribution in source files, documentation, and the in-app **About** screen.
- TapForge is clearly marked as a modified combined project and is **not** an official EMITT or NFCraft release.
- TapForge uses its own distinct app name, package (`com.tapforge.app`), and custom hexagonal adaptive launcher icon.

Distributed under the GNU General Public License v3 (GPLv3).
