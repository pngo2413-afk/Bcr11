# B/P TABLE TRACKER — Hướng Dẫn Build APK (Debug & Release)

## Yêu Cầu Hệ Thống
- **Android Studio**: Ladybug (2024.2.1) trở lên
- **JDK**: 17 (tích hợp sẵn trong Android Studio)
- **Android SDK**: Platform 35 (Android 15), Build-Tools 35.0.0
- **Thiết bị chạy**: Android 8.0 (API 26) đến Android 15 (API 35)

## 1. Mở Dự Án Trong Android Studio
1. Giải nén file `BPTableTracker-AndroidStudio.zip`.
2. Mở Android Studio -> **Open** -> chọn thư mục `BPTableTracker`.
3. Chờ Gradle Sync tải các thư viện (Jetpack Compose, Room, ML Kit Text Recognition).

## 2. Build APK Debug (Cài Đặt Nhanh Để Kiểm Tra)
### Cách A: Qua Giao Diện Android Studio
1. Chọn menu **Build** -> **Build Bundle(s) / APK(s)** -> **Build APK(s)**.
2. File APK xuất ra tại:
   `app/build/outputs/apk/debug/app-debug.apk`
3. Cài lên điện thoại qua USB Debugging (`adb install app/build/outputs/apk/debug/app-debug.apk`) hoặc copy file vào điện thoại.

### Cách B: Qua Terminal
```bash
./gradlew assembleDebug
```

## 3. Build APK Release (Đóng Gói Phát Hành)
1. Tạo Keystore ký ứng dụng:
```bash
keytool -genkey -v -keystore bp-tracker-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias bptracker
```
2. Trong Android Studio chọn **Build** -> **Generate Signed Bundle / APK...** -> chọn **APK**.
3. Chọn file `bp-tracker-release.jks`, nhập mật khẩu và alias `bptracker`.
4. Chọn build variant `release` -> nhấn **Create**.
5. File APK hoàn chỉnh nằm tại:
   `app/build/outputs/apk/release/app-release.apk`

## 4. Kiểm Tra Quyền Trên Android 13 / 14 / 15
- **POST_NOTIFICATIONS (Android 13+)**: Cần thiết để hiển thị thanh thông báo Foreground Service khi MediaProjection chạy.
- **SYSTEM_ALERT_WINDOW**: Bật "Hiển thị trên ứng dụng khác" để dùng cửa sổ nổi Overlay.
- **MediaProjection (Android 14/15)**: Mỗi lần nhấn **Bắt đầu (Start)**, hệ thống Android yêu cầu xác nhận chia sẻ màn hình (chọn "Toàn bộ màn hình" để nhận diện đa bàn chính xác nhất). Nếu người dùng thu hồi quyền hoặc tắt chia sẻ từ thanh trạng thái, `MediaProjection.Callback.onStop()` tự động chuyển trạng thái về `STOPPED`.

## 5. Quy Tắc An Toàn & Dữ Liệu
- Ứng dụng **không khai báo quyền INTERNET** trong `AndroidManifest.xml`: toàn bộ ảnh chụp màn hình được xử lý cục bộ trên thiết bị bằng ML Kit On-Device OCR và giải phóng khỏi bộ nhớ ngay sau mỗi khung hình.
- Tỷ lệ phần trăm `B%`, `P%`, `T%` được tính **100% từ dữ liệu lịch sử thực tế** đã lưu trong Room Database, không giả lập và không đưa ra dự đoán thắng thua.
