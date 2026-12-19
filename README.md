# Mầm English

App Android (Kotlin + Jetpack Compose) học tiếng Anh cho người mất gốc. Chạy offline, giải thích bằng tiếng Việt hoặc tiếng Anh (chuyển trong Cài đặt).

## Tính năng (MVP)

| Mục | Nội dung |
|---|---|
| Lộ trình | 6 chủ đề × 3 bài × 6 từ (108 từ A1). Mỗi bài có một mẫu câu, phần học từng thẻ từ và phần luyện tập. Mở khoá tuần tự. |
| Thẻ từ | IPA (giọng Mỹ), từ loại, nghĩa VI/EN, câu ví dụ song ngữ, nghe thường và nghe chậm (TTS), nút “Nói theo” (shadowing). |
| Ôn tập | FSRS-6 lên lịch, xen kẽ chủ đề, dạng bài khó dần theo độ ổn định trí nhớ, tự chấm điểm. |
| Phát âm | Bảng 42 âm IPA (giọng Mỹ, theo ký hiệu của Cambridge) với mẹo so sánh với âm tiếng Việt, cùng bài luyện nghe phân biệt cặp âm dễ nhầm (ship/sheep, think/sink…). |
| Từ điển | Từ điển offline Anh–Anh và Anh–Việt (gói SQLite tải hoặc nhập một lần): phiên âm Anh/Mỹ, nghĩa theo từ loại, từ đồng nghĩa và trái nghĩa, nhãn NGSL/NAWL, câu ví dụ song ngữ, tra ngược từ tiếng Việt. |
| Âm thanh | 3 bản nhạc nền lặp liền mạch (lo-fi, piano, mưa & không gian), tự nhỏ lại khi app đọc từ và dừng khi luyện nói; hiệu ứng đúng/sai/hoàn thành. Bật/tắt nhanh ở màn hình chính, chỉnh trong Cài đặt. |
| Widget | Ôn tập hôm nay (thẻ đến hạn, chuỗi ngày), Từ mỗi ngày, Lối tắt. |

## Phương pháp học và cách app áp dụng

1. **Lặp lại ngắt quãng với FSRS-6.** Thuật toán này (cũng là thuật toán của Anki) được port từ `py-fsrs`. `FsrsTest` đối chiếu kết quả với các vector sinh từ bản gốc. Mục tiêu ghi nhớ chỉnh được trong khoảng 80–95%.
2. **Chủ động nhớ lại (retrieval practice).** Người học không bao giờ chỉ “đọc lại”. Dạng bài đi từ chọn nghĩa, sang nghe rồi chọn từ, chọn từ tiếng Anh, và cuối cùng là tự gõ từ. App chọn dạng bài theo stability của thẻ (`ExercisePlanner`). Người mất gốc tự đánh giá không chính xác, nên app tự chấm điểm (`Grader`): sai thì Again, gần đúng chính tả thì Hard, đúng thì Good, đúng nhanh thì Easy.
3. **Học xen kẽ (interleaving).** Phiên ôn trộn các chủ đề (`Interleaver`). Đáp án nhiễu lấy từ cùng chủ đề để buộc người học phân biệt. Bài cặp âm tối thiểu trộn nhiều cặp tương phản. Lưu ý: hiệu quả của interleaving dao động khá nhiều giữa các nghiên cứu. Nó phát huy rõ nhất khi bài tập buộc người học *phân biệt* những thứ dễ nhầm với nhau, nên app chỉ dùng ở chỗ đó.
4. **Shadowing.** Người học nghe câu mẫu, nói lại, rồi `RecognizerIntent` nhận dạng và app chấm độ khớp theo từ (LCS). Cách này đo độ rõ và nhịp, **không** chấm từng âm vị. Bằng chứng nghiên cứu cho shadowing mạnh về độ trôi chảy và ngữ điệu, còn yếu về phát âm từng âm.

## Kiến trúc

```
app/src/main/java/app/mamenglish/
├── domain/        Kotlin thuần, có unit test: srs/ (FSRS), practice/ (planner, grader, interleaver, shadowing), progress/ (streak)
├── data/          content/ (JSON assets), db/ (Room), settings/ (DataStore), study/ (StudyRepository), dictionary/ (gói từ điển offline)
├── platform/      Speaker (TextToSpeech)
├── ui/            Compose + ViewModel theo từng màn hình; navigation type-safe (Navigation 2.8)
└── AppContainer   DI thủ công
```

