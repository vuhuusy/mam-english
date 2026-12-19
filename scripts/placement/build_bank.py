"""Builds app/src/main/assets/placement/bank.json: the authored part of the level test.

Grammar items carry a topic, so wrong answers point at concrete gaps. Reading items are short
texts with one question; listening items are sentences read aloud by TTS, with distractors that
differ in sound or form (tense, a word, an ending), so they test what was heard, not guessed.
Vocabulary items are generated in the app from the graded word list.

    python3 scripts/placement/build_bank.py          # writes the asset
    python3 scripts/placement/build_bank.py --check  # CI: asset is up to date
"""
import json
import sys
from pathlib import Path

OUT = Path("app/src/main/assets/placement/bank.json")

# (level, topic, prompt with ___, options (first is correct))
GRAMMAR = [
    # A1
    ("A1", "be", "She ___ a teacher.", ["is", "are", "am", "be"]),
    ("A1", "present_simple", "I ___ coffee every morning.", ["drink", "drinks", "drinking", "am drink"]),
    ("A1", "there_is", "There ___ two cats in the garden.", ["are", "is", "be", "am"]),
    ("A1", "questions", "___ you like pizza?", ["Do", "Does", "Are", "Is"]),
    ("A1", "present_simple", "My brother ___ in Hanoi.", ["lives", "live", "living", "is live"]),
    ("A1", "possessives", "This is ___ book.", ["my", "me", "I", "mine"]),
    ("A1", "present_continuous", "We ___ watching TV now.", ["are", "is", "am", "be"]),
    ("A1", "present_simple", "He doesn't ___ meat.", ["eat", "eats", "eating", "ate"]),
    ("A1", "articles", "I have ___ apple.", ["an", "a", "the", "some"]),
    ("A1", "prepositions", "The keys are ___ the table.", ["on", "at", "of", "to"]),
    ("A1", "modals", "Can you ___ me?", ["help", "helps", "helping", "to help"]),
    ("A1", "be", "How old ___ your sister?", ["is", "are", "does", "has"]),
    # A2
    ("A2", "past_simple", "Yesterday I ___ to the market.", ["went", "go", "goes", "have gone"]),
    ("A2", "comparatives", "She is ___ than her sister.", ["taller", "more tall", "tallest", "the tallest"]),
    ("A2", "present_perfect", "I have lived here ___ 2019.", ["since", "for", "from", "during"]),
    ("A2", "past_continuous", "We ___ dinner when the phone rang.", ["were having", "had have", "have", "are having"]),
    ("A2", "modals", "You ___ wear a helmet. It's the law.", ["must", "can", "might", "would"]),
    ("A2", "future", "I'm going ___ visit my grandparents next week.", ["to", "for", "at", "will"]),
    ("A2", "quantifiers", "How ___ water do you drink a day?", ["much", "many", "long", "often"]),
    ("A2", "present_perfect", "Have you ever ___ sushi?", ["eaten", "ate", "eat", "eating"]),
    ("A2", "quantifiers", "There isn't ___ milk in the fridge.", ["any", "some", "many", "a"]),
    ("A2", "present_perfect", "I ___ my keys. I can't find them anywhere.", ["have lost", "lost have", "losing", "have lose"]),
    ("A2", "comparatives", "This is the ___ film I have ever seen.", ["best", "better", "most good", "goodest"]),
    ("A2", "prepositions", "We arrived ___ the airport at six.", ["at", "in", "to", "on"]),
    # B1
    ("B1", "first_conditional", "If it rains tomorrow, we ___ at home.", ["will stay", "would stay", "stayed", "stay will"]),
    ("B1", "passive", "The bridge ___ in 1990.", ["was built", "built", "has built", "is building"]),
    ("B1", "reported_speech", "She asked me where I ___.", ["lived", "do live", "live", "did live"]),
    ("B1", "gerund_infinitive", "I'm not used to ___ up so early.", ["getting", "get", "got", "have got"]),
    ("B1", "relative_clauses", "This is the man ___ car was stolen.", ["whose", "who", "which", "who's"]),
    ("B1", "past_perfect", "By the time we arrived, the film ___.", ["had already started", "already starts", "has already started", "was already start"]),
    ("B1", "modals", "You'd better ___ a jacket; it's cold.", ["take", "to take", "taking", "took"]),
    ("B1", "wishes", "I wish I ___ more time to travel.", ["had", "have", "will have", "would had"]),
    ("B1", "second_conditional", "If I ___ you, I would apologise.", ["were", "am", "will be", "have been"]),
    ("B1", "present_perfect", "She has been working here ___ three years.", ["for", "since", "during", "from"]),
    ("B1", "gerund_infinitive", "I'm looking forward to ___ you.", ["seeing", "see", "saw", "have seen"]),
    ("B1", "modals", "He ___ have left already; his coat is gone.", ["must", "can't", "should", "would"]),
    # B2
    ("B2", "third_conditional", "If I had known about the traffic, I ___ earlier.", ["would have left", "would leave", "had left", "will have left"]),
    ("B2", "inversion", "Hardly ___ the door when the phone rang.", ["had I closed", "I had closed", "did I closed", "I closed"]),
    ("B2", "gerund_infinitive", "She denied ___ the money.", ["taking", "to take", "take", "to have take"]),
    ("B2", "passive", "The report needs ___ before Friday.", ["to be finished", "finishing to", "be finished", "to finish being"]),
    ("B2", "wishes", "It's high time we ___ a decision.", ["made", "make", "will make", "have made"]),
    ("B2", "inversion", "Not only ___ late, but he also forgot the tickets.", ["was he", "he was", "he is", "did he be"]),
    ("B2", "wishes", "I'd rather you ___ smoke in here.", ["didn't", "don't", "won't", "not"]),
    ("B2", "comparatives", "The more you practise, ___ you become.", ["the better", "the best", "better", "more better"]),
    ("B2", "future", "By next June, she ___ her degree.", ["will have finished", "will finish", "finishes", "has finished"]),
    ("B2", "prepositions", "He apologised ___ being late.", ["for", "of", "about", "to"]),
    ("B2", "participle_clauses", "The man ___ to the manager is my uncle.", ["talking", "talked", "who talking", "is talking"]),
    ("B2", "reported_speech", "He asked me whether I ___ the report yet.", ["had finished", "finish", "will finish", "finishing"]),
    # C1
    ("C1", "mixed_conditionals", "___ the weather been better, we would have gone hiking.", ["Had", "If", "Should", "Were"]),
    ("C1", "inversion", "Little ___ that his life was about to change.", ["did he know", "he knew", "he did know", "knew he"]),
    ("C1", "relative_clauses", "The proposal was rejected, ___ came as no surprise.", ["which", "that", "what", "it"]),
    ("C1", "passive", "She is said ___ a fortune on the project.", ["to have spent", "to spend", "having spent", "that she spent"]),
    ("C1", "mixed_conditionals", "Were the government ___ taxes, there would be protests.", ["to raise", "raising", "raised", "raise"]),
    ("C1", "inversion", "Under no circumstances ___ to leave the building.", ["are you allowed", "you are allowed", "allowed you are", "you allowed"]),
    ("C1", "cleft_sentences", "It was not until the 1990s ___ the internet became widely used.", ["that", "when", "which", "then"]),
    ("C1", "inversion", "Such ___ the demand that tickets sold out in minutes.", ["was", "were", "had", "did"]),
    ("C1", "linking", "___ having studied for weeks, she still failed the exam.", ["Despite", "Although", "However", "Even"]),
    ("C1", "mixed_conditionals", "If he had taken the job, he ___ rich now.", ["would be", "would have been", "will be", "had been"]),
    ("C1", "subjunctive", "The committee insisted that he ___ immediately.", ["resign", "resigns", "will resign", "resigning"]),
    ("C1", "cleft_sentences", "What I need ___ a long holiday.", ["is", "are", "be", "being"]),
]

