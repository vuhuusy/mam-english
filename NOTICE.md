# Mầm English — license and third-party notices

Mầm English
Copyright (C) 2026 vuhuusy and Mầm English contributors

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version (SPDX: `GPL-3.0-or-later`). See [LICENSE](LICENSE).

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.

Source code: https://github.com/vuhuusy/mam-english

## Why GPL-3.0-or-later

The app bundles and distributes data derived from:
- Hồ Ngọc Đức's Free Vietnamese Dictionary Project, licensed GPL version 2 **or any later version**;
- Wiktionary and the Octanove Vocabulary Profile, licensed CC BY-SA 4.0, which Creative Commons
  declared one-way compatible with GPLv3 (2015-10-08).

GPLv3 is the license under which both can be combined, so the code, the generated course data
(`app/src/main/assets/vocab/vocab.db`) and the dictionary packs are distributed under GPL-3.0-or-later.

## Data sources

| Source | Used for | License / terms |
|---|---|---|
| [Hồ Ngọc Đức — Free Vietnamese Dictionary Project](https://www.informatik.uni-leipzig.de/~duc/Dict/) (via the SQLite conversion in [meokisama/EVDictionaryGUI](https://github.com/meokisama/EVDictionaryGUI)) | English–Vietnamese meanings, idioms, phrasal verbs, bilingual examples | GPL-2.0-or-later |
| [Wiktionary](https://en.wiktionary.org) via [kaikki.org / wiktextract](https://kaikki.org) | English definitions, IPA, examples, Vietnamese translations, proverbs, idioms | CC BY-SA 4.0 / GFDL |
| [Open English WordNet](https://en-word.net) | synonyms, antonyms, topic and field classification | CC BY 4.0 |
| CEFR-J Wordlist 1.5, compiled by Yukio Tono, Tokyo University of Foreign Studies (via [openlanguageprofiles/olp-en-cefrj](https://github.com/openlanguageprofiles/olp-en-cefrj)) | CEFR levels A1–B2, topic categories | free for research and commercial use with citation |
| Octanove Vocabulary Profile C1/C2 1.0, Octanove Labs | CEFR levels C1–C2 | CC BY-SA 4.0 |
| [NGSL 1.2 / NAWL 1.2](https://www.newgeneralservicelist.com) (Browne, C., Culligan, B. 2013) | core / academic word tags | CC BY-SA 4.0 |
| [Tatoeba](https://tatoeba.org) | English–Vietnamese example sentences | CC BY 2.0 FR |
| [wordfreq](https://github.com/rspeer/wordfreq) (Robyn Speer) | frequency ranking | CC BY-SA 4.0 (data) |

The course lessons in `scripts/content/` and the IPA tips were written for this project. The background music and sound effects in `app/src/main/res/raw/` are original works synthesised by `scripts/audio/make_audio.py` (no third-party samples).

## Libraries

Kotlin, kotlinx.coroutines, kotlinx.serialization, AndroidX (Jetpack Compose, Room, Navigation,
DataStore, Browser, SplashScreen) and OkHttp are licensed under the Apache License 2.0, which is
compatible with GPLv3.

## Fonts

Headings use [Be Vietnam Pro](https://github.com/bettergui/BeVietnamPro) (Medium, SemiBold, Bold),
© 2021 The Be Vietnam Pro Project Authors, licensed under the SIL Open Font License 1.1
(see [third_party/fonts/BeVietnamPro-OFL.txt](third_party/fonts/BeVietnamPro-OFL.txt)). The copies in
`app/src/main/res/font/` are subset to Latin and Vietnamese characters.
