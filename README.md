<div align="center">

# 🦆 داکی مسیجر | DUCKI MESSENGER

### پیام‌رسان محلی اندروید

**ارتباط مستقیم دستگاه‌ها با Bluetooth و Wi‑Fi Direct؛ بدون سرور پیام‌رسان مرکزی**

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Version](https://img.shields.io/badge/version-1.1.0--experimental-4161E8?style=for-the-badge)
![Status](https://img.shields.io/badge/status-experimental-orange?style=for-the-badge)

<img src="design/ducki-original-icon.png" alt="لوگوی اصلی داکی مسیجر" width="150" />

[⬇️ دریافت نسخهٔ آزمایشی](https://github.com/Z5GIT/nexa/releases/latest) ·
[🐛 گزارش باگ](https://github.com/Z5GIT/nexa/issues) ·
[📦 سورس کد](https://github.com/Z5GIT/nexa)

</div>

> [!IMPORTANT]
> نسخهٔ `1.1.0` یک **نسخهٔ آزمایشی (experimental)** است. APK فعلی با کلید
> debug امضا شده و ارتباط Bluetooth/Wi‑Fi Direct هنوز روی دو گوشی واقعی
> آزمون نشده است. از آن برای اطلاعات حساس استفاده نکنید.

## معرفی

داکی مسیجر یک پروژهٔ اندرویدی برای پیام‌رسانی محلی بین دستگاه‌های نزدیک
است. هدف پروژه، فراهم‌کردن گفت‌وگو بدون اتکا به سرور مرکزی پیام‌رسان است.
ارتباط محلی از قابلیت‌های Bluetooth Classic و Wi‑Fi Direct اندروید استفاده
می‌کند.

## ✨ قابلیت‌های موجود در سورس

- رابط فارسی و راست‌چین با Jetpack Compose و Material 3
- صفحه‌های گفت‌وگوها، مخاطبین، دستگاه‌های نزدیک و تنظیمات
- صفحهٔ گفت‌وگوی خصوصی و ذخیره‌سازی محلی پیام‌ها با Room
- رمزنگاری پیام با ECDH (P-256)، HKDF-SHA-256 و AES-256-GCM
- تأیید دستی کد جفت‌سازی در دستگاه مقصد پیش از ارسال پیام
- رمزنگاری داده‌های محلی با Android Keystore
- کنترلرهای کشف/ارتباط Bluetooth Classic و Wi‑Fi Direct

## ⚠️ موارد ناتمام یا تأییدنشده

- ورود اولیه با نام اجباری، نام خانوادگی اختیاری و تصویر پروفایل
- آموزش مرحله‌ای قابل رد کردن
- ذخیره و مدیریت کامل فهرست دستگاه‌های مورداعتماد بین اجراهای برنامه
- تماس صوتی واقعی؛ در سورس فعلی تماس عملیاتی نیست
- ارسال کامل عکس، فایل، گروه و پیام صوتی
- آزمون سرتاسری ارتباط روی دو گوشی واقعی
- ممیزی مستقل امنیتی

وجود کلاس ارتباطی یا موفقیت تست ایستا، به معنی اثبات عملکرد کامل این
قابلیت‌ها نیست.

## 🧰 فناوری‌ها

| بخش | فناوری |
|---|---|
| زبان | Kotlin |
| رابط | Jetpack Compose، Material 3 |
| ذخیره‌سازی | Room + KSP |
| ارتباط محلی | Android Bluetooth APIs، Wi‑Fi Direct (TCP socket) |
| امنیت | Android Keystore، ECDH/HKDF/AES-GCM |
| CI | GitHub Actions |

## 📥 نصب

1. به بخش [Releases](https://github.com/Z5GIT/nexa/releases) بروید.
2. فایل `app-debug.apk` را از آخرین نسخهٔ آزمایشی دانلود کنید.
3. نصب از منابع نامشخص را فعال کنید و APK را نصب کنید.
4. مجوزهای Bluetooth، دستگاه‌های Wi‑Fi نزدیک و Location را صادر کنید.

پیش‌نیاز: Android 8.0 (API 26) یا جدیدتر.

> اگر هنوز نسخه‌ای در Releases منتشر نشده، از تب Actions و Artifact با نام
> `Ducki-debug-apk` استفاده کنید.

## 🛠️ ساخت APK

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

مسیر خروجی:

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
`Ducki-debug-apk` را تولید می‌کند. تست Instrumentation روی شبیه‌ساز به‌صورت
دستی (workflow_dispatch) و غیرمسدودکننده اجرا می‌شود؛ چون بوت شبیه‌ساز در
محیط CI ناپایدار است.

## 🧪 تست پیش از انتشار

- [x] Build کامل و بدون خطا در CI
- [x] Android lint و تست‌های واحد در CI
- [ ] اجرای رابط روی دستگاه واقعی
- [ ] جفت‌سازی اولیه و تأیید در دستگاه مقصد
- [ ] اتصال مجدد همراه با اعتبارسنجی کلید هویت
- [ ] ارسال و دریافت پیام بین دو گوشی
- [ ] قطع ارتباط و بازیابی نشست
- [ ] بررسی مجوزها در نسخه‌های مختلف Android
- [ ] آزمون تماس صوتی پس از پیاده‌سازی واقعی

## 🔒 حریم خصوصی

تا زمانی که مدل تهدید و پیاده‌سازی امنیتی بازبینی نشده و ارتباط روی دستگاه
واقعی آزمایش نشده است، این نسخه را برای اطلاعات حساس یا محرمانه استفاده
نکنید. اعتماد دستگاه نباید فقط بر پایهٔ نام دستگاه یا MAC address باشد؛
کلید هویت رمزنگاری‌شده باید بررسی شود.

- هیچ API آنلاین، Analytics، حساب ابری یا تبلیغات در پروژه وجود ندارد.
- مجوز `INTERNET` فقط برای TCP socket محلی Wi‑Fi Direct استفاده می‌شود.
- `usesCleartextTraffic` و `allowBackup` غیرفعال هستند.

## 📄 وضعیت نسخه و مجوز

نسخهٔ `1.1.0` یک بستهٔ توسعه‌ای است، نه انتشار نهایی بدون باگ. جزئیات دامنهٔ
نسخه در [VERSION_1.1_SCOPE.md](VERSION_1.1_SCOPE.md) و نتیجهٔ بررسی بسته در
[TEST_REPORT_1.1.md](TEST_REPORT_1.1.md) قرار دارد.

فایل `LICENSE` هنوز به پروژه اضافه نشده است؛ تا آن زمان مجوز استفاده و
توزیع مشخص نیست.

---

<div align="center">

**داکی مسیجر — ارتباط نزدیک، بدون سرور مرکزی.**

</div>
