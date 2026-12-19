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

    private val raw: List<Triple<String, String, String>> = listOf(
        Triple("hypertension", "ارتفاع ضغط الدم", "Latin tensio = توتر + hyper = زائد", "هايبرتنشن"),
        Triple("hypotension", "انخفاض ضغط الدم", "Latin hypo = ناقص + tensio", "هايبرتنشن"),
        Triple("tachycardia", "تسارع ضربات القلب", "Greek tachys = سريع + kardia = قلب", "تاكيكارديا"),
        Triple("bradycardia", "بطء ضربات القلب", "Greek bradys = بطيء + kardia", "براديكارديا"),
        Triple("arrhythmia", "اضطراب نظم القلب", "Greek a = بدون + rhythmos = إيقاع", "اريذميا"),
        Triple("fibrillation", "رجفان (عضلة)", "Latin fibra = ليف", "فايبريليشن"),
        Triple("myocardial", "قلبي عضلي (القلب)", "Greek mys = عضلة + kardia", "مايوكارديال"),
        Triple("infarction", "انسداد (نوبة قلبية/سكتة)", "Latin infarcire = امتلاء بالانسداد", "إنفاركتشن"),
        Triple("ischemia", "نقص تروية (نقص دم)", "Greek ischein = يمنع", "إيسكيميا"),
        Triple("angina", "ألم صدري (ذبحة)", "Latin angere = يضغط", "أنجينا"),
        Triple("dyspnea", "ضيق النفس", "Greek dys = صعب + pnein = نفس", "ديسبنيا"),
        Triple("orthopnea", "ضيق النفس عند الاستلقاء", "Greek orthon = مستقيم + pnein", "أورثوبنيا"),
        Triple("apnea", "توقف التنفس", "Greek a = بدون + pnein", "أبنيا"),
        Triple("cyanosis", "ازرقاق (نقص أكسجة)", "Greek kyanos = أزرق", "سايانونيس"),
        Triple("edema", "وذمة (تورم)", "Greek oidema = انتفاخ", "إيدما"),
        Triple("dysphagia", "صعوبة البلع", "Greek dys = صعب + phagein = يأكل", "ديسفاجيا"),
        Triple("dysuria", "صعوبة التبول", "Greek dys + ouron = بول", "ديسوريا"),
        Triple("hemoptysis", "سعف دموي (بلغم بدم)", "Greek haima = دم + ptyein = يبصق", "هيماوبتيسيس"),
        Triple("hematemesis", "تقيؤ دموي", "Greek haima + emesis = تقيؤ", "هيماطيسيس"),
        Triple("melena", "براز أسود دهني (دم هضمي)", "Greek melas = أسود", "ميلينا"),
        Triple("jaundice", "يرقان (اصفرار)", "French jaune = أصفر", "جوندس"),
        Triple("pruritus", "حكة", "Latin prurire = يحك", "بروريتوس"),
        Triple("syncope", "إغماء", "Greek synkoptein = يقطع", "سينكوب"),
        Triple("vertigo", "دوار", "Latin vertigere = يدور", "فيرتيجو"),
        Triple("seizure", "نوبة صرع/تشنج", "Latin saeculum = هجمة", "سيزور"),
        Triple("convulsion", "تشنجات", "Latin convellere = يهتز", "كونفولشن"),
        Triple("paresis", "شلل جزئي/ضعف عضلي", "Greek parienai = يفلت", "باريسيس"),
        Triple("paralysis", "شلل", "Greek paralyein = يفلت", "باراليسيس"),
        Triple("coma", "غيبوبة", "Greek koma = نوم عميق", "كوما"),
        Triple("lethargy", "خمول شديد", "Greek lethargos = ناعس", "ليثارجي"),
        Triple("fatigue", "إرهاق", "Latin fatigare = يتعب", "فاتيج"),
        Triple("malaise", "تعب عام", "French mal + aise = عدم راحة", "ميليز"),
        Triple("anorexia", "فقدان الشهية", "Greek an = بدون + orexis = شهية", "أنوريكسيا"),
        Triple("anemia", "فقر دم", "Greek an = بدون + haima = دم", "أنيميا"),
        Triple("leukocytosis", "زيادة كريات بيضاء", "Greek leukos = أبيض + kytos = خلية", "ليوكوسيتوزيس"),
        Triple("leukopenia", "نقص كريات بيضاء", "Greek leukos + penia = نقص", "ليوكوبينيا"),
        Triple("thrombosis", "تخثر وريدي/شرياني", "Greek thrombos = كتلة دموية", "ثرومبوزيس"),
        Triple("embolism", "انصباب (انسداد مفاجئ)", "Greek embolos = سدادة", "إمبوليزم"),
        Triple("aneurysm", "انتباخ", "Greek aneurysma = اتساع", "أنوريسم"),
        Triple("stenosis", "تضيّق", "Greek stenosis = ضيق", "ستينوسيس"),
        Triple("obstruction", "انسداد", "Latin obstruere = يسد", "أوبستركشن"),
        Triple("perforation", "ثقب (انثقاب)", "Latin perforare = يحفر", "بيرفوريشن"),
        Triple("inflammation", "التهاب", "Latin inflammare = يشعل", "إنفلاميشن"),
        Triple("infection", "عدوى", "Latin infectere = يلوث", "إنفيكشن"),
        Triple("sepsis", "تسمم دم/إنتان", "Greek sepsis = تعفن", "سيبسيس"),
        Triple("abscess", "خراج", "Latin abscessus = يبتعد", "أبسيس"),
        Triple("edematous", "مُوذَم", "Greek oidema", "إيدماتوس"),
        Triple("benign", "حميد", "Latin benignus = طيب", "بيناين"),
        Triple("malignant", "خبيث", "Latin malignus = شرير", "ماليجنانت"),
        Triple("metastasis", "انتشار ورمي", "Greek meta = بعد + stasis = وضع", "ميتاستاسيس"),
        Triple("biopsy", "خزعة", "Greek bios = حياة + opsis = مشاهدة", "بايوبيسي"),
        Triple("histology", "أنسجة", "Greek histos = نسيج", "هيستولوجي"),
        Triple("pathology", "مرضية (علم الأمراض)", "Greek pathos = مرض + logos", "باثولوجي"),
        Triple("etiology", "سببية المرض", "Greek aitia = سبب", "إتيولوجي"),
        Triple("prognosis", "الإنذار/التوقعات", "Greek prognosis = معرفة مسبقة", "بروجنوسيس"),
        Triple("diagnosis", "تشخيص", "Greek dia = عبر + gnosis = معرفة", "دايجنوسيس"),
        Triple("symptom", "عَرَض", "Greek symptoma = ما يحدث", "سيمبتوم"),
        Triple("sign", "علامة سريرية", "Latin signum = علامة", "ساين"),
        Triple("chronic", "مزمن", "Greek chronos = زمن", "كرونيك"),
        Triple("acute", "حاد", "Latin acutus = حاد", "أكيوت"),
        Triple("remission", "هدأة/شفاء مؤقت", "Latin remissio = انكماش", "ريميشن"),
        Triple("relapse", "انتكاس", "Latin relabi = ينزلق مجددًا", "ريلابس"),
        Triple("dosage", "جرعة الدواء", "Latin dosis = جرعة", "دوسيج"),
        Triple("contraindication", "موانع الاستعمال", "Latin contra = ضد + indicare", "كونتراينديكاشن"),
        Triple("adverse", "سلبي (تأثير ضار)", "Latin ad = إلى + versus = معاكس", "أدفيرس"),
        Triple("allergy", "حساسية", "Greek allos = آخر + ergon = عمل", "أليرجي"),
        Triple("anaphylaxis", "صدمة تحسسية شديدة", "Greek ana = شديد + phylaxis", "أنافيلاكسيس"),
        Triple("antibiotic", "مضاد حيوي", "Greek anti = ضد + bios = حياة", "أنتيبيوتيك"),
        Triple("analgesic", "مسكن ألم", "Greek an = بدون + algos = ألم", "أنالجيسك"),
        Triple("antipyretic", "خافض حرارة", "Greek anti + pyretos = حمى", "أنتيبايرتيك"),
        Triple("diuretic", "مُدرّ بول", "Greek diourein = يبول", "دايوريتيك"),
        Triple("sedative", "مهدئ", "Latin sedare = يهدئ", "سيداتيف"),
        Triple("hypoglycemia", "انخفاض سكر الدم", "Greek hypo = ناقص + glykys = حلو + haima", "هايپوگلايسيميا"),
        Triple("hyperglycemia", "ارتفاع سكر الدم", "Greek hyper = زائد + glykys + haima", "هايپيرگلايسيميا"),
        Triple("glycemia", "سكر الدم", "Greek glykys = حلو + haima", "گلايسيميا"),
        Triple("cholesterol", "كوليسترول", "Greek chole = عصارة + stereos = صلب", "كوليستيرول"),
        Triple("triglycerides", "دهون ثلاثية", "Greek tri = ثلاثة + glycerol", "ترايگليسرايدز"),
        Triple("creatinine", "كرياتينين (وظائف الكلى)", "Greek kreas = لحم", "كرياتينين"),
        Triple("urea", "يوريا (ناتج بروتيني)", "Latin urea = بول", "يوريا"),
        Triple("proteinuria", "بروتين في البول", "Greek proteios = أولي + ouron + haima", "بروتينوريا"),
        Triple("hematuria", "دم في البول", "Greek haima + ouron", "هيماتوريا"),
        Triple("dialysis", "غسيل كلوي", "Greek dialysis = فصل", "داياليسيس"),
        Triple("nephron", "النيفرون (وحدة الكلى)", "Greek nephros = كلى", "نيفرون"),
        Triple("hepatitis", "التهاب الكبد", "Greek hepar = كبد + itis", "هيپاتايتيس"),
        Triple("cirrhosis", "تشمّع الكبد", "Greek kirrhos = برتقالي", "سيرهوسيس"),
        Triple("pneumonia", "التهاب رئوي", "Greek pneumon = رئة", "نيومونيا"),
        Triple("pleurisy", "التهاب الجنب", "Greek pleura = ضلع", "بلوريسي"),
        Triple("asthma", "ربو", "Greek azein = ينفخ", "أزما"),
        Triple("bronchitis", "التهاب الشعب", "Greek bronchos = قصبة هوائية", "برونشايتيس"),
        Triple("emphysema", "انتفاخ الرئة", "Greek emphysan = ينفخ", "إمفيزيما"),
        Triple("tuberculosis", "السل", "Latin tuberculus = حبة", "تيوبركولوسيس"),
        Triple("appendicitis", "التهاب الزائدة", "Latin appendix + itis", "أپنديسيتيس"),
        Triple("colitis", "التهاب القولون", "Greek kolon = قولون + itis", "كولايتيس"),
        Triple("gastritis", "التهاب المعدة", "Greek gaster = معدة", "غاسترايتيس"),
        Triple("ulcer", "قرحة", "Latin ulcus = قرحة", "ألسر"),
        Triple("reflux", "ارتجاع", "Latin refluxus = يعود", "ريفلكس"),
        Triple("hernia", "فتق", "Latin hernia = فتق", "هيرنيا"),
        Triple("cataract", "ساد (المياه البيضاء)", "Greek kataraktes = شلال", "كاتاراكت"),
        Triple("glaucoma", "المياه الزرقاء", "Greek glaukos = أزرق مخضر", "جلوكوما"),
        Triple("retina", "شبكية العين", "Latin retina = شبكة", "ريتينا"),
        Triple("fracture", "كسر", "Latin fractura = كسر", "فراكتشر"),
        Triple("sprain", "التواء أربطة", "Old French espreindre = يعصر", "سبراين"),
        Triple("contusion", "كدمة", "Latin contundere = يسحق", "كونتوديشن"),
        Triple("laceration", "جرح ممزق", "Latin lacerare = يمزق", "لسيريشن"),
        Triple("suture", "غرزة جراحية", "Latin sutura = خياطة", "سوتشير"),
        Triple("prognosis", "الإنذار الطبي", "Greek pro = مسبق + gnosis", "بروجنوسيس"),
        Triple("triage", "فرز المرضى", "French trier = يفرز", "ترايج"),
        Triple("vital signs", "العلامات الحيوية", "Latin vita = حياة", "فايتال ساينز"),
        Triple("blood pressure", "ضغط الدم", "Latin pressio = ضغط", "بلود بريشر"),
        Triple("oxygen saturation", "تشبع الأكسجين", "Greek oxys = حاد + genes", "أوكسجين ساتوريشن"),
        Triple("pulse", "النبض", "Latin pulsus = نبض", "بالس"),
        Triple("respiration", "التنفس", "Latin respirare = يتنفس", "ريسپرايشن"),
        Triple("consciousness", "الوعي", "Latin conscire = يعلم", "كونشسنس"),
        Triple("gcs", "مقياس غلاسكو للغيبوبة", "Glasgow Coma Scale", "جي سي إس"),
        Triple("wells score", "درجة ويلز (تشخيص الانصباب الرئوي)", "named after Philip Wells", "ويلز سكور"),
        Triple("egfr", "معدل الترشيح الكبيبي التقديري", "Estimated Glomerular Filtration Rate", "إي جي إف آر"),
        Triple("anion gap", "الفجوة الأنيونية", "chemistry: cations − anions", "أنيون جاب"),
        Triple("bmi", "مؤشر كتلة الجسم", "Body Mass Index", "بي إم آي"),
        Triple("map", "متوسط ضغط الدم الشرياني", "Mean Arterial Pressure", "ماب"),
        Triple("ckd", "مرض الكلى المزمن", "Chronic Kidney Disease", "سي كي دي"),
        Triple("copd", "الانسداد الرئوي المزمن", "Chronic Obstructive Pulmonary Disease", "كوبد"),
        Triple("dvt", "الجلطة الورقية العميقة", "Deep Vein Thrombosis", "دي في تي"),
        Triple("pe", "الانصباب الرئوي", "Pulmonary Embolism", "بي إي"),
        Triple("mi", "احتشاء عضلة القلب", "Myocardial Infarction", "إم آي"),
        Triple("stroke", "سكتة دماغية", "Latin striare = يخيط", "ستروك"),
        Triple("icu", "العناية المركزة", "Intensive Care Unit", "آي سي يو"),
        Triple("er", "قسم الطوارئ", "Emergency Room", "إي آر"),
        Triple("iv", "وريدي (بالقسطرة)", "Intravenous", "آي في"),
        Triple("im", "عضلي (حقن)", "Intramuscular", "آي إم"),
        Triple("po", "عن طريق الفم (فموي)", "Latin per os = بالفم", "بي أو"),
        Triple("pr", "عن طريق الشرج", "Latin per rectum", "بي آر"),
        Triple("sl", "تحت اللسان", "Sublingual", "إس إل"),
        Triple("bid", "مرتين يوميًا", "Latin bis in die", "باي داي"),
        Triple("tid", "ثلاث مرات يوميًا", "Latin ter in die", "تاي داي"),
        Triple("qid", "أربع مرات يوميًا", "Latin quater in die", "كواي داي"),
        Triple("prn", "عند الحاجة", "Latin pro re nata", "بير آر إن"),
        Triple("qd", "مرة يوميًا", "Latin quaque die", "كيو دي"),
        Triple("stat", "فورًا", "Latin statim", "ستات"),
        Triple("npo", "صائم عن الطعام", "Latin nil per os", "إن بي أو"),
        Triple("hpi", "الشكاوى الحالية", "History of Present Illness", "إتش بي آي"),
        Triple("pmh", "المرض السابق", "Past Medical History", "بي إم إتش"),
        Triple("pe examination", "الفحص السريري", "Physical Examination", "بي إي"),
        Triple("ddx", "التشخيص التفريقي", "Differential Diagnosis", "دي دي إكس"),
        Triple("rx", "الروشتة/الوصفة الطبية", "Latin recipe = خذ", "آر إكس"),
        Triple("otc", "أدوية بدون وصفة", "Over The Counter", "أو تي سي"),
        Triple("nnt", "عدد المحتاجين للعلاج", "Number Needed to Treat", "إن إن تي"),
        Triple("nnh", "عدد المحتاجين للضرر", "Number Needed to Harm", "إن إن إتش"),
        Triple("sensitivity", "الحساسية للتشخيص", "true positive rate", "سنساتيفيتي"),
        Triple("specificity", "النوعية للتشخيص", "true negative rate", "سبيسيفيسيتي"),
        Triple("placebo", "دواء وهمي", "Latin placere = يرضي", "بلاسيبو"),
        Triple("prophylaxis", "الوقاية", "Greek prophylassein = يحمي مسبقًا", "بروفيلاكسيس"),
        Triple("immunization", "التمنيع", "Latin immunitas = حصانة", "إيميونايزيشن"),
        Triple("vaccine", "لقاح", "Latin vacca = بقرة", "فاسين"),
        Triple("antigen", "مستضد", "Greek anti = ضد + genes = يولد", "أنتيجن"),
        Triple("antibody", "جسم مضاد", "Latin anti = ضد + corpus = جسم", "أنتي باذي"),
        Triple("inflammation markers", "مؤشرات الالتهاب", "CRP, ESR, WBC", "ماركرز"),
        Triple("complete blood count", "تعداد الدم الكامل", "CBC", "سي بي سي"),
        Triple("basic metabolic panel", "لوحة الأيض الأساسية", "BMP/CMP", "بي إم بي"),
        Triple("liver function tests", "تحاليل وظائف الكبد", "LFTs", "إل إف تي إس"),
        Triple("thyroid", "الغدة الدرقية", "Greek thyreos = درع", "ثايرويد"),
        Triple("diabetes", "السكري", "Greek diabein = يمر بسهولة", "دايابيتس"),
        Triple("insulin", "الأنسولين", "Latin insula = جزيرة", "إنسولين"),
        Triple("cancer", "سرطان", "Greek karkinos = سرطان", "كانسر"),
        Triple("chemotherapy", "العلاج الكيميائي", "Greek chemia + therapeia", "كيموثيرابي"),
        Triple("radiation therapy", "العلاج الإشعاعي", "Latin radius = شعاع", "رادييشن"),
        Triple("palliative", "التخفيفي/العلاج الراحتي", "Latin palliare = يغطي", "باليايتف"),
        Triple("triage protocol", "بروتوكول الفرز", "emergency medicine", "ترايج"),
        Triple("resuscitation", "إنعاش", "Latin re + suggerere = يعود للحياة", "ريسوسيتيشن"),
        Triple("defibrillation", "صدمة كهربائية للقلب", "Latin defibrillare", "ديفيبريلايشن"),
        Triple("intubation", "إدخال أنبوب القصبة", "Latin tubus = أنبوب", "إنتيوبيشن"),
        Triple("ventilation", "التهوية", "Latin ventilare = يهوي", "فينتيلايشن"),
        Triple("cpr", "إنعاش القلب الرئوي", "Cardio-Pulmonary Resuscitation", "سي بي آر"),
    )

    val terms: Map<String, MedicalTerm> = buildMap {
        raw.forEach { (term, arabic, origin, pronunciation) ->
            put(term.lowercase(), MedicalTerm(term, arabic, origin, pronunciation))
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