Một vài quyết định và đánh đổi:
- **Một module `:app`.** Hiện chưa có lợi ích từ multi-module (build song song, ranh giới API). Code đã tách theo package `domain/data/ui`, nên sau này tách module chỉ là chuyển thư mục.
- **DI thủ công thay vì Hilt.** Dependency graph còn nhỏ. Nên chuyển sang Hilt khi có tầng backend/LLM (auth, nhiều client, scope theo tính năng).
- **Nội dung đóng gói trong assets** và đi qua `ContentRepository`. Khi có backend, chỉ cần thêm remote source và cache vào Room mà không phải sửa UI.
- **Lưu `review_log` đầy đủ** (rating, dạng bài, thời gian trả lời) để sau này tối ưu tham số FSRS riêng cho từng người dùng.


## Build APK

### GitHub Actions (khuyến nghị)
Push lên GitHub. Workflow `.github/workflows/android.yml` chạy kiểm tra nội dung, unit test, rồi `assembleDebug` và `assembleRelease`, và upload APK làm artifact. Khi push tag `v*`, APK release được gắn vào GitHub Release.

**Ký release (bắt buộc để cập nhật đè).** Android chỉ cho cài bản mới đè lên bản cũ khi cả hai được ký bằng *cùng một khoá*. Workflow sẽ từ chối build bản release nếu chưa có khoá. Tạo khoá một lần trên máy của bạn:
```bash
keytool -genkeypair -v -keystore mam-release.jks -alias mam -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 mam-release.jks > mam-release.jks.b64
```
Keystore mặc định là PKCS12, nên mật khẩu khoá trùng với mật khẩu keystore. Sau đó thêm 4 secret trong Settings → Secrets and variables → Actions (hoặc dùng `gh secret set NAME -R vuhuusy/mam-english`):

| Secret | Giá trị |
|---|---|
| `MAM_KEYSTORE_BASE64` | nội dung file `mam-release.jks.b64` |
| `MAM_KEYSTORE_PASSWORD` | mật khẩu keystore |
| `MAM_KEY_ALIAS` | `mam` |
| `MAM_KEY_PASSWORD` | mật khẩu keystore (giống trên) |

**Cất `mam-release.jks` và mật khẩu ở nơi an toàn, ngoài repo.** Mất khoá thì không thể phát hành bản cập nhật cho máy đã cài; người dùng sẽ phải gỡ app và mất tiến độ học.

