# طلا

اپ اندروید قیمت لحظه‌ای طلا، حباب، ماشین حساب طلا و اعلان قیمت.
نوشته‌شده با Kotlin و Jetpack Compose.

## بیلد

پیش‌نیاز: Android Studio (یا Android SDK و JDK 17 به بالا).

| کار | VS Code | ترمینال | خروجی |
| --- | --- | --- | --- |
| APK نهایی | `Ctrl+Shift+B` | `gradlew assembleRelease` | `build/tala.apk` |
| APK دیباگ | Run Task ← Build debug APK | `gradlew assembleDebug` | `build/tala-debug.apk` |
| باندل فروشگاه | Run Task ← Build release bundle | `gradlew bundleRelease` | `build/tala.aab` |
| تست‌ها | Run Task ← Run tests | `gradlew testDebugUnitTest` | |
| تست‌های UI (گوشی یا امولاتور) | | `gradlew connectedDebugAndroidTest` | |

تست‌های UI تنظیمات ذخیره‌شده‌ی برنامه را روی همان دستگاه پاک می‌کنند.

## کلید امضا

نسخه‌ی release با `keystore/tala.jks` امضا می‌شود و رمزش در `keystore.properties` است.
این دو عمداً در گیت نیستند. **از هر دو نسخه‌ی پشتیبان بگیرید**: بدون آن‌ها نمی‌شود برای
نسخه‌های نصب‌شده آپدیت داد. اگر نباشند، بیلد release با کلید دیباگ امضا می‌شود.

## ساختار کد

`app/src/main/kotlin/com/tala/tala/`

- `Prices.kt`، `Bitycle.kt`، `Http.kt`: دریافت قیمت‌ها و محاسبه‌ی قیمت واقعی و حباب
- `GoldCalculator.kt`: محاسبات ماشین حساب
- `PriceCheck.kt`، `NotificationSchedule.kt`: زمان‌بندی و اجرای بررسی در پس‌زمینه
- `Notifications.kt`، `BubbleAlert.kt`: اعلان‌ها
- `Store.kt`، `NotificationSettings.kt`: تنظیمات ذخیره‌شده
- `ui/`: صفحه‌ها، منو و تم

شماره‌ی نسخه در `app/build.gradle.kts` است (`versionCode` و `versionName`).

فونت: [وزیرمتن](https://github.com/rastikerdar/vazirmatn) با مجوز OFL (در پوشه‌ی `licenses`).
برای کم شدن حجم، فایل‌های فونت فقط حروف فارسی و عربی پایه، لاتین پایه، رقم‌ها و علائم رایج را دارند.
نویسه‌های دیگر با فونت خود گوشی نشان داده می‌شوند.