# (level, text, question, options (first is correct))
READING = [
    ("A1", "Hi, I'm Lan. I live in Da Nang with my parents. I have a cat. Its name is Mo.",
     "Who does Lan live with?", ["Her parents", "Her cat only", "Her friends", "Nobody"]),
    ("A1", "The shop opens at 8 a.m. and closes at 6 p.m. It is closed on Sundays.",
     "When is the shop closed all day?", ["On Sundays", "On Saturdays", "At 8 a.m.", "On Mondays"]),
    ("A1", "Tom gets up at seven. He has bread and milk for breakfast. Then he goes to school by bus.",
     "How does Tom go to school?", ["By bus", "By bike", "On foot", "By car"]),
    ("A1", "PLEASE DO NOT TOUCH THE PAINTINGS.",
     "Where would you probably see this sign?", ["In a museum", "In a kitchen", "On a bus", "In a swimming pool"]),
    ("A2", "Dear Mai, I'm sorry I can't come to your party on Saturday. My grandmother is ill, so I'm visiting her in Hue. Let's meet next week! – Hoa",
     "Why can't Hoa go to the party?", ["She is visiting her sick grandmother", "She is ill", "She has to work", "She doesn't like parties"]),
    ("A2", "The 9:15 train to Hanoi is delayed by 40 minutes because of bad weather.",
     "What time will the train probably leave?", ["At 9:55", "At 9:15", "At 8:35", "At 10:15"]),
    ("A2", "Minh used to play football every day, but since he started university, he only plays at weekends.",
     "How often does Minh play football now?", ["Only at weekends", "Every day", "Never", "Twice a day"]),
    ("A2", "Our hotel has free Wi-Fi in all rooms. Breakfast is included, but parking costs $10 per night.",
     "What do guests have to pay extra for?", ["Parking", "Breakfast", "Wi-Fi", "Nothing"]),
    ("B1", "Although the new library is further from the city centre, it has become more popular than the old one, mainly because it stays open until midnight.",
     "Why is the new library popular?", ["It closes late", "It is in the city centre", "It is older", "It has more books"]),
    ("B1", "Customers who return items within 30 days get a full refund, as long as they bring the receipt. After 30 days, only store credit is offered.",
     "What do you get if you return an item after 40 days?", ["Store credit", "A full refund", "Nothing at all", "Half of the money"]),
    ("B1", "I had expected the film to be boring, but it turned out to be one of the best I've seen this year.",
     "What did the writer think of the film in the end?", ["It was very good", "It was boring", "It was too long", "It was what they expected"]),
    ("B1", "Volunteers are needed to help clean the beach on Sunday morning. No experience is necessary, but please bring gloves and a bottle of water.",
     "What should volunteers bring?", ["Gloves and water", "Proof of experience", "Food for everyone", "Nothing"]),
    ("B2", "While remote work offers flexibility, many employees report feeling isolated, and some companies have found that collaboration suffers when teams rarely meet in person.",
     "Which disadvantage of remote work is mentioned?", ["Workers can feel lonely", "It is less flexible", "It costs companies more", "People work fewer hours"]),
    ("B2", "The council has postponed its decision on the new bridge until an independent study of its environmental impact has been completed.",
     "Why has the decision been delayed?", ["They are waiting for an environmental study", "The bridge is too expensive", "People protested against it", "The council rejected the bridge"]),
    ("B2", "Contrary to popular belief, bats are not blind; most species can see quite well, although they rely mainly on echolocation to hunt at night.",
     "Which statement is true according to the text?", ["Most bats can see", "Bats are completely blind", "Bats only hunt during the day", "Bats never use echolocation"]),
    ("B2", "Had the warning signs been taken seriously, the company might have avoided the scandal that eventually cost its CEO his job.",
     "What does the sentence suggest?", ["The warnings were ignored", "The company avoided a scandal", "The CEO kept his job", "There were no warnings"]),
    ("C1", "The author's argument, though compelling in places, rests on the questionable assumption that economic growth will inevitably lead to greater happiness.",
     "How does the writer see the author's argument?", ["Partly convincing but based on a doubtful idea", "Completely convincing", "Entirely wrong and badly written", "Too short to judge"]),
    ("C1", "Far from discouraging her, the rejection letters only strengthened her resolve to get the novel published.",
     "How did the rejections affect her?", ["They made her more determined", "They made her give up", "They made her rewrite the novel", "They had no effect at all"]),
    ("C1", "The new policy has been met with scepticism, not least because similar measures introduced a decade ago failed to deliver any measurable improvement.",
     "Why are people sceptical about the policy?", ["Similar measures failed before", "It is too expensive", "It was introduced ten years ago", "It has already improved things"]),
    ("C1", "Seldom has a scientific discovery generated such heated debate outside the academic community.",
     "What does the sentence mean?", ["The discovery caused unusual public debate", "The discovery was rarely discussed", "Scientists ignored the discovery", "The debate stayed within universities"]),
]

