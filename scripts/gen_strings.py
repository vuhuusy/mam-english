"""Generates res/values (Vietnamese, default) and res/values-en strings.xml from one table,
so both locales always have identical keys. Run from repo root: python3 scripts/gen_strings.py"""
from xml.sax.saxutils import escape
from pathlib import Path

S = {
 "app_name": ("Mầm English", "Mầm English"),
 "tab_learn": ("Học", "Learn"),
 "tab_review": ("Ôn tập", "Review"),
 "tab_ipa": ("Phát âm", "Sounds"),
 "tab_dictionary": ("Từ điển", "Dictionary"),
 "action_again": ("Làm lại", "Try again"),
 "action_back": ("Quay lại", "Back"),
 "action_check": ("Kiểm tra", "Check"),
 "action_clear": ("Xoá", "Clear"),
 "action_close": ("Đóng", "Close"),
 "action_continue": ("Tiếp tục", "Continue"),
 "action_done": ("Xong", "Done"),
 "action_next": ("Tiếp", "Next"),
 "action_review_now": ("Ôn tập ngay", "Review now"),
 "action_start": ("Bắt đầu", "Start"),
 "action_start_drill": ("Luyện nghe phân biệt âm", "Start listening drill"),
 "cd_listen": ("Nghe", "Listen"),
 "cd_listen_slow": ("Nghe chậm", "Listen slowly"),
 "error_generic": ("Có lỗi xảy ra. Vui lòng thử lại.", "Something went wrong. Please try again."),
 "stat_streak": ("Ngày liên tiếp", "Day streak"),
 "stat_due": ("Cần ôn", "Due"),
 "stat_learned": ("Đã nhớ", "Learned"),
 "path_locked_message": ("Hãy hoàn thành bài trước để mở khoá bài này.", "Finish the previous lesson to unlock this one."),
 "path_review_title": ("Có %1$d từ cần ôn", "%1$d words to review"),
 "path_review_body": ("Ôn đúng lúc sắp quên giúp nhớ lâu hơn nhiều so với học bài mới.", "Reviewing right before you forget builds memory faster than new lessons."),
 "path_next_lesson": ("Bài tiếp theo", "Next lesson"),
 "path_all_done": ("Bạn đã hoàn thành tất cả bài học. Tiếp tục ôn tập mỗi ngày nhé!", "You finished every lesson. Keep reviewing daily!"),
 "path_lesson_words": ("%1$d từ", "%1$d words"),
 "path_lesson_score": ("%1$d từ · đúng %2$d%%", "%1$d words · %2$d%% correct"),
 "lesson_pattern_title": ("Mẫu câu của bài", "Sentence pattern"),
 "lesson_start_words": ("Học từ mới", "Learn the words"),
 "lesson_word_counter": ("Từ %1$d / %2$d", "Word %1$d of %2$d"),
 "lesson_start_practice": ("Luyện tập", "Practice"),
 "lesson_done_title": ("Hoàn thành bài học!", "Lesson complete!"),
 "lesson_done_score": ("Đúng ngay lần đầu: %1$d%%", "First-try accuracy: %1$d%%"),
 "lesson_done_body": ("%1$d từ đã được thêm vào lịch ôn tập. Ứng dụng sẽ nhắc bạn ôn đúng lúc sắp quên.", "%1$d words were added to your review schedule. You will see them again right before you would forget."),
 "ex_prompt_meaning": ("Từ này nghĩa là gì?", "What does this word mean?"),
 "ex_prompt_listening": ("Nghe và chọn từ đúng", "Listen and choose the word"),
 "ex_prompt_word": ("Chọn từ tiếng Anh", "Choose the English word"),
 "ex_prompt_typing": ("Gõ từ tiếng Anh", "Type the English word"),
 "ex_listen_again": ("Nghe lại", "Listen again"),
 "ex_listen_slow": ("Nghe chậm", "Listen slowly"),
 "ex_type_hint": ("Từ có %1$d ký tự", "%1$d letters"),
 "ex_correct": ("Chính xác!", "Correct!"),
 "ex_near_miss": ("Gần đúng! Chú ý chính tả.", "Almost! Check the spelling."),
 "ex_wrong": ("Chưa đúng", "Not quite"),
 "review_title": ("Ôn tập", "Review"),
 "review_empty_title": ("Chưa có từ nào cần ôn", "Nothing to review"),
 "review_empty_body": ("Học bài mới để thêm từ vào lịch ôn tập.", "Learn a lesson to add words to your schedule."),
 "review_done_title": ("Xong phần ôn tập!", "Review complete!"),
 "review_done_body": ("Bạn trả lời đúng %1$d / %2$d lượt.", "You got %1$d of %2$d right."),
 "review_next_due": ("Lượt ôn tiếp theo: %1$s", "Next review: %1$s"),
 "ipa_title": ("Bảng phiên âm IPA", "IPA chart"),
 "ipa_short_vowels": ("Nguyên âm ngắn", "Short vowels"),
 "ipa_long_vowels": ("Nguyên âm dài", "Long vowels"),
 "ipa_diphthongs": ("Nguyên âm đôi", "Diphthongs"),
 "ipa_consonants": ("Phụ âm", "Consonants"),
 "ipa_examples": ("Ví dụ", "Examples"),
 "ipa_voiced": ("hữu thanh", "voiced"),
 "ipa_voiceless": ("vô thanh", "voiceless"),
 "ipa_minimal_pairs": ("Cặp âm dễ nhầm", "Minimal pairs"),
 "ipa_minimal_pairs_body": ("Nghe một từ và chọn đúng từ đó, ví dụ ship hay sheep.", "Hear one word and pick it, e.g. ship or sheep."),
 "pairs_prompt": ("Bạn nghe thấy từ nào?", "Which word did you hear?"),
 "pairs_tap_to_compare": ("Chạm vào từng từ để nghe và so sánh.", "Tap each word to hear and compare."),
 "pairs_done": ("Bạn phân biệt đúng %1$d / %2$d", "You got %1$d of %2$d"),
 "dict_title": ("Từ điển", "Dictionary"),
 "dict_hint": ("Nhập từ tiếng Anh hoặc tiếng Việt", "Type an English or Vietnamese word"),
 "dict_intro": ("Tìm trong các từ của khoá học, hoặc tra đầy đủ trên Cambridge Dictionary.", "Search the course words, or open the full entry on Cambridge Dictionary."),
 "dict_no_local": ("Không có \"%1$s\" trong khoá học. Hãy tra trên Cambridge.", "\"%1$s\" is not in the course. Try Cambridge."),
 "dict_cambridge_vi": ("Cambridge Anh–Việt", "Cambridge English–Vietnamese"),
 "dict_cambridge_en": ("Cambridge Anh–Anh", "Cambridge English"),
 "dict_cambridge_inapp": ("Xem trong app", "View in app"),
 "dict_cambridge_not_found": ("Cambridge không có mục từ này.", "No Cambridge entry found."),
 "dict_cambridge_failed": ("Không tải được từ Cambridge: %1$s", "Could not load from Cambridge: %1$s"),
 "shadow_action": ("Nói theo", "Say it"),
 "shadow_prompt": ("Hãy nói: %1$s", "Say: %1$s"),
 "shadow_result": ("Máy nghe được: \"%1$s\" · khớp %2$d%%", "Heard: \"%1$s\" · %2$d%% match"),
 "shadow_unavailable": ("Thiết bị chưa có dịch vụ nhận dạng giọng nói (cần Google app).", "No speech recognition service on this device (install the Google app)."),
 "settings_title": ("Cài đặt", "Settings"),
 "settings_explain_lang": ("Ngôn ngữ giải thích", "Explanation language"),
 "settings_explain_lang_body": ("Nghĩa của từ, mẹo phát âm và mẫu câu sẽ hiển thị bằng ngôn ngữ này.", "Word meanings, pronunciation tips and patterns are shown in this language."),
 "settings_accent": ("Giọng đọc", "Accent"),
 "accent_us": ("Anh – Mỹ", "American"),
 "accent_uk": ("Anh – Anh", "British"),
 "settings_speech_rate": ("Tốc độ đọc: %1$.1fx", "Speech rate: %1$.1fx"),
 "settings_daily_limit": ("Số lượt ôn tối đa mỗi phiên: %1$d", "Max reviews per session: %1$d"),
 "settings_daily_limit_body": ("Giới hạn để buổi ôn không quá dài.", "Keeps sessions short."),
 "settings_retention": ("Mục tiêu ghi nhớ: %1$d%%", "Target retention: %1$d%%"),
 "settings_retention_body": ("Cao hơn thì nhớ chắc hơn nhưng phải ôn nhiều hơn. 90% là mức cân bằng tốt.", "Higher means more reliable recall but more reviews. 90% is a good balance."),
 "settings_theme": ("Giao diện", "Theme"),
 "theme_system": ("Theo hệ thống", "System"),
 "theme_light": ("Sáng", "Light"),
 "theme_dark": ("Tối", "Dark"),
 "settings_dynamic_color": ("Màu theo hình nền (Android 12+)", "Wallpaper colours (Android 12+)"),
 "settings_methods": ("Phương pháp học trong app", "Learning methods used"),
}

