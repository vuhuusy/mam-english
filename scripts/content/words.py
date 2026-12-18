"""Vocabulary for the beginner (A1) course.

Each entry: (text, ipa, pos, meaning_vi, meaning_en, example_en, example_vi)
IPA follows Cambridge Dictionary's American transcription style (/oʊ/, /ɚ/, /ɝː/, /ɑː/, /r/).
"""

TOPICS = {
    # ---- Unit 1: greetings -------------------------------------------------
    "greetings": [
        ("hello", "/heˈloʊ/", "exclam", "xin chào", "a word you say when you meet someone", "Hello, Lan!", "Chào Lan!"),
        ("goodbye", "/ɡʊdˈbaɪ/", "exclam", "tạm biệt", "a word you say when you leave someone", "Goodbye, see you tomorrow.", "Tạm biệt, hẹn gặp lại ngày mai."),
        ("yes", "/jes/", "adv", "vâng, có, đúng", "a word that shows you agree", "Yes, I am a student.", "Vâng, tôi là học sinh."),
        ("no", "/noʊ/", "adv", "không", "a word that shows you do not agree", "No, I am not tired.", "Không, tôi không mệt."),
        ("please", "/pliːz/", "adv", "làm ơn, xin vui lòng", "a polite word you use when you ask for something", "Water, please.", "Cho tôi nước, làm ơn."),
        ("thanks", "/θæŋks/", "exclam", "cảm ơn", "a short way to say thank you", "Thanks for your help.", "Cảm ơn bạn đã giúp."),
    ],
    "introductions": [
        ("name", "/neɪm/", "noun", "tên", "the word that people call you", "My name is Minh.", "Tên tôi là Minh."),
        ("I", "/aɪ/", "pron", "tôi, mình", "the word you use to talk about yourself", "I am from Vietnam.", "Tôi đến từ Việt Nam."),
        ("you", "/juː/", "pron", "bạn, anh, chị", "the person you are talking to", "Are you a teacher?", "Bạn có phải là giáo viên không?"),
        ("friend", "/frend/", "noun", "bạn bè", "a person you know well and like", "Hoa is my friend.", "Hoa là bạn của tôi."),
        ("teacher", "/ˈtiː.tʃɚ/", "noun", "giáo viên", "a person whose job is to teach", "My teacher is very kind.", "Cô giáo của tôi rất tốt bụng."),
        ("student", "/ˈstuː.dənt/", "noun", "học sinh, sinh viên", "a person who is studying at a school or university", "I am a student.", "Tôi là sinh viên."),
    ],
    "polite": [
        ("sorry", "/ˈsɑːr.i/", "exclam", "xin lỗi", "a word you say when you have done something wrong", "Sorry, I am late.", "Xin lỗi, tôi đến muộn."),
        ("welcome", "/ˈwel.kəm/", "exclam", "chào mừng; không có gì", "a word to greet a guest, or to answer thank you", "Welcome to my home!", "Chào mừng đến nhà tôi!"),
        ("morning", "/ˈmɔːr.nɪŋ/", "noun", "buổi sáng", "the part of the day from when the sun rises until 12 o'clock", "Good morning, Mom.", "Chào buổi sáng, mẹ."),
        ("night", "/naɪt/", "noun", "ban đêm, buổi tối", "the time when it is dark and people sleep", "Good night, sleep well.", "Chúc ngủ ngon."),
        ("nice", "/naɪs/", "adj", "tốt, dễ chịu, vui", "pleasant or good", "Nice to meet you.", "Rất vui được gặp bạn."),
        ("meet", "/miːt/", "verb", "gặp", "to see and talk to someone, often for the first time", "I meet my friends on Sunday.", "Tôi gặp bạn bè vào Chủ nhật."),
    ],
    # ---- Unit 2: numbers & time -------------------------------------------
    "numbers1": [
        ("one", "/wʌn/", "number", "một (1)", "the number 1", "I have one brother.", "Tôi có một anh trai."),
        ("two", "/tuː/", "number", "hai (2)", "the number 2", "I have two cats.", "Tôi có hai con mèo."),
        ("three", "/θriː/", "number", "ba (3)", "the number 3", "Three coffees, please.", "Cho ba ly cà phê."),
        ("four", "/fɔːr/", "number", "bốn (4)", "the number 4", "There are four people in my family.", "Gia đình tôi có bốn người."),
        ("five", "/faɪv/", "number", "năm (5)", "the number 5", "I work five days a week.", "Tôi làm việc năm ngày một tuần."),
        ("six", "/sɪks/", "number", "sáu (6)", "the number 6", "I wake up at six.", "Tôi thức dậy lúc sáu giờ."),
    ],
    "numbers2": [
        ("seven", "/ˈsev.ən/", "number", "bảy (7)", "the number 7", "There are seven days in a week.", "Một tuần có bảy ngày."),
        ("eight", "/eɪt/", "number", "tám (8)", "the number 8", "School starts at eight.", "Trường học bắt đầu lúc tám giờ."),
        ("nine", "/naɪn/", "number", "chín (9)", "the number 9", "My son is nine years old.", "Con trai tôi chín tuổi."),
        ("ten", "/ten/", "number", "mười (10)", "the number 10", "I have ten books.", "Tôi có mười quyển sách."),
        ("twenty", "/ˈtwen.ti/", "number", "hai mươi (20)", "the number 20", "I am twenty years old.", "Tôi hai mươi tuổi."),
        ("hundred", "/ˈhʌn.drəd/", "number", "trăm (100)", "the number 100", "It is one hundred thousand dong.", "Nó giá một trăm nghìn đồng."),
    ],
    "time": [
        ("day", "/deɪ/", "noun", "ngày", "a period of 24 hours", "Have a nice day!", "Chúc một ngày tốt lành!"),
        ("week", "/wiːk/", "noun", "tuần", "a period of seven days", "I study English every week.", "Tôi học tiếng Anh mỗi tuần."),
        ("today", "/təˈdeɪ/", "adv", "hôm nay", "on this day", "Today is Monday.", "Hôm nay là thứ Hai."),
        ("tomorrow", "/təˈmɑːr.oʊ/", "adv", "ngày mai", "on the day after today", "See you tomorrow.", "Hẹn gặp bạn ngày mai."),
        ("time", "/taɪm/", "noun", "thời gian; giờ", "what you measure in hours and minutes", "What time is it?", "Bây giờ là mấy giờ?"),
        ("hour", "/aʊr/", "noun", "giờ, tiếng đồng hồ", "a period of 60 minutes", "I sleep eight hours a night.", "Tôi ngủ tám tiếng mỗi đêm."),
    ],
    # ---- Unit 3: family & people ------------------------------------------
    "family1": [
        ("family", "/ˈfæm.əl.i/", "noun", "gia đình", "a group of people who are related, such as parents and children", "I love my family.", "Tôi yêu gia đình mình."),
        ("mother", "/ˈmʌð.ɚ/", "noun", "mẹ", "your female parent", "My mother is a nurse.", "Mẹ tôi là y tá."),
        ("father", "/ˈfɑː.ðɚ/", "noun", "bố, cha", "your male parent", "My father works in an office.", "Bố tôi làm việc ở văn phòng."),
        ("brother", "/ˈbrʌð.ɚ/", "noun", "anh trai, em trai", "a boy or man with the same parents as you", "My brother is ten.", "Em trai tôi mười tuổi."),
        ("sister", "/ˈsɪs.tɚ/", "noun", "chị gái, em gái", "a girl or woman with the same parents as you", "This is my sister, Mai.", "Đây là em gái tôi, Mai."),
        ("baby", "/ˈbeɪ.bi/", "noun", "em bé", "a very young child", "The baby is sleeping.", "Em bé đang ngủ."),
    ],
    "family2": [
        ("son", "/sʌn/", "noun", "con trai", "your male child", "Their son is a doctor.", "Con trai họ là bác sĩ."),
        ("daughter", "/ˈdɑː.tɚ/", "noun", "con gái", "your female child", "I have one daughter.", "Tôi có một con gái."),
        ("husband", "/ˈhʌz.bənd/", "noun", "chồng", "the man a woman is married to", "Her husband cooks very well.", "Chồng cô ấy nấu ăn rất ngon."),
        ("wife", "/waɪf/", "noun", "vợ", "the woman a man is married to", "This is my wife, Lan.", "Đây là vợ tôi, Lan."),
        ("grandmother", "/ˈɡræn.mʌð.ɚ/", "noun", "bà", "the mother of your mother or father", "My grandmother lives with us.", "Bà tôi sống cùng chúng tôi."),
        ("grandfather", "/ˈɡræn.fɑː.ðɚ/", "noun", "ông", "the father of your mother or father", "My grandfather is eighty.", "Ông tôi tám mươi tuổi."),
    ],
    "describe": [
        ("old", "/oʊld/", "adj", "già; cũ", "having lived or existed for a long time", "My grandfather is old.", "Ông tôi đã già."),
        ("young", "/jʌŋ/", "adj", "trẻ", "having lived for a short time", "My teacher is young.", "Thầy giáo tôi còn trẻ."),
        ("tall", "/tɑːl/", "adj", "cao", "higher than most people or things", "My brother is very tall.", "Anh tôi rất cao."),
        ("short", "/ʃɔːrt/", "adj", "thấp; ngắn", "not tall; not long", "My sister is short.", "Em gái tôi thấp."),
        ("happy", "/ˈhæp.i/", "adj", "vui, hạnh phúc", "feeling good and pleased", "I am happy today.", "Hôm nay tôi vui."),
        ("kind", "/kaɪnd/", "adj", "tốt bụng", "nice and wanting to help other people", "She is kind to everyone.", "Cô ấy tốt bụng với mọi người."),
    ],
    # ---- Unit 4: food & drink ---------------------------------------------
    "food": [
        ("rice", "/raɪs/", "noun", "cơm, gạo", "small white or brown grains that you cook and eat", "I eat rice every day.", "Tôi ăn cơm mỗi ngày."),
        ("bread", "/bred/", "noun", "bánh mì", "a food made from flour and water, then baked", "I have bread for breakfast.", "Tôi ăn bánh mì vào bữa sáng."),
        ("egg", "/eɡ/", "noun", "trứng", "an oval thing that a chicken lays and people eat", "I want two eggs.", "Tôi muốn hai quả trứng."),
        ("chicken", "/ˈtʃɪk.ɪn/", "noun", "gà, thịt gà", "a bird kept on farms, or its meat", "I like chicken soup.", "Tôi thích súp gà."),
        ("fish", "/fɪʃ/", "noun", "cá", "an animal that lives in water, or its meat", "We eat fish on Friday.", "Chúng tôi ăn cá vào thứ Sáu."),
        ("noodles", "/ˈnuː.dəlz/", "noun", "mì, bún, phở (sợi)", "long thin strips of food made from flour or rice", "I eat noodles for breakfast.", "Tôi ăn mì vào bữa sáng."),
    ],
    "drinks": [
        ("water", "/ˈwɑː.tɚ/", "noun", "nước", "the clear liquid that falls as rain and that we drink", "Can I have some water?", "Cho tôi xin ít nước được không?"),
        ("coffee", "/ˈkɑː.fi/", "noun", "cà phê", "a hot drink made from roasted coffee beans", "I drink coffee every morning.", "Tôi uống cà phê mỗi sáng."),
        ("tea", "/tiː/", "noun", "trà", "a drink made by pouring hot water on dried leaves", "Green tea, please.", "Cho tôi trà xanh."),
        ("milk", "/mɪlk/", "noun", "sữa", "the white liquid from cows that people drink", "Children need milk.", "Trẻ em cần sữa."),
        ("juice", "/dʒuːs/", "noun", "nước ép", "the liquid that comes from fruit", "I want orange juice.", "Tôi muốn nước cam."),
        ("drink", "/drɪŋk/", "verb", "uống", "to take liquid into your mouth and swallow it", "What do you want to drink?", "Bạn muốn uống gì?"),
    ],
    "fruit": [
        ("apple", "/ˈæp.əl/", "noun", "quả táo", "a round fruit with red or green skin", "An apple a day is good for you.", "Mỗi ngày một quả táo rất tốt cho bạn."),
        ("banana", "/bəˈnæn.ə/", "noun", "quả chuối", "a long curved fruit with yellow skin", "Monkeys like bananas.", "Khỉ thích chuối."),
        ("orange", "/ˈɔːr.ɪndʒ/", "noun", "quả cam; màu cam", "a round sweet fruit with a thick orange skin", "This orange is sweet.", "Quả cam này ngọt."),
        ("mango", "/ˈmæŋ.ɡoʊ/", "noun", "quả xoài", "a tropical fruit with yellow flesh and a large seed", "Vietnamese mangoes are delicious.", "Xoài Việt Nam rất ngon."),
        ("sweet", "/swiːt/", "adj", "ngọt", "tasting of sugar", "The cake is very sweet.", "Cái bánh rất ngọt."),
        ("delicious", "/dɪˈlɪʃ.əs/", "adj", "ngon", "having a very good taste", "This soup is delicious!", "Món súp này ngon quá!"),
    ],
    # ---- Unit 5: daily life -----------------------------------------------
    "routine": [
        ("sleep", "/sliːp/", "verb", "ngủ", "to rest with your eyes closed", "I sleep at eleven.", "Tôi ngủ lúc mười một giờ."),
        ("eat", "/iːt/", "verb", "ăn", "to put food in your mouth and swallow it", "We eat dinner at seven.", "Chúng tôi ăn tối lúc bảy giờ."),
        ("go", "/ɡoʊ/", "verb", "đi", "to move from one place to another", "I go to school by bike.", "Tôi đi học bằng xe đạp."),
        ("work", "/wɝːk/", "verb", "làm việc", "to do a job, usually for money", "My father works in a bank.", "Bố tôi làm việc ở ngân hàng."),
        ("study", "/ˈstʌd.i/", "verb", "học", "to spend time learning about a subject", "I study English at night.", "Tôi học tiếng Anh vào buổi tối."),
        ("play", "/pleɪ/", "verb", "chơi", "to do something for fun, such as a game or sport", "The children play in the park.", "Bọn trẻ chơi trong công viên."),
    ],
    "skills": [
        ("read", "/riːd/", "verb", "đọc", "to look at words and understand them", "I read a book every week.", "Tôi đọc một quyển sách mỗi tuần."),
        ("write", "/raɪt/", "verb", "viết", "to make letters or words with a pen or keyboard", "Please write your name here.", "Vui lòng viết tên bạn vào đây."),
        ("listen", "/ˈlɪs.ən/", "verb", "nghe, lắng nghe", "to give attention to a sound", "I listen to music on the bus.", "Tôi nghe nhạc trên xe buýt."),
        ("speak", "/spiːk/", "verb", "nói", "to say words; to use a language", "Do you speak English?", "Bạn có nói tiếng Anh không?"),
        ("watch", "/wɑːtʃ/", "verb", "xem, theo dõi", "to look at something for some time", "We watch TV after dinner.", "Chúng tôi xem TV sau bữa tối."),
        ("cook", "/kʊk/", "verb", "nấu ăn", "to make food ready to eat by heating it", "My mother cooks pho on Sunday.", "Mẹ tôi nấu phở vào Chủ nhật."),
    ],
    "verbs_common": [
        ("like", "/laɪk/", "verb", "thích", "to enjoy something or think it is nice", "I like green tea.", "Tôi thích trà xanh."),
        ("want", "/wɑːnt/", "verb", "muốn", "to wish to have or do something", "I want a new phone.", "Tôi muốn một chiếc điện thoại mới."),
        ("have", "/hæv/", "verb", "có", "to own something", "I have a small house.", "Tôi có một ngôi nhà nhỏ."),
        ("need", "/niːd/", "verb", "cần", "to require something because it is necessary", "I need some help.", "Tôi cần giúp đỡ một chút."),
        ("love", "/lʌv/", "verb", "yêu, rất thích", "to like someone or something very much", "I love my children.", "Tôi yêu các con của mình."),
        ("know", "/noʊ/", "verb", "biết", "to have information in your mind", "I know his name.", "Tôi biết tên anh ấy."),
    ],
    # ---- Unit 6: places & getting around ----------------------------------
    "places": [
        ("home", "/hoʊm/", "noun", "nhà (nơi mình sống)", "the place where you live", "I go home at six.", "Tôi về nhà lúc sáu giờ."),
        ("school", "/skuːl/", "noun", "trường học", "a place where children go to learn", "My school is near my house.", "Trường tôi ở gần nhà."),
        ("office", "/ˈɑː.fɪs/", "noun", "văn phòng", "a room or building where people work at desks", "Her office is on the fifth floor.", "Văn phòng cô ấy ở tầng năm."),
        ("market", "/ˈmɑːr.kɪt/", "noun", "chợ", "a place where people buy and sell food and other things", "I buy fruit at the market.", "Tôi mua trái cây ở chợ."),
        ("hospital", "/ˈhɑː.spɪ.təl/", "noun", "bệnh viện", "a place where sick people are cared for", "The hospital is on the left.", "Bệnh viện ở bên trái."),
        ("park", "/pɑːrk/", "noun", "công viên", "a large public garden", "We walk in the park.", "Chúng tôi đi dạo trong công viên."),
    ],
    "transport": [
        ("car", "/kɑːr/", "noun", "xe hơi, ô tô", "a road vehicle with four wheels and an engine", "My uncle has a red car.", "Chú tôi có một chiếc ô tô màu đỏ."),
        ("bus", "/bʌs/", "noun", "xe buýt", "a large vehicle that carries many passengers", "I go to work by bus.", "Tôi đi làm bằng xe buýt."),
        ("bike", "/baɪk/", "noun", "xe đạp", "a bicycle", "She rides her bike to school.", "Cô ấy đạp xe đến trường."),
        ("motorbike", "/ˈmoʊ.tɚ.baɪk/", "noun", "xe máy", "a two-wheeled vehicle with an engine", "Many people in Vietnam ride motorbikes.", "Nhiều người ở Việt Nam đi xe máy."),
        ("train", "/treɪn/", "noun", "tàu hoả", "a vehicle that runs on a railway", "The train to Hue is slow.", "Tàu đi Huế chạy chậm."),
        ("walk", "/wɑːk/", "verb", "đi bộ", "to move on foot", "I walk to the market.", "Tôi đi bộ ra chợ."),
    ],
    "directions": [
        ("left", "/left/", "adv", "bên trái, sang trái", "on or towards the side where your heart is", "Turn left here.", "Rẽ trái ở đây."),
        ("right", "/raɪt/", "adv", "bên phải, sang phải", "on or towards the side opposite to left", "Turn right at the bank.", "Rẽ phải ở chỗ ngân hàng."),
        ("near", "/nɪr/", "adj", "gần", "not far away", "Is the park near here?", "Công viên có gần đây không?"),
        ("far", "/fɑːr/", "adj", "xa", "a long distance away", "My office is far from my home.", "Văn phòng tôi ở xa nhà."),
        ("here", "/hɪr/", "adv", "ở đây", "in this place", "Please sit here.", "Mời bạn ngồi đây."),
        ("there", "/ðer/", "adv", "ở đó", "in that place", "The toilet is over there.", "Nhà vệ sinh ở đằng kia."),
    ],
}
