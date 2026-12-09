# Hướng dẫn lấy file APK Lái Xe Việt (2 cách)

## Cách 1: Tự động build APK miễn phí trên GitHub (Không cần cài Android Studio)
1. Giải nén thư mục `lai-xe-viet-android` và tải toàn bộ lên một repository mới trên GitHub (đã có sẵn file `.github/workflows/build-apk.yml`).
2. Vào tab **Actions** trên GitHub -> chọn **Build Lái Xe Việt APK** -> bấm **Run workflow**.
3. Chờ khoảng 2–3 phút, tải file `lai-xe-viet-debug-apk.zip` ở mục **Artifacts** về giải nén để lấy `app-debug.apk` cài lên điện thoại.

## Cách 2: Build trực tiếp trên máy tính bằng Android Studio
1. Mở thư mục `lai-xe-viet-android` bằng **Android Studio** (JDK 17+).
2. Chờ Gradle đồng bộ thư viện `MapLibre Native` và `Play Services Location`.
3. Cắm điện thoại Android (bật USB Debugging) và nhấn **Run**, hoặc vào menu **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.
4. File APK sẽ nằm tại `app/build/outputs/apk/debug/app-debug.apk`.