ARRAYS = {
 "methods_vi": [
  "Lặp lại ngắt quãng (FSRS): mỗi từ được hẹn ôn đúng lúc bạn sắp quên, nên ôn ít mà nhớ lâu.",
  "Chủ động nhớ lại: bạn luôn phải tự nhớ ra đáp án thay vì chỉ đọc lại. Bài tập khó dần từ chọn nghĩa, nghe chọn từ đến tự gõ từ.",
  "Học xen kẽ: buổi ôn trộn nhiều chủ đề và đáp án nhiễu cùng chủ đề, buộc bạn phân biệt các từ gần nghĩa và các âm gần nhau.",
  "Nghe – nói nhại (shadowing): nghe câu mẫu rồi nói lại, máy chấm độ khớp để luyện nhịp và độ rõ.",
 ],
 "methods_en": [
  "Spaced repetition (FSRS): each word is scheduled right before you would forget it, so fewer reviews give longer retention.",
  "Retrieval practice: you always recall the answer instead of rereading it. Exercises progress from recognising meaning, to listening, to typing.",
  "Interleaving: reviews mix topics and use same-topic distractors, so you learn to tell similar words and sounds apart.",
  "Shadowing: listen to a model sentence and say it back; speech recognition scores how closely it matches.",
 ],
}

def esc(s: str) -> str:
    return escape(s).replace("'", "\\'").replace('"', '\\"')

def write(path: Path, idx: int):
    out = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Generated by scripts/gen_strings.py. Edit the script, not this file. -->", "<resources>"]
    for k, v in S.items():
        out.append(f'    <string name="{k}">{esc(v[idx])}</string>')
    for name, items in ARRAYS.items():
        out.append(f'    <string-array name="{name}">')
        out += [f"        <item>{esc(i)}</item>" for i in items]
        out.append("    </string-array>")
    out.append("</resources>")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(out) + "\n", encoding="utf-8")

root = Path("app/src/main/res")
write(root / "values" / "strings.xml", 0)
write(root / "values-en" / "strings.xml", 1)
print(len(S), "strings,", len(ARRAYS), "arrays")
