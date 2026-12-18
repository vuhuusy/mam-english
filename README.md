# Mầm English

App Android (Kotlin + Jetpack Compose) học tiếng Anh cho người mất gốc. Chạy offline, giải thích bằng tiếng Việt hoặc tiếng Anh (chuyển trong Cài đặt).

## Tính năng (MVP)

| Mục | Nội dung |
|---|---|
| Lộ trình | 6 chủ đề × 3 bài × 6 từ (108 từ A1). Mỗi bài có một mẫu câu, phần học từng thẻ từ và phần luyện tập. Mở khoá tuần tự. |
| Thẻ từ | IPA (giọng Mỹ), từ loại, nghĩa VI/EN, câu ví dụ song ngữ, nghe thường và nghe chậm (TTS), nút “Nói theo” (shadowing). |
| Ôn tập | FSRS-6 lên lịch, xen kẽ chủ đề, dạng bài khó dần theo độ ổn định trí nhớ, tự chấm điểm. |
| Phát âm | Bảng 42 âm IPA (giọng Mỹ, theo ký hiệu của Cambridge) với mẹo so sánh với âm tiếng Việt, cùng bài luyện nghe phân biệt cặp âm dễ nhầm (ship/sheep, think/sink…). |
| Từ điển | Tìm trong từ của khoá học; mở Cambridge Anh–Việt hoặc Anh–Anh bằng Custom Tab; xem trong app nếu có API key. |

## Phương pháp học và cách app áp dụng

1. **Lặp lại ngắt quãng với FSRS-6.** Thuật toán này (cũng là thuật toán của Anki) được port từ `py-fsrs`. `FsrsTest` đối chiếu kết quả với các vector sinh từ bản gốc. Mục tiêu ghi nhớ chỉnh được trong khoảng 80–95%.
2. **Chủ động nhớ lại (retrieval practice).** Người học không bao giờ chỉ “đọc lại”. Dạng bài đi từ chọn nghĩa, sang nghe rồi chọn từ, chọn từ tiếng Anh, và cuối cùng là tự gõ từ. App chọn dạng bài theo stability của thẻ (`ExercisePlanner`). Người mất gốc tự đánh giá không chính xác, nên app tự chấm điểm (`Grader`): sai thì Again, gần đúng chính tả thì Hard, đúng thì Good, đúng nhanh thì Easy.
3. **Học xen kẽ (interleaving).** Phiên ôn trộn các chủ đề (`Interleaver`). Đáp án nhiễu lấy từ cùng chủ đề để buộc người học phân biệt. Bài cặp âm tối thiểu trộn nhiều cặp tương phản. Lưu ý: hiệu quả của interleaving dao động khá nhiều giữa các nghiên cứu. Nó phát huy rõ nhất khi bài tập buộc người học *phân biệt* những thứ dễ nhầm với nhau, nên app chỉ dùng ở chỗ đó.
4. **Shadowing.** Người học nghe câu mẫu, nói lại, rồi `RecognizerIntent` nhận dạng và app chấm độ khớp theo từ (LCS). Cách này đo độ rõ và nhịp, **không** chấm từng âm vị. Bằng chứng nghiên cứu cho shadowing mạnh về độ trôi chảy và ngữ điệu, còn yếu về phát âm từng âm.

## Kiến trúc

```
app/src/main/java/app/mamenglish/
├── domain/        Kotlin thuần, có unit test: srs/ (FSRS), practice/ (planner, grader, interleaver, shadowing), progress/ (streak)
├── data/          content/ (JSON assets), db/ (Room), settings/ (DataStore), study/ (StudyRepository), dictionary/ (Cambridge)
├── platform/      Speaker (TextToSpeech)
├── ui/            Compose + ViewModel theo từng màn hình; navigation type-safe (Navigation 2.8)
└── AppContainer   DI thủ công
```

