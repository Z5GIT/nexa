<div align="center">

# 💬 NEXA

### پیام‌رسان آفلاین، سریع و خصوصی

**ارتباط مستقیم بین دستگاه‌ها؛ بدون اینترنت، بدون سرور، بدون ثبت‌نام**

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Z5GIT/nexa)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://github.com/Z5GIT/nexa)
[![Offline](https://img.shields.io/badge/100%25-Offline-2196F3?style=for-the-badge&logo=wifi&logoColor=white)](https://github.com/Z5GIT/nexa)
[![Privacy](https://img.shields.io/badge/Privacy-First-8B5CF6?style=for-the-badge&logo=proton&logoColor=white)](https://github.com/Z5GIT/nexa)

[⬇️ دریافت آخرین نسخه](https://github.com/Z5GIT/nexa/releases/latest) ·
[📦 سورس کد](https://github.com/Z5GIT/nexa) ·
[🐛 گزارش مشکل](https://github.com/Z5GIT/nexa/issues)

</div>

> [!IMPORTANT]
> NEXA در مرحلهٔ توسعه است (نسخهٔ `0.3.0-rc.1`). قابلیت‌هایی که هنوز روی
> دو گوشی واقعی آزمایش نشده‌اند، در این مستند «آماده» یا «پایدار» معرفی
> نمی‌شوند. جزئیات وضعیت آزمون‌ها در
> [STAGE_2_TEST_REPORT.md](STAGE_2_TEST_REPORT.md) آمده است.

## 📱 پیش‌نمایش

![طرح مرجع صفحهٔ اصلی NEXA](design/reference-home.png)

این تصویر، طرح مرجع رابط کاربری است؛ تصاویر گرفته‌شده از اجرای واقعی
برنامه پس از آزمایش روی دستگاه اضافه خواهند شد.

## ✨ قابلیت‌ها

- گفت‌وگوی خصوصی بین دستگاه‌های نزدیک
- کشف و اتصال دستگاه‌ها از طریق Bluetooth Classic و Wi‑Fi Direct
- رابط کاربری فارسی و راست‌چین (RTL)
- ذخیره‌سازی محلی گفتگوها با Room
- رمزنگاری پیام با ECDH (P-256)، HKDF-SHA-256 و AES-256-GCM
- تأیید دستی کد جفت‌سازی در هر دو دستگاه پیش از ارسال پیام
- رمزنگاری داده‌های محلی با Android Keystore
- طراحی تاریک با الهام از Telegram و اجزای منتخب Material 3
- معماری ماژولار برای توسعه و نگهداری آسان

## 🧰 فناوری‌ها

| بخش | فناوری |
|---|---|
| زبان | Kotlin |
| رابط کاربری | Jetpack Compose |
| طراحی | Material 3 با اجزای اختصاصی NEXA |
| پایگاه داده | Room + KSP |
| رمزنگاری | ECDH P-256، HKDF-SHA-256، AES-256-GCM |
| ارتباط محلی | Android Bluetooth APIs و Wi‑Fi Direct (TCP socket) |
| ساخت خودکار | GitHub Actions |

## 📥 نصب

1. به بخش [Releases](https://github.com/Z5GIT/nexa/releases) بروید.
2. آخرین فایل `app-debug.apk` را دریافت کنید.
3. نصب از منابع نامشخص را روی دستگاه فعال کنید و APK را نصب کنید.

پیش‌نیازها:

- Android 8.0 (API 26) یا جدیدتر
- Bluetooth یا Wi‑Fi Direct روی هر دو دستگاه
- دسترسی مجوزهای Bluetooth / دستگاه‌های Wi‑Fi نزدیک

> نسخه‌های فعلی با کلید **debug** امضا شده‌اند و برای انتشار عمومی یا
> استفادهٔ روزمره مناسب نیستند. اگر هنوز نسخه‌ای در Releases منتشر نشده،
> از بخش Actions artifact با نام `NEXA-debug-apk` استفاده کنید.

## 🛠️ ساخت از سورس

پیش‌نیازها:

- JDK 17
- Android SDK Platform 37 و Build Tools 37.0.0
- Gradle 9.8.2 (اسکریپت `gradlew` نسخهٔ pin‌شده را خودکار دانلود و با
  SHA-256 بررسی می‌کند)
- دسترسی شبکه در اولین اجرا برای دریافت Gradle و وابستگی‌ها

```bash
git clone https://github.com/Z5GIT/nexa.git
cd nexa
python3 tools/verify_ui.py
./gradlew assembleDebug
```

در ویندوز:

```powershell
.\gradlew.bat assembleDebug
```

خروجی در مسیر زیر ساخته می‌شود:

```text
app/build/outputs/apk/debug/app-debug.apk
```

برای اجرای کامل آزمون‌ها، lint و ساخت APK آزمایشی:

```bash
./gradlew --no-daemon clean testDebugUnitTest lint assembleDebug assembleDebugAndroidTest
```

گردش‌کار GitHub Actions در
[.github/workflows/android.yml](.github/workflows/android.yml) با push،
Pull Request یا اجرای دستی اجرا می‌شود و Artifact با نام
`NEXA-debug-apk` را تولید می‌کند.

## 🧪 تست و کیفیت

پیش از انتشار هر نسخه باید موارد زیر بررسی شوند:

- کامپایل کامل پروژه و اجرای lint
- اجرای برنامه روی نسخه‌های پشتیبانی‌شدهٔ Android
- کشف دستگاه و اتصال واقعی با Bluetooth Classic
- اتصال واقعی با Wi‑Fi Direct
- تطبیق کد تأیید و ارسال/دریافت پیام بین حداقل دو دستگاه
- قطع و اتصال مجدد و مدیریت مجوزها
- بررسی ذخیره‌سازی و بازیابی گفتگوها

> موفقیت تست‌های ایستا یا ساخت APK به‌تنهایی به معنی تأیید عملکرد روی
> گوشی واقعی نیست. شبیه‌ساز هم جای آزمون Bluetooth و Wi‑Fi Direct روی
> سخت‌افزار را نمی‌گیرد.

## 🗺️ نقشه راه

- [x] طراحی اولیهٔ رابط کاربری فارسی
- [x] ساختار اولیهٔ پروژهٔ Android
- [x] رمزنگاری نشست و تأیید دستی جفت‌سازی
- [x] ذخیره‌سازی محلی پیام‌ها با Room
- [ ] تکمیل و اعتبارسنجی ارتباط Bluetooth روی دو گوشی واقعی
- [ ] تکمیل و اعتبارسنجی Wi‑Fi Direct روی دو گوشی واقعی
- [ ] پیام‌رسانی پایدار بین دو دستگاه
- [ ] بازیابی تاریخچهٔ گفتگو در رابط کاربری
- [ ] گروه‌ها و مدیریت اعضا
- [ ] ارسال عکس و فایل
- [ ] پیام صوتی
- [ ] اعلان‌های پایدار پس‌زمینه
- [ ] ممیزی مستقل امنیتی و انتشار نسخهٔ پایدار

## 🔒 حریم خصوصی و امنیت

NEXA برای ارتباط محلی و کاهش وابستگی به زیرساخت‌های اینترنتی ساخته
می‌شود:

- هیچ API آنلاین، Analytics، حساب ابری، تبلیغات یا endpoint راه‌دور در
  پروژه وجود ندارد.
- مجوز `INTERNET` فقط برای TCP socket محلی Wi‑Fi Direct استفاده می‌شود.
- متن پیام، کلید رمزنگاری، کد جفت‌سازی و شناسهٔ خصوصی دستگاه log نمی‌شود.
- `usesCleartextTraffic` غیرفعال است و `allowBackup` نیز خاموش است.

مدل تهدید و وضعیت رمزنگاری باید همراه با پیاده‌سازی نهایی مستند و بازبینی
شود. تا پیش از ممیزی مستقل، از ارسال اطلاعات حساس در نسخه‌های آزمایشی
خودداری کنید.

## 🤝 مشارکت

برای گزارش باگ یا پیشنهاد قابلیت:

- از بخش [Issues](https://github.com/Z5GIT/nexa/issues) استفاده کنید.
- برای تغییرات، یک Pull Request ارسال کنید.
- مراحل بازتولید باگ، مدل دستگاه و نسخهٔ Android را ذکر کنید.
- پیش از ارسال تغییر، `python3 tools/verify_ui.py` را اجرا کنید.

## 📄 مجوز

فایل `LICENSE` هنوز به پروژه اضافه نشده است؛ تا آن زمان مجوز استفاده و
توزیع مشخص نیست. پس از انتخاب مجوز، در این بخش اعلام خواهد شد.

---

<div align="center">

**NEXA — ارتباط نزدیک، بدون اینترنت.**

ساخته‌شده برای ارتباط محلی و خصوصی.

</div>
