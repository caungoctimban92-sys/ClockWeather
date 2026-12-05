# ClockWeather
## Quy trình build & cập nhật (thỏa thuận với chủ app)

- **Mặc định mọi bản build là THỬ NGHIỆM**: chạy workflow "Build APK" với `kenh=thu-nghiem` (mặc định).
  Bản này là pre-release trên GitHub, có link APK để cài tay test, nhưng app **không** báo cập nhật.
- **Chủ app tự phát hành** khi thấy ổn: mở trang release vX.YY trên GitHub → Edit → bỏ tích "Set as a pre-release",
  tích "Set as the latest release" → Update release. (Phiên Claude không có quyền sửa release.)
  Lúc đó mục "Cập nhật ứng dụng" trong app mới thấy bản mới.
- App đọc `releases/latest` (chỉ bản chính thức). Ghi chú "Có gì mới" = tiêu đề commit kể từ bản chính thức trước,
  nên viết tiêu đề commit ngắn gọn, dễ hiểu cho người dùng.