### Build trên máy
Cần JDK 17 và Android SDK (API 35). Tạo `local.properties` với `sdk.dir=/path/to/Android/Sdk`, rồi chạy:
```bash
./gradlew testDebugUnitTest assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Từ điển offline

Workflow `Dictionary pack` (chạy tay trong tab Actions, nhập `version`) tải các nguồn dưới đây, build `mam-dict-v<version>.sqlite.gz` bằng `scripts/dictionary/build_dict.py`, rồi đăng lên Release `dict-v<version>`.

| Nguồn | Nội dung | Giấy phép |
|---|---|---|
| Wiktionary (kaikki.org/wiktextract) | định nghĩa Anh–Anh, IPA Anh/Mỹ, ví dụ, bản dịch tiếng Việt | CC BY-SA 4.0 / GFDL |
| Open English WordNet 2025 | đồng nghĩa, trái nghĩa | CC BY 4.0 |
| NGSL 1.2 / NAWL 1.2 | nhãn từ thông dụng / từ học thuật | CC BY-SA 4.0 |
| Tatoeba | câu ví dụ Anh–Việt | CC BY 2.0 FR |
| wordfreq | xếp hạng tần suất để sắp kết quả | CC BY-SA 4.0 |
| Hồ Ngọc Đức (FVDP) | nghĩa Anh–Việt chi tiết | GPL-2.0 (chỉ dùng cá nhân) |

Trong app có hai cách cài gói:
- **Tải về:** tải thẳng từ `DICT_PACK_URL`. Cách này chỉ chạy khi nơi chứa file là public.
- **Chọn file đã tải:** dùng khi repo là private. Tải file `.sqlite.gz` từ trang Releases bằng trình duyệt đã đăng nhập GitHub, rồi chọn file đó trong app.

App tự giải nén, kiểm tra `schema_version`, rồi thay file cũ bằng thao tác đổi tên nguyên tử (atomic rename).

Test nhanh pipeline bằng dữ liệu mẫu: `python3 scripts/dictionary/test_build_dict.py`.

## Ngôn ngữ giao diện (i18n)

- Chuỗi giao diện: `res/values/` (tiếng Anh, mặc định) và `res/values-vi/` (tiếng Việt), sinh từ một bảng duy nhất trong `scripts/gen_strings.py` (có plurals, kiểm tra khoá trùng, bản dịch rỗng, placeholder lệch). CI chạy `--check`.
- Cài đặt › Ngôn ngữ ứng dụng: Android 13+ dùng API ngôn ngữ theo ứng dụng của hệ thống; Android 8–12 lưu lựa chọn và tạo lại màn hình. Widget dùng cùng ngôn ngữ.
- Ngôn ngữ giao diện tách khỏi nội dung học: từ tiếng Anh, IPA, âm thanh, câu ví dụ không đổi; "Ngôn ngữ giải thích nghĩa" là cài đặt riêng.

## Âm thanh

Nhạc nền và hiệu ứng trong `app/src/main/res/raw/` được tổng hợp hoàn toàn bằng code (không dùng sample), nên là tác phẩm gốc theo cùng giấy phép GPL của dự án. Muốn chỉnh giai điệu, tempo hay âm lượng thì sửa `scripts/audio/make_audio.py` rồi chạy lại:

```bash
python3 scripts/audio/make_audio.py --out app/src/main/res/raw   # cần numpy, scipy, pyloudnorm, ffmpeg (libvorbis)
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

## Giấy phép

Mầm English được phát hành theo **GPL-3.0-or-later** (xem [LICENSE](LICENSE)). Lý do: app phân phối dữ liệu từ từ điển Hồ Ngọc Đức (GPL-2.0-or-later) cùng dữ liệu CC BY-SA 4.0 (Wiktionary, Octanove). CC BY-SA 4.0 chỉ tương thích một chiều với GPLv3, nên GPLv3 là giấy phép chung ghép được cả hai. Nguồn dữ liệu và ghi công đầy đủ nằm trong [NOTICE.md](NOTICE.md).

Khi phân phối lại APK hoặc gói từ điển, bạn phải kèm giấy phép và cung cấp mã nguồn tương ứng (repo này).

## Tài khoản, đồng bộ và lộ trình cá nhân

- **Đăng nhập Google (bắt buộc)** qua Credential Manager + Firebase Auth. Cấu hình nằm trong `app/google-services.json`, CI ghi file này từ secret `GOOGLE_SERVICES_JSON`; `scripts/check_google_services.py` kiểm tra đủ hai app (`app.mamenglish`, `app.mamenglish.debug`), OAuth web client và vân tay SHA.
- **Đồng bộ** (`data/sync/CloudSync.kt`): Room vẫn là nguồn chính, mọi thay đổi được đẩy lên Firestore `users/{uid}` (thẻ FSRS, bài học, âm, lịch sử ôn theo ngày, hồ sơ). Lần đầu đăng nhập trên một máy sẽ gộp hai chiều; các lần sau chỉ kéo phần thay đổi. Quy tắc gộp nằm trong `SyncMerge` (có unit test). Quy tắc Firestore: `firebase/firestore.rules`.
- **Nhiều người dùng**: mỗi máy giữ dữ liệu của một tài khoản; đổi tài khoản hoặc đăng xuất sẽ xoá dữ liệu trên máy (đã lưu trên cloud).
- **Lộ trình cá nhân**: bài kiểm tra đầu vào thích ứng 24 câu (`domain/placement`), mục tiêu + thời gian mỗi ngày, `PathPlanner` dựng lộ trình theo trình độ và mục tiêu, `AdaptiveRules` tự lên/xuống trình độ theo kết quả 2 tuần gần nhất.
