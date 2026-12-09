# Hướng dẫn tích hợp Apple CarPlay trên iPhone

1. File `.apk` chỉ chạy trên hệ điều hành Android và **Android Auto** (đã được tích hợp sẵn trong `LaiXeVietCarAppService.kt`).
2. Để chạy trên **Apple CarPlay (iPhone)**, bạn mở Xcode trên máy Mac, tạo dự án iOS App (Swift), thêm `CarPlay` capability và `com.apple.developer.carplay-navigation` entitlement từ tài khoản Apple Developer, sau đó copy file `CarPlaySceneDelegate.swift` vào dự án Xcode để biên dịch lên iPhone.
