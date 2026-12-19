package com.cura.medicalai.media

/**
 * Tap-to-explain medical dictionary (القاموس الطبي باللمس).
 *
 * Every entry carries the plain-Arabic meaning, the Latin/Greek origin and a
 * simple pronunciation hint used by Android TTS.
 */
data class MedicalTerm(
    val term: String,
    val arabic: String,
    val origin: String,
    val pronunciation: String,
)

object MedicalDictionary {

    private data class Entry(val term: String, val arabic: String, val origin: String, val pronunciation: String)

    private val raw: List<Entry> = listOf(
        Entry("hypertension", "ارتفاع ضغط الدم", "Latin tensio = توتر + hyper = زائد", "هايبرتنشن"),
        Entry("hypotension", "انخفاض ضغط الدم", "Latin hypo = ناقص + tensio", "هايبرتنشن"),
        Entry("tachycardia", "تسارع ضربات القلب", "Greek tachys = سريع + kardia = قلب", "تاكيكارديا"),
        Entry("bradycardia", "بطء ضربات القلب", "Greek bradys = بطيء + kardia", "براديكارديا"),
        Entry("arrhythmia", "اضطراب نظم القلب", "Greek a = بدون + rhythmos = إيقاع", "اريذميا"),
        Entry("fibrillation", "رجفان (عضلة)", "Latin fibra = ليف", "فايبريليشن"),
        Entry("myocardial", "قلبي عضلي (القلب)", "Greek mys = عضلة + kardia", "مايوكارديال"),
        Entry("infarction", "انسداد (نوبة قلبية/سكتة)", "Latin infarcire = امتلاء بالانسداد", "إنفاركتشن"),
        Entry("ischemia", "نقص تروية (نقص دم)", "Greek ischein = يمنع", "إيسكيميا"),
        Entry("angina", "ألم صدري (ذبحة)", "Latin angere = يضغط", "أنجينا"),
        Entry("dyspnea", "ضيق النفس", "Greek dys = صعب + pnein = نفس", "ديسبنيا"),
        Entry("orthopnea", "ضيق النفس عند الاستلقاء", "Greek orthon = مستقيم + pnein", "أورثوبنيا"),
        Entry("apnea", "توقف التنفس", "Greek a = بدون + pnein", "أبنيا"),
        Entry("cyanosis", "ازرقاق (نقص أكسجة)", "Greek kyanos = أزرق", "سايانونيس"),
        Entry("edema", "وذمة (تورم)", "Greek oidema = انتفاخ", "إيدما"),
        Entry("dysphagia", "صعوبة البلع", "Greek dys = صعب + phagein = يأكل", "ديسفاجيا"),
        Entry("dysuria", "صعوبة التبول", "Greek dys + ouron = بول", "ديسوريا"),
        Entry("hemoptysis", "سعف دموي (بلغم بدم)", "Greek haima = دم + ptyein = يبصق", "هيماوبتيسيس"),
        Entry("hematemesis", "تقيؤ دموي", "Greek haima + emesis = تقيؤ", "هيماطيسيس"),
        Entry("melena", "براز أسود دهني (دم هضمي)", "Greek melas = أسود", "ميلينا"),
        Entry("jaundice", "يرقان (اصفرار)", "French jaune = أصفر", "جوندس"),
        Entry("pruritus", "حكة", "Latin prurire = يحك", "بروريتوس"),
        Entry("syncope", "إغماء", "Greek synkoptein = يقطع", "سينكوب"),
        Entry("vertigo", "دوار", "Latin vertigere = يدور", "فيرتيجو"),
        Entry("seizure", "نوبة صرع/تشنج", "Latin saeculum = هجمة", "سيزور"),
        Entry("convulsion", "تشنجات", "Latin convellere = يهتز", "كونفولشن"),
        Entry("paresis", "شلل جزئي/ضعف عضلي", "Greek parienai = يفلت", "باريسيس"),
        Entry("paralysis", "شلل", "Greek paralyein = يفلت", "باراليسيس"),
        Entry("coma", "غيبوبة", "Greek koma = نوم عميق", "كوما"),
        Entry("lethargy", "خمول شديد", "Greek lethargos = ناعس", "ليثارجي"),
        Entry("fatigue", "إرهاق", "Latin fatigare = يتعب", "فاتيج"),
        Entry("malaise", "تعب عام", "French mal + aise = عدم راحة", "ميليز"),
        Entry("anorexia", "فقدان الشهية", "Greek an = بدون + orexis = شهية", "أنوريكسيا"),
        Entry("anemia", "فقر دم", "Greek an = بدون + haima = دم", "أنيميا"),
        Entry("leukocytosis", "زيادة كريات بيضاء", "Greek leukos = أبيض + kytos = خلية", "ليوكوسيتوزيس"),
        Entry("leukopenia", "نقص كريات بيضاء", "Greek leukos + penia = نقص", "ليوكوبينيا"),
        Entry("thrombosis", "تخثر وريدي/شرياني", "Greek thrombos = كتلة دموية", "ثرومبوزيس"),
        Entry("embolism", "انصباب (انسداد مفاجئ)", "Greek embolos = سدادة", "إمبوليزم"),
        Entry("aneurysm", "انتباخ", "Greek aneurysma = اتساع", "أنوريسم"),
        Entry("stenosis", "تضيّق", "Greek stenosis = ضيق", "ستينوسيس"),
        Entry("obstruction", "انسداد", "Latin obstruere = يسد", "أوبستركشن"),
        Entry("perforation", "ثقب (انثقاب)", "Latin perforare = يحفر", "بيرفوريشن"),
        Entry("inflammation", "التهاب", "Latin inflammare = يشعل", "إنفلاميشن"),
        Entry("infection", "عدوى", "Latin infectere = يلوث", "إنفيكشن"),
        Entry("sepsis", "تسمم دم/إنتان", "Greek sepsis = تعفن", "سيبسيس"),
        Entry("abscess", "خراج", "Latin abscessus = يبتعد", "أبسيس"),
        Entry("edematous", "مُوذَم", "Greek oidema", "إيدماتوس"),
        Entry("benign", "حميد", "Latin benignus = طيب", "بيناين"),
        Entry("malignant", "خبيث", "Latin malignus = شرير", "ماليجنانت"),
        Entry("metastasis", "انتشار ورمي", "Greek meta = بعد + stasis = وضع", "ميتاستاسيس"),
        Entry("biopsy", "خزعة", "Greek bios = حياة + opsis = مشاهدة", "بايوبيسي"),
        Entry("histology", "أنسجة", "Greek histos = نسيج", "هيستولوجي"),
        Entry("pathology", "مرضية (علم الأمراض)", "Greek pathos = مرض + logos", "باثولوجي"),
        Entry("etiology", "سببية المرض", "Greek aitia = سبب", "إتيولوجي"),
        Entry("prognosis", "الإنذار/التوقعات", "Greek prognosis = معرفة مسبقة", "بروجنوسيس"),
        Entry("diagnosis", "تشخيص", "Greek dia = عبر + gnosis = معرفة", "دايجنوسيس"),
        Entry("symptom", "عَرَض", "Greek symptoma = ما يحدث", "سيمبتوم"),
        Entry("sign", "علامة سريرية", "Latin signum = علامة", "ساين"),
        Entry("chronic", "مزمن", "Greek chronos = زمن", "كرونيك"),
        Entry("acute", "حاد", "Latin acutus = حاد", "أكيوت"),
        Entry("remission", "هدأة/شفاء مؤقت", "Latin remissio = انكماش", "ريميشن"),
        Entry("relapse", "انتكاس", "Latin relabi = ينزلق مجددًا", "ريلابس"),
        Entry("dosage", "جرعة الدواء", "Latin dosis = جرعة", "دوسيج"),
        Entry("contraindication", "موانع الاستعمال", "Latin contra = ضد + indicare", "كونتراينديكاشن"),
        Entry("adverse", "سلبي (تأثير ضار)", "Latin ad = إلى + versus = معاكس", "أدفيرس"),
        Entry("allergy", "حساسية", "Greek allos = آخر + ergon = عمل", "أليرجي"),
        Entry("anaphylaxis", "صدمة تحسسية شديدة", "Greek ana = شديد + phylaxis", "أنافيلاكسيس"),
        Entry("antibiotic", "مضاد حيوي", "Greek anti = ضد + bios = حياة", "أنتيبيوتيك"),
        Entry("analgesic", "مسكن ألم", "Greek an = بدون + algos = ألم", "أنالجيسك"),
        Entry("antipyretic", "خافض حرارة", "Greek anti + pyretos = حمى", "أنتيبايرتيك"),
        Entry("diuretic", "مُدرّ بول", "Greek diourein = يبول", "دايوريتيك"),
        Entry("sedative", "مهدئ", "Latin sedare = يهدئ", "سيداتيف"),
        Entry("hypoglycemia", "انخفاض سكر الدم", "Greek hypo = ناقص + glykys = حلو + haima", "هايپوگلايسيميا"),
        Entry("hyperglycemia", "ارتفاع سكر الدم", "Greek hyper = زائد + glykys + haima", "هايپيرگلايسيميا"),
        Entry("glycemia", "سكر الدم", "Greek glykys = حلو + haima", "گلايسيميا"),
        Entry("cholesterol", "كوليسترول", "Greek chole = عصارة + stereos = صلب", "كوليستيرول"),
        Entry("triglycerides", "دهون ثلاثية", "Greek tri = ثلاثة + glycerol", "ترايگليسرايدز"),
        Entry("creatinine", "كرياتينين (وظائف الكلى)", "Greek kreas = لحم", "كرياتينين"),
        Entry("urea", "يوريا (ناتج بروتيني)", "Latin urea = بول", "يوريا"),
        Entry("proteinuria", "بروتين في البول", "Greek proteios = أولي + ouron + haima", "بروتينوريا"),
        Entry("hematuria", "دم في البول", "Greek haima + ouron", "هيماتوريا"),
        Entry("dialysis", "غسيل كلوي", "Greek dialysis = فصل", "داياليسيس"),
        Entry("nephron", "النيفرون (وحدة الكلى)", "Greek nephros = كلى", "نيفرون"),
        Entry("hepatitis", "التهاب الكبد", "Greek hepar = كبد + itis", "هيپاتايتيس"),
        Entry("cirrhosis", "تشمّع الكبد", "Greek kirrhos = برتقالي", "سيرهوسيس"),
        Entry("pneumonia", "التهاب رئوي", "Greek pneumon = رئة", "نيومونيا"),
        Entry("pleurisy", "التهاب الجنب", "Greek pleura = ضلع", "بلوريسي"),
        Entry("asthma", "ربو", "Greek azein = ينفخ", "أزما"),
        Entry("bronchitis", "التهاب الشعب", "Greek bronchos = قصبة هوائية", "برونشايتيس"),
        Entry("emphysema", "انتفاخ الرئة", "Greek emphysan = ينفخ", "إمفيزيما"),
        Entry("tuberculosis", "السل", "Latin tuberculus = حبة", "تيوبركولوسيس"),
        Entry("appendicitis", "التهاب الزائدة", "Latin appendix + itis", "أپنديسيتيس"),
        Entry("colitis", "التهاب القولون", "Greek kolon = قولون + itis", "كولايتيس"),
        Entry("gastritis", "التهاب المعدة", "Greek gaster = معدة", "غاسترايتيس"),
        Entry("ulcer", "قرحة", "Latin ulcus = قرحة", "ألسر"),
        Entry("reflux", "ارتجاع", "Latin refluxus = يعود", "ريفلكس"),
        Entry("hernia", "فتق", "Latin hernia = فتق", "هيرنيا"),
        Entry("cataract", "ساد (المياه البيضاء)", "Greek kataraktes = شلال", "كاتاراكت"),
        Entry("glaucoma", "المياه الزرقاء", "Greek glaukos = أزرق مخضر", "جلوكوما"),
        Entry("retina", "شبكية العين", "Latin retina = شبكة", "ريتينا"),
        Entry("fracture", "كسر", "Latin fractura = كسر", "فراكتشر"),
        Entry("sprain", "التواء أربطة", "Old French espreindre = يعصر", "سبراين"),
        Entry("contusion", "كدمة", "Latin contundere = يسحق", "كونتوديشن"),
        Entry("laceration", "جرح ممزق", "Latin lacerare = يمزق", "لسيريشن"),
        Entry("suture", "غرزة جراحية", "Latin sutura = خياطة", "سوتشير"),
        Entry("prognosis", "الإنذار الطبي", "Greek pro = مسبق + gnosis", "بروجنوسيس"),
        Entry("triage", "فرز المرضى", "French trier = يفرز", "ترايج"),
        Entry("vital signs", "العلامات الحيوية", "Latin vita = حياة", "فايتال ساينز"),
        Entry("blood pressure", "ضغط الدم", "Latin pressio = ضغط", "بلود بريشر"),
        Entry("oxygen saturation", "تشبع الأكسجين", "Greek oxys = حاد + genes", "أوكسجين ساتوريشن"),
        Entry("pulse", "النبض", "Latin pulsus = نبض", "بالس"),
        Entry("respiration", "التنفس", "Latin respirare = يتنفس", "ريسپرايشن"),
        Entry("consciousness", "الوعي", "Latin conscire = يعلم", "كونشسنس"),
        Entry("gcs", "مقياس غلاسكو للغيبوبة", "Glasgow Coma Scale", "جي سي إس"),
        Entry("wells score", "درجة ويلز (تشخيص الانصباب الرئوي)", "named after Philip Wells", "ويلز سكور"),
        Entry("egfr", "معدل الترشيح الكبيبي التقديري", "Estimated Glomerular Filtration Rate", "إي جي إف آر"),
        Entry("anion gap", "الفجوة الأنيونية", "chemistry: cations − anions", "أنيون جاب"),
        Entry("bmi", "مؤشر كتلة الجسم", "Body Mass Index", "بي إم آي"),
        Entry("map", "متوسط ضغط الدم الشرياني", "Mean Arterial Pressure", "ماب"),
        Entry("ckd", "مرض الكلى المزمن", "Chronic Kidney Disease", "سي كي دي"),
        Entry("copd", "الانسداد الرئوي المزمن", "Chronic Obstructive Pulmonary Disease", "كوبد"),
        Entry("dvt", "الجلطة الورقية العميقة", "Deep Vein Thrombosis", "دي في تي"),
        Entry("pe", "الانصباب الرئوي", "Pulmonary Embolism", "بي إي"),
        Entry("mi", "احتشاء عضلة القلب", "Myocardial Infarction", "إم آي"),
        Entry("stroke", "سكتة دماغية", "Latin striare = يخيط", "ستروك"),
        Entry("icu", "العناية المركزة", "Intensive Care Unit", "آي سي يو"),
        Entry("er", "قسم الطوارئ", "Emergency Room", "إي آر"),
        Entry("iv", "وريدي (بالقسطرة)", "Intravenous", "آي في"),
        Entry("im", "عضلي (حقن)", "Intramuscular", "آي إم"),
        Entry("po", "عن طريق الفم (فموي)", "Latin per os = بالفم", "بي أو"),
        Entry("pr", "عن طريق الشرج", "Latin per rectum", "بي آر"),
        Entry("sl", "تحت اللسان", "Sublingual", "إس إل"),
        Entry("bid", "مرتين يوميًا", "Latin bis in die", "باي داي"),
        Entry("tid", "ثلاث مرات يوميًا", "Latin ter in die", "تاي داي"),
        Entry("qid", "أربع مرات يوميًا", "Latin quater in die", "كواي داي"),
        Entry("prn", "عند الحاجة", "Latin pro re nata", "بير آر إن"),
        Entry("qd", "مرة يوميًا", "Latin quaque die", "كيو دي"),
        Entry("stat", "فورًا", "Latin statim", "ستات"),
        Entry("npo", "صائم عن الطعام", "Latin nil per os", "إن بي أو"),
        Entry("hpi", "الشكاوى الحالية", "History of Present Illness", "إتش بي آي"),
        Entry("pmh", "المرض السابق", "Past Medical History", "بي إم إتش"),
        Entry("pe examination", "الفحص السريري", "Physical Examination", "بي إي"),
        Entry("ddx", "التشخيص التفريقي", "Differential Diagnosis", "دي دي إكس"),
        Entry("rx", "الروشتة/الوصفة الطبية", "Latin recipe = خذ", "آر إكس"),
        Entry("otc", "أدوية بدون وصفة", "Over The Counter", "أو تي سي"),
        Entry("nnt", "عدد المحتاجين للعلاج", "Number Needed to Treat", "إن إن تي"),
        Entry("nnh", "عدد المحتاجين للضرر", "Number Needed to Harm", "إن إن إتش"),
        Entry("sensitivity", "الحساسية للتشخيص", "true positive rate", "سنساتيفيتي"),
        Entry("specificity", "النوعية للتشخيص", "true negative rate", "سبيسيفيسيتي"),
        Entry("placebo", "دواء وهمي", "Latin placere = يرضي", "بلاسيبو"),
        Entry("prophylaxis", "الوقاية", "Greek prophylassein = يحمي مسبقًا", "بروفيلاكسيس"),
        Entry("immunization", "التمنيع", "Latin immunitas = حصانة", "إيميونايزيشن"),
        Entry("vaccine", "لقاح", "Latin vacca = بقرة", "فاسين"),
        Entry("antigen", "مستضد", "Greek anti = ضد + genes = يولد", "أنتيجن"),
        Entry("antibody", "جسم مضاد", "Latin anti = ضد + corpus = جسم", "أنتي باذي"),
        Entry("inflammation markers", "مؤشرات الالتهاب", "CRP, ESR, WBC", "ماركرز"),
        Entry("complete blood count", "تعداد الدم الكامل", "CBC", "سي بي سي"),
        Entry("basic metabolic panel", "لوحة الأيض الأساسية", "BMP/CMP", "بي إم بي"),
        Entry("liver function tests", "تحاليل وظائف الكبد", "LFTs", "إل إف تي إس"),
        Entry("thyroid", "الغدة الدرقية", "Greek thyreos = درع", "ثايرويد"),
        Entry("diabetes", "السكري", "Greek diabein = يمر بسهولة", "دايابيتس"),
        Entry("insulin", "الأنسولين", "Latin insula = جزيرة", "إنسولين"),
        Entry("cancer", "سرطان", "Greek karkinos = سرطان", "كانسر"),
        Entry("chemotherapy", "العلاج الكيميائي", "Greek chemia + therapeia", "كيموثيرابي"),
        Entry("radiation therapy", "العلاج الإشعاعي", "Latin radius = شعاع", "رادييشن"),
        Entry("palliative", "التخفيفي/العلاج الراحتي", "Latin palliare = يغطي", "باليايتف"),
        Entry("triage protocol", "بروتوكول الفرز", "emergency medicine", "ترايج"),
        Entry("resuscitation", "إنعاش", "Latin re + suggerere = يعود للحياة", "ريسوسيتيشن"),
        Entry("defibrillation", "صدمة كهربائية للقلب", "Latin defibrillare", "ديفيبريلايشن"),
        Entry("intubation", "إدخال أنبوب القصبة", "Latin tubus = أنبوب", "إنتيوبيشن"),
        Entry("ventilation", "التهوية", "Latin ventilare = يهوي", "فينتيلايشن"),
        Entry("cpr", "إنعاش القلب الرئوي", "Cardio-Pulmonary Resuscitation", "سي بي آر"),
    )

    val terms: Map<String, MedicalTerm> = buildMap {
        raw.forEach { entry ->
            put(entry.term.lowercase(), MedicalTerm(entry.term, entry.arabic, entry.origin, entry.pronunciation))
        }
        // Plural/singular convenience aliases
        put("signs", getValue("sign"))
        put("symptoms", getValue("symptom"))
    }

    /** Case-insensitive single-term lookup (returns null when unknown). */
    fun lookup(word: String): MedicalTerm? {
        val cleaned = word.lowercase().trim(',', '.', ';', ':', '(', ')', '[', ']', '!', '?', '"', '\'', '،', '؛')
        return terms[cleaned]
    }

    /** True when the token is a known medical term (drives tap highlighting). */
    fun isMedicalTerm(word: String): Boolean = lookup(word) != null

    /** All dictionary terms that appear in [text] (used for UI hints). */
    fun findInText(text: String): Set<String> {
        val found = mutableSetOf<String>()
        TOKEN_REGEX.findAll(text).forEach { match ->
            if (isMedicalTerm(match.value)) found += match.value.lowercase()
        }
        return found
    }

    private val TOKEN_REGEX = Regex("[A-Za-z][A-Za-z\\-]{2,}")
}
