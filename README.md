# GTA 6 Cloud — Live Translator (Android, mã nguồn)

App Android chạy nền, **tự động chụp màn hình game mỗi X giây**, gửi **Gemini Vision API** dịch sang Tiếng Việt, hiện bản dịch đè (overlay) lên game cloud (GTA 6 qua Xbox Cloud / GeForce NOW / Boosteroid...).

## Cách hoạt động

```
Game cloud (GTA 6)
   │ MediaProjection chụp màn hình mỗi 3-10s
   ▼
OverlayService (foreground service)
   │ Bitmap thu nhỏ → base64
   ▼
Gemini 2.0 Flash Vision API
   │ JSON {original, translated}
   ▼
Panel nổi đè lên game hiển thị bản dịch
```

## Tự build APK không cần máy tính

Repo này có sẵn GitHub Actions (.github/workflows/build.yml). Mỗi lần push lên main, GitHub tự build APK:

1. Vào tab **Actions**
2. Chọn workflow **Build APK** mới nhất
3. Tải artifact **app-debug-apk** về điện thoại
4. Cài file .apk (cho phép cài từ nguồn không rõ)

## Cài đặt trong app

1. Nhập **Gemini API key** (miễn phí: https://aistudio.google.com/apikey)
2. Bấm **Cấp quyền hiện overlay** → bật cho phép
3. Chọn khoảng tự dịch: 5 giây (khuyến nghị)
4. Bấm **Bắt đầu dịch trực tiếp** → Android hỏi quyền chụp màn hình → đồng ý
5. Mở game cloud → bản dịch tự hiện ở góc màn hình, kéo thả được

## Lưu ý

- **Độ trễ 2-4 giây** là bình thường (AI + mạng).
- Để **5 giây/lần** là hợp lý; 3 giây tốn pin và token.
- Một số dịch vụ cloud game chặn chụp màn hình (ảnh đen) — do dịch vụ chặn, không phải lỗi app.
- **Không up API key** lên GitHub.

## Cấu trúc

```
app/src/main/java/com/live/translator/
├── MainActivity.kt     # UI cài đặt, xin quyền
├── OverlayService.kt   # Service nền + vòng lặp tự chụp/dịch + overlay
├── ScreenCapture.kt    # MediaProjection -> Bitmap
└── GeminiClient.kt     # Gọi Gemini Vision API
```