# (level, sentence read aloud, options (first is the sentence itself))
LISTENING = [
    ("A1", "She has two brothers.", ["She has two brothers.", "She has two mothers.", "She had two brothers.", "She has new brothers."]),
    ("A1", "I'm hungry.", ["I'm hungry.", "I'm angry.", "I'm Harry.", "I'm happy."]),
    ("A1", "Where is the bus stop?", ["Where is the bus stop?", "Where is the bus shop?", "Where was the bus stop?", "Where are the bus stops?"]),
    ("A1", "It's thirteen dollars.", ["It's thirteen dollars.", "It's thirty dollars.", "It's three dollars.", "It's fourteen dollars."]),
    ("A2", "We walked to the park yesterday.", ["We walked to the park yesterday.", "We walk to the park every day.", "We worked in the park yesterday.", "We'll walk to the park today."]),
    ("A2", "Could you send me the file later?", ["Could you send me the file later?", "Could you send me the photo later?", "Could you lend me the file later?", "Could you send me the file letter?"]),
    ("A2", "He's been living here since March.", ["He's been living here since March.", "He's been leaving here since March.", "He was living here in March.", "He's living here from March."]),
    ("A2", "The tickets are fifteen pounds each.", ["The tickets are fifteen pounds each.", "The tickets are fifty pounds each.", "The tickets were fifteen pounds each.", "The tickets are fifteen pounds in all."]),
    ("B1", "If I'd known, I would have called you.", ["If I'd known, I would have called you.", "If I know, I'll call you.", "If I knew, I would call you.", "If you'd known, you would have called me."]),
    ("B1", "She can't have forgotten about the meeting.", ["She can't have forgotten about the meeting.", "She can't forget about the meeting.", "She could have forgotten about the meeting.", "She hasn't forgotten about the meeting."]),
    ("B1", "They're thinking of moving abroad next year.", ["They're thinking of moving abroad next year.", "They were thinking of moving abroad last year.", "They're thinking of working abroad next year.", "They're thinking of moving to a bigger house next year."]),
    ("B1", "I'd rather stay in tonight.", ["I'd rather stay in tonight.", "I'd rather go out tonight.", "I'd better stay in tonight.", "I'd rather stay in today."]),
    ("B2", "The project would've been finished on time if we'd had more staff.", ["The project would've been finished on time if we'd had more staff.", "The project will be finished on time if we have more staff.", "The project was finished on time because we had more staff.", "The project would be finished on time if we had more staff."]),
    ("B2", "Not until the results came out did they realise the mistake.", ["Not until the results came out did they realise the mistake.", "Not until the results came out did they repeat the mistake.", "Not after the results came out did they realise the mistake.", "Not until the results came out did they release the statement."]),
    ("B2", "Hardly anyone turned up to the meeting.", ["Hardly anyone turned up to the meeting.", "Hardly anyone turned down the meeting.", "Almost everyone turned up to the meeting.", "Hardly anyone turned up to the greeting."]),
    ("B2", "She's supposed to have handed it in by now.", ["She's supposed to have handed it in by now.", "She's supposed to hand it in by now.", "She supposed she'd handed it in by now.", "She's supposed to have handed it out by now."]),
    ("C1", "Were it not for her quick thinking, the situation could have been far worse.", ["Were it not for her quick thinking, the situation could have been far worse.", "Were it not for his quick thinking, the situation could have been far worse.", "Were it not for her quick thinking, the situation could have been far better.", "Were it not for her quick drinking, the situation could have been far worse."]),
    ("C1", "The findings, albeit preliminary, point to a significant shift in consumer behaviour.", ["The findings, albeit preliminary, point to a significant shift in consumer behaviour.", "The findings, although primary, point to a significant shift in consumer behaviour.", "The findings, albeit preliminary, point to a slight shift in consumer behaviour.", "The funding, albeit preliminary, points to a significant shift in consumer behaviour."]),
    ("C1", "I can't help feeling that we've overlooked something.", ["I can't help feeling that we've overlooked something.", "I can't help feeling that we've overcooked something.", "I can't help thinking that we overlooked someone.", "I couldn't help feeling that we'd overlooked something."]),
    ("C1", "Under no circumstances should the door be left unlocked.", ["Under no circumstances should the door be left unlocked.", "Under no circumstances should the door be left locked.", "In some circumstances the door should be left unlocked.", "Under these circumstances the door should be left unlocked."]),
]