Một vài quyết định và đánh đổi:
- **Một module `:app`.** Hiện chưa có lợi ích từ multi-module (build song song, ranh giới API). Code đã tách theo package `domain/data/ui`, nên sau này tách module chỉ là chuyển thư mục.
- **DI thủ công thay vì Hilt.** Dependency graph còn nhỏ. Nên chuyển sang Hilt khi có tầng backend/LLM (auth, nhiều client, scope theo tính năng).
- **Nội dung đóng gói trong assets** và đi qua `ContentRepository`. Khi có backend, chỉ cần thêm remote source và cache vào Room mà không phải sửa UI.
- **Lưu `review_log` đầy đủ** (rating, dạng bài, thời gian trả lời) để sau này tối ưu tham số FSRS riêng cho từng người dùng.

## Cambridge Dictionary

Cambridge không có API công khai miễn phí: key được cấp theo yêu cầu, và mặc định chỉ để đánh giá (evaluation). Vì vậy app:
- luôn mở trang Cambridge (Anh–Việt / Anh–Anh) bằng Custom Tab, không sao chép nội dung, nên không cần license;
- nếu có `CAMBRIDGE_API_KEY` lúc build (biến môi trường, `local.properties` hoặc GitHub secret), bật thêm nút “Xem trong app” để gọi `/api/v1/dictionaries/{dictCode}/search/first/`;
- **không** scrape website, vì làm vậy vi phạm điều khoản và hỏng mỗi khi Cambridge đổi HTML.

## Build APK

### Khởi tạo repo (một lần)
```bash
bash scripts/init-repo.sh   # chmod +x gradlew, chép ci/android.yml vào .github/workflows/, git init + commit đầu tiên
```

### GitHub Actions (khuyến nghị)
Push lên GitHub. Workflow `.github/workflows/android.yml` chạy kiểm tra nội dung, unit test, rồi `assembleDebug` và `assembleRelease`, và upload APK làm artifact. Khi push tag `v*`, APK release được gắn vào GitHub Release.

Ký release (tuỳ chọn). Tạo keystore một lần:
```bash
keytool -genkeypair -v -keystore release.jks -alias mam -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.jks   # dán vào secret MAM_KEYSTORE_BASE64
```
Các secret cần có: `MAM_KEYSTORE_BASE64`, `MAM_KEYSTORE_PASSWORD`, `MAM_KEY_ALIAS`, `MAM_KEY_PASSWORD`. Nếu không có, bản release được ký bằng debug key: vẫn cài sideload được nhưng không đưa lên Play Store được.

### Build trên máy
Cần JDK 17 và Android SDK (API 35). Tạo `local.properties` với `sdk.dir=/path/to/Android/Sdk`, rồi chạy:
```bash
./gradlew testDebugUnitTest assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Sửa nội dung

Không sửa trực tiếp `app/src/main/assets/content/*.json`. Sửa file nguồn trong `scripts/content/` (`words.py`, `course.py`, `ipa.py`), rồi chạy:
```bash
python3 scripts/content/build_content.py
```
Script này kiểm tra: id không trùng, mỗi từ dùng đúng một lần, câu ví dụ chứa từ, và mọi ký hiệu IPA trong từ đều có trong bảng âm. CI sẽ fail nếu file JSON không khớp với nguồn. Tương tự, chuỗi giao diện được sinh từ `scripts/gen_strings.py`.

## Lộ trình tiếp theo (gợi ý)

- **Backend + LLM.** Dùng API gateway của riêng bạn (FastAPI hoặc tương tự) để giữ key LLM và làm rate limit. **Tuyệt đối không nhúng key LLM vào APK**, vì APK dễ dàng bị dịch ngược. Nên bắt đầu với gia sư hội thoại theo ngữ cảnh bài học, giải thích lỗi sai, và sinh câu ví dụ theo các từ người học đang yếu (dựa vào `review_log`).
- Tối ưu tham số FSRS theo lịch sử của từng người (cần khoảng 1.000 lượt ôn trở lên).
- Ghi âm và chấm phát âm từng âm vị (cần một mô hình riêng; RecognizerIntent không làm được việc này).
- Thông báo nhắc ôn hằng ngày (WorkManager).
