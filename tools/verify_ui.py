#!/usr/bin/env python3
"""Source-level checks for the NEXA UI milestone (not a substitute for Android build/tests)."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main/java/ir/nexa/messenger/MainActivity.kt"
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
APP_GRADLE = ROOT / "app/build.gradle.kts"
TEST = ROOT / "app/src/androidTest/java/ir/nexa/messenger/MainUiTest.kt"
BACKEND = ROOT / "app/src/main/java/ir/nexa/messenger"

errors = []

def check(condition: bool, message: str) -> None:
    if condition:
        print(f"PASS  {message}")
    else:
        errors.append(message)
        print(f"FAIL  {message}")

source = MAIN.read_text(encoding="utf-8") if MAIN.exists() else ""
gradle = APP_GRADLE.read_text(encoding="utf-8") if APP_GRADLE.exists() else ""
test_source = TEST.read_text(encoding="utf-8") if TEST.exists() else ""

check(MAIN.exists(), "Compose UI source file exists")
check(MANIFEST.exists(), "Android manifest exists")
check("CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)" in source, "RTL is explicitly enabled")
for composable in ("ChatListPage", "ContactsPage", "DevicesPage", "SettingsPage", "ConversationPage", "BottomNavigation"):
    check(f"fun {composable}(" in source, f"{composable} is implemented")
for phrase in ("گفت‌وگوها", "کاملاً آفلاین", "پیدا کردن دستگاه‌ها", "مخاطبین", "دستگاه‌ها", "تنظیمات"):
    check(phrase in source, f"Persian UI label exists: {phrase}")
check("androidx.compose.material3:material3" in gradle, "Material 3 dependency is configured")
check("CircularProgressIndicator(" in source and "if (isScanning)" in source, "Device discovery uses a Material loading indicator")
check("androidx.compose.material:material-icons-extended" in gradle, "Material icons dependency is configured")
check("compose-bom:2026.08.00" in gradle, "Pinned Compose BOM targets Android API 37")
check("room-runtime:2.8.5" in gradle and "room-compiler:2.8.5" in gradle, "Room database dependencies are configured")
check("com.google.devtools.ksp" in gradle, "KSP processor plugin is configured")
check('id("org.jetbrains.kotlin.plugin.compose")' in gradle, "Compose compiler plugin is configured")
check('id("org.jetbrains.kotlin.android")' not in gradle, "Legacy Kotlin Android plugin is not mixed with AGP built-in Kotlin")

root_gradle = (ROOT / "build.gradle.kts").read_text(encoding="utf-8")
agp_pin = re.search(r'id\("com\.android\.application"\) version "(\d+\.\d+\.\d+)"', root_gradle)
check(agp_pin is not None, "Android Gradle Plugin version is pinned to a stable release")
check('gradle-9.8.2-bin.zip' in (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text(encoding="utf-8"), "Gradle bootstrap distribution is pinned")
check(TEST.exists(), "UI instrumentation test file exists")
check("homeScreenShowsOfflineDesign" in test_source and "deviceTabOpensTheDeviceScreen" in test_source, "Home and Devices UI tests are authored")

try:
    manifest_root = ET.parse(MANIFEST).getroot()
    android_ns = "{http://schemas.android.com/apk/res/android}"
    app = manifest_root.find("application")
    check(app is not None and app.attrib.get(android_ns + "supportsRtl") == "true", "Manifest declares RTL support")
    permissions = [node.tag for node in manifest_root if node.tag.endswith("uses-permission")]
    permission_names = {node.attrib.get(android_ns + "name") for node in manifest_root if node.tag.endswith("uses-permission")}
    for permission in (
        "android.permission.INTERNET",
        "android.permission.BLUETOOTH_SCAN",
        "android.permission.BLUETOOTH_CONNECT",
        "android.permission.BLUETOOTH_ADVERTISE",
        "android.permission.NEARBY_WIFI_DEVICES",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_WIFI_STATE",
        "android.permission.CHANGE_WIFI_STATE",
    ):
        check(permission in permission_names, f"Manifest declares {permission}")
    check(app is not None and app.attrib.get(android_ns + "usesCleartextTraffic") == "false", "Cleartext traffic is disabled")
except (ET.ParseError, OSError) as exc:
    errors.append(f"Manifest XML parse: {exc}")
    print(f"FAIL  Manifest XML parse: {exc}")

backend_checks = {
    "data/local/NexaDatabase.kt": "Room database exists",
    "data/repository/MessageRepository.kt": "Encrypted local message repository exists",
    "security/AndroidAtRestCipher.kt": "Android Keystore at-rest encryption exists",
    "security/PeerSessionCrypto.kt": "ECDH/HKDF/AES-GCM peer crypto exists",
    "transport/bluetooth/BluetoothClassicController.kt": "Bluetooth Classic controller exists",
    "transport/wifi/WifiDirectController.kt": "Wi-Fi Direct controller exists",
    "transport/protocol/FrameCodec.kt": "Length-prefixed framing exists",
    "transport/protocol/SecurePeerSession.kt": "Verified peer messaging session exists",
}
for relative_path, label in backend_checks.items():
    check((BACKEND / relative_path).exists(), label)

secure_session = (BACKEND / "transport/protocol/SecurePeerSession.kt").read_text(encoding="utf-8")
check('"pairing_confirm" -> handlePairingConfirm()' in secure_session, "Peer verification requires a remote confirmation packet")
check("localPeerConfirmed.get() && remotePeerConfirmed.get()" in secure_session, "Sending is gated on confirmation from both devices")
check("MAX_MESSAGE_BYTES = 64 * 1024" in secure_session, "Text payload size is capped")

workflow = (ROOT / ".github/workflows/android.yml").read_text(encoding="utf-8")
check("testDebugUnitTest lint assembleDebug" in workflow, "GitHub Actions runs tests, lint and APK build")
check("connectedDebugAndroidTest" in workflow, "GitHub Actions includes emulator UI tests")
check("enabled = session != null && !isSending" in source, "Composer is disabled when the peer session is unavailable")
check("if (session == null)" in source, "Disconnected conversations never show another session's messages")
check("if (onSendText(text)) draft = \"\"" in source, "Draft is cleared only after transport send succeeds")
check("suspend fun sendText(text: String): Boolean" in secure_session, "Transport reports send success or failure to the UI")
check("pendingPermissionFlow = \"receive\"" in source and '\"receive\" -> {' in source, "Bluetooth receive permission flow resumes discoverability")
check("onDispose { manager.stopDiscovery() }" in source, "Device discovery stops when the Devices page leaves composition")

if errors:
    print(f"\n{len(errors)} check(s) failed.")
    sys.exit(1)
print("\nAll source-level UI checks passed.")