LEVELS = {"A1", "A2", "B1", "B2", "C1"}


def build() -> dict:
    items = []
    for i, (lv, topic, prompt, opts) in enumerate(GRAMMAR):
        assert lv in LEVELS and "___" in prompt and len(set(opts)) == 4, prompt
        items.append({"id": f"g{i + 1}", "skill": "GRAMMAR", "level": lv, "topic": topic, "prompt": prompt, "options": opts, "answer": 0})
    for i, (lv, text, question, opts) in enumerate(READING):
        assert lv in LEVELS and len(set(opts)) == 4, text
        items.append({"id": f"r{i + 1}", "skill": "READING", "level": lv, "text": text, "prompt": question, "options": opts, "answer": 0})
    for i, (lv, sentence, opts) in enumerate(LISTENING):
        assert lv in LEVELS and opts[0] == sentence and len(set(opts)) == 4, sentence
        items.append({"id": f"s{i + 1}", "skill": "LISTENING", "level": lv, "speak": sentence, "prompt": "", "options": opts, "answer": 0})
    for skill in ("GRAMMAR", "READING", "LISTENING"):
        for lv in LEVELS:
            n = sum(1 for it in items if it["skill"] == skill and it["level"] == lv)
            assert n >= 4, f"{skill} {lv}: only {n} items"
    return {"version": 2, "items": items}


def main():
    text = json.dumps(build(), ensure_ascii=False, indent=1) + "\n"
    if "--check" in sys.argv:
        if not OUT.exists() or OUT.read_text() != text:
            sys.exit(f"{OUT} is out of date: run python3 scripts/placement/build_bank.py")
        print("placement bank up to date")
        return
    OUT.write_text(text)
    print(f"wrote {OUT}: {len(json.loads(text)['items'])} items")


if __name__ == "__main__":
    main()
