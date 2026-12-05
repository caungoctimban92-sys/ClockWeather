# ClockWeather
## Quy trình build & cập nhật (thỏa thuận với chủ app)

- **Mặc định mọi bản build là THỬ NGHIỆM**: chạy workflow "Build APK" với `kenh=thu-nghiem` (mặc định).
  Bản này là pre-release trên GitHub, có link APK để cài tay test, nhưng app **không** báo cập nhật.
- **Chỉ khi chủ app báo "ok / phát hành"** mới chuyển bản đó thành chính thức:
  `gh api -X PATCH repos/caungoctimban92-sys/ClockWeather/releases/<id> -F prerelease=false -f make_latest=true -f name="vX.YY"`
  (hoặc build lại với `kenh=chinh-thuc`). Lúc đó mục "Cập nhật ứng dụng" trong app mới thấy bản mới.
- App đọc `releases/latest` (chỉ bản chính thức). Ghi chú "Có gì mới" = tiêu đề commit kể từ bản chính thức trước,
  nên viết tiêu đề commit ngắn gọn, dễ hiểu cho người dùng.
