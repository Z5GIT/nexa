# NEXA UI Style Guide — Stage 1

## Reference
The supplied screenshot `Dark Persian Messaging App Interface.png` is the primary reference for the conversation-list screen. Keep its composition and proportions as the baseline rather than redesigning the home screen.

## Design tokens
- Background: `#101216`
- Main surface: `#20232B`
- Secondary surface: `#1A1D24`
- Primary accent: `#80C8FF`
- Selected navigation surface: `#243E5A`
- Primary text: `#F4F5F8`
- Secondary text: `#A8ABB6`
- Divider: `#2A2D35`
- Online status: `#27C986`

## Layout rules
- Persian RTL is the default layout direction.
- Keep the home header, nearby-device card, quick-contact row, conversation rows, floating compose action, and four-item bottom navigation in the same visual order as the reference.
- Use large rounded surfaces, restrained borders, and comfortable touch targets.
- Keep the chat list and contacts vertically scrollable; keep bottom navigation fixed.
- Use Material 3 for accessible controls, loading indicators, and system-like interactions, while keeping NEXA's custom color, spacing, and shape language.

## Stage 1 scope (historical)
The first UI-only milestone implemented home, contacts, devices, settings, conversation view, local search, local contact-add dialog, tab navigation, and in-memory demo message entry.

## Stage 2 additions
The current source also includes Bluetooth Classic/Wi-Fi Direct discovery and socket transport, a two-sided manual peer-verification gate, ECDH/HKDF/AES-GCM session encryption, and encrypted Room message storage. These source-level additions have not yet passed a full Android build or a two-device hardware test in this environment. See `STAGE_2_TEST_REPORT.md` for exact pass/fail and unverified items.

Attachments, group messaging, voice messages, notification delivery, persistent conversation-history restoration in the UI, and background reconnection remain outside the current implementation.
