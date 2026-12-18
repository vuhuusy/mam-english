"""Course structure: units -> lessons (one vocabulary topic each) + a sentence pattern per lesson."""

def B(vi, en):
    return {"vi": vi, "en": en}

def P(structure, vi, en, examples):
    return {"structure": structure, "explanation": B(vi, en), "examples": [{"en": e, "vi": v} for e, v in examples]}

UNITS = [
    {
        "id": "u1", "emoji": "👋",
        "title": B("Chào hỏi & làm quen", "Greetings & introductions"),
        "description": B("Chào, cảm ơn, giới thiệu tên và nghề nghiệp.", "Say hello, thank people, introduce yourself."),
        "lessons": [
            ("u1l1", "greetings", B("Xin chào!", "Hello!"), P(
                "Hello, I'm ___.",
                "Dùng để chào và nói tên mình. I'm là dạng rút gọn của I am (tôi là). Người bản xứ gần như luôn nói I'm.",
                "Use this to greet someone and say your name. I'm is the short form of I am; native speakers almost always use it.",
                [("Hello, I'm Lan.", "Xin chào, tôi là Lan."), ("Hi, I'm Nam. Thanks!", "Chào, mình là Nam. Cảm ơn nhé!")])),
            ("u1l2", "introductions", B("Giới thiệu bản thân", "About me"), P(
                "My name is ___. I am a ___.",
                "My name is + tên. I am a + nghề nghiệp. Chú ý: trước nghề nghiệp số ít phải có a (hoặc an nếu từ bắt đầu bằng nguyên âm a, e, i, o, u).",
                "My name is + name. I am a + job. A singular job needs a (or an before a vowel sound).",
                [("My name is Minh. I am a student.", "Tên tôi là Minh. Tôi là sinh viên."), ("You are my friend.", "Bạn là bạn của tôi.")])),
            ("u1l3", "polite", B("Lịch sự", "Being polite"), P(
                "Nice to meet you.",
                "Câu nói khi gặp ai lần đầu. Đáp lại: Nice to meet you too. Buổi sáng chào Good morning; khi đi ngủ nói Good night (không dùng để chào khi gặp).",
                "Say this when you meet someone for the first time. Reply: Nice to meet you too. Good night is for leaving or going to bed, not for greeting.",
                [("Nice to meet you, Hoa.", "Rất vui được gặp bạn, Hoa."), ("Good morning! Welcome!", "Chào buổi sáng! Chào mừng bạn!")])),
        ],
    },
    {
        "id": "u2", "emoji": "🔢",
        "title": B("Số đếm & thời gian", "Numbers & time"),
        "description": B("Đếm số, nói tuổi, hỏi giờ.", "Count, say your age, ask the time."),
        "lessons": [
            ("u2l1", "numbers1", B("Số 1 – 6", "Numbers 1–6"), P(
                "I have ___ ___s.",
                "Số + danh từ. Từ hai trở lên, danh từ thêm -s: one cat, two cats. Nhớ phát âm rõ âm -s ở cuối.",
                "Number + noun. From two upwards, add -s to the noun: one cat, two cats. Say the final -s clearly.",
                [("I have two brothers.", "Tôi có hai anh trai."), ("I have one sister.", "Tôi có một chị gái.")])),
            ("u2l2", "numbers2", B("Số 7 – 100", "Numbers 7–100"), P(
                "I am ___ years old.",
                "Nói tuổi dùng động từ be (am/is/are), không dùng have: I am twenty years old, không nói I have twenty years.",
                "Use be (am/is/are) for age, not have: I am twenty years old.",
                [("I am twenty years old.", "Tôi hai mươi tuổi."), ("My son is nine.", "Con trai tôi chín tuổi.")])),
            ("u2l3", "time", B("Thời gian", "Time"), P(
                "What time is it? It's ___ o'clock.",
                "Hỏi giờ: What time is it? Trả lời: It's + số + o'clock (giờ đúng). It's = It is.",
                "Ask: What time is it? Answer: It's + number + o'clock for the full hour. It's = It is.",
                [("What time is it? It's eight o'clock.", "Mấy giờ rồi? Tám giờ."), ("See you tomorrow.", "Hẹn gặp ngày mai.")])),
        ],
    },
    {
        "id": "u3", "emoji": "👨‍👩‍👧",
        "title": B("Gia đình & con người", "Family & people"),
        "description": B("Giới thiệu người thân và miêu tả họ.", "Introduce your family and describe people."),
        "lessons": [
            ("u3l1", "family1", B("Gia đình tôi", "My family"), P(
                "This is my ___.",
                "Dùng để giới thiệu một người đang ở gần. my = của tôi, đứng trước danh từ: my mother, my brother.",
                "Use this to introduce someone near you. my comes before the noun: my mother, my brother.",
                [("This is my mother.", "Đây là mẹ tôi."), ("This is my baby sister.", "Đây là em gái nhỏ của tôi.")])),
            ("u3l2", "family2", B("Họ hàng", "Relatives"), P(
                "He is my ___. / She is my ___.",
                "He dùng cho nam, she dùng cho nữ. Tiếng Anh luôn phân biệt he/she, khác với tiếng Việt có thể dùng chung một từ.",
                "He is for a man or boy, she for a woman or girl. English always marks this difference.",
                [("He is my husband.", "Anh ấy là chồng tôi."), ("She is my grandmother.", "Bà ấy là bà của tôi.")])),
            ("u3l3", "describe", B("Miêu tả người", "Describing people"), P(
                "She is very ___.",
                "Be + tính từ để miêu tả. very (rất) đứng trước tính từ. Tính từ không thay đổi theo số nhiều: They are tall.",
                "Be + adjective to describe. very goes before the adjective. Adjectives never take -s: They are tall.",
                [("My grandfather is very old.", "Ông tôi rất già."), ("She is kind and happy.", "Cô ấy tốt bụng và vui vẻ.")])),
        ],
    },
    {
        "id": "u4", "emoji": "🍜",
        "title": B("Đồ ăn & đồ uống", "Food & drink"),
        "description": B("Nói món mình thích, gọi đồ uống.", "Say what you like and order drinks."),
        "lessons": [
            ("u4l1", "food", B("Món ăn", "Food"), P(
                "I like ___.",
                "like + danh từ để nói sở thích. Với đồ đếm được nói chung, dùng số nhiều: I like eggs. Với đồ không đếm được giữ nguyên: I like rice.",
                "like + noun for preferences. Use the plural for countable things in general (I like eggs) but not for uncountable ones (I like rice).",
                [("I like chicken.", "Tôi thích thịt gà."), ("I don't like fish.", "Tôi không thích cá.")])),
            ("u4l2", "drinks", B("Đồ uống", "Drinks"), P(
                "Can I have a ___, please?",
                "Cách gọi món lịch sự ở quán. Thêm please ở cuối cho lịch sự. Với nước lọc thường nói some water.",
                "A polite way to order. Add please at the end. For water, say some water.",
                [("Can I have a coffee, please?", "Cho tôi một ly cà phê nhé?"), ("Can I have some water, please?", "Cho tôi xin ít nước nhé?")])),
            ("u4l3", "fruit", B("Trái cây", "Fruit"), P(
                "This ___ is ___.",
                "This = cái này (ở gần). Câu miêu tả: This + danh từ + is + tính từ. Trước từ bắt đầu bằng nguyên âm dùng an: an apple, an orange.",
                "This = the one near me. This + noun + is + adjective. Use an before a vowel sound: an apple, an orange.",
                [("This mango is sweet.", "Quả xoài này ngọt."), ("This apple is delicious.", "Quả táo này ngon.")])),
        ],
    },
    {
        "id": "u5", "emoji": "⏰",
        "title": B("Sinh hoạt hằng ngày", "Daily life"),
        "description": B("Kể về thói quen và việc mình làm được.", "Talk about routines and abilities."),
        "lessons": [
            ("u5l1", "routine", B("Một ngày của tôi", "My day"), P(
                "I ___ every day.",
                "Thì hiện tại đơn cho thói quen. Với he/she/it, động từ thêm -s: I work, she works.",
                "Present simple for habits. Add -s after he/she/it: I work, she works.",
                [("I study every day.", "Tôi học mỗi ngày."), ("She works every day.", "Cô ấy làm việc mỗi ngày.")])),
            ("u5l2", "skills", B("Kỹ năng", "Skills"), P(
                "I can ___.",
                "can + động từ nguyên mẫu để nói khả năng. Không thêm -s và không dùng to: She can cook (không nói she cans / can to cook).",
                "can + base verb for ability. No -s and no to: She can cook.",
                [("I can speak English.", "Tôi có thể nói tiếng Anh."), ("Can you cook?", "Bạn có biết nấu ăn không?")])),
            ("u5l3", "verbs_common", B("Động từ thông dụng", "Everyday verbs"), P(
                "I want to ___.",
                "want to + động từ: muốn làm gì. want + danh từ: muốn có cái gì (I want coffee).",
                "want to + verb: wish to do something. want + noun: wish to have something (I want coffee).",
                [("I want to learn English.", "Tôi muốn học tiếng Anh."), ("I need to go home.", "Tôi cần về nhà.")])),
        ],
    },
    {
        "id": "u6", "emoji": "🏙️",
        "title": B("Nơi chốn & đi lại", "Places & getting around"),
        "description": B("Nói mình đi đâu, đi bằng gì, hỏi đường.", "Say where you go, how, and ask the way."),
        "lessons": [
            ("u6l1", "places", B("Nơi chốn", "Places"), P(
                "I go to ___.",
                "go to + nơi chốn. Ngoại lệ: go home (không có to). Với trường, chợ thường nói go to school, go to the market.",
                "go to + place. Exception: go home (no to). Say go to school, go to the market.",
                [("I go to school.", "Tôi đi học."), ("I go home at six.", "Tôi về nhà lúc sáu giờ.")])),
            ("u6l2", "transport", B("Phương tiện", "Transport"), P(
                "I go to work by ___.",
                "by + phương tiện (không có a/the): by bus, by car. Riêng đi bộ nói on foot hoặc I walk.",
                "by + transport, no article: by bus, by car. For walking say on foot or I walk.",
                [("I go to work by motorbike.", "Tôi đi làm bằng xe máy."), ("I walk to school.", "Tôi đi bộ đến trường.")])),
            ("u6l3", "directions", B("Hỏi đường", "Directions"), P(
                "Where is the ___? It's on the ___.",
                "Hỏi vị trí: Where is + the + nơi chốn? Trả lời: It's on the left/right, It's near here, It's over there.",
                "Ask: Where is the + place? Answer: It's on the left/right, near here, over there.",
                [("Where is the hospital? It's on the left.", "Bệnh viện ở đâu? Ở bên trái."), ("Is it far? No, it's near here.", "Có xa không? Không, gần đây thôi.")])),
        ],
    },
]
