package com.example.domain

data class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val isRtl: Boolean = false,
)

val SUPPORTED_LANGUAGES = listOf(
    AppLanguage("en", "English", "English"),
    AppLanguage("hi", "हिन्दी", "Hindi"),
    AppLanguage("bn", "বাংলা", "Bengali"),
    AppLanguage("te", "తెలుగు", "Telugu"),
    AppLanguage("mr", "मराठी", "Marathi"),
    AppLanguage("ta", "தமிழ்", "Tamil"),
    AppLanguage("ur", "اردو", "Urdu", isRtl = true),
    AppLanguage("gu", "ગુજરાતી", "Gujarati"),
    AppLanguage("kn", "ಕನ್ನಡ", "Kannada"),
    AppLanguage("or", "ଓଡ଼ିଆ", "Odia"),
    AppLanguage("ml", "മലയാളം", "Malayalam"),
    AppLanguage("pa", "ਪੰਜਾਬੀ", "Punjabi"),
    AppLanguage("as", "অসমীয়া", "Assamese"),
)

data class LocalizedCopy(
    val navHome: String,
    val navLinks: String,
    val navMore: String,
    val payWithUpi: String,
    val payNow: String,
    val iHavePaid: String,
    val iAlreadyPaid: String,
    val enterUtrHint: String,
    val copyUpiId: String,
    val copyAmount: String,
    val shareQr: String,
    val doublePayWarning: String,
    val verifyPayeeNote: String,
    val step1: String,
    val step2: String,
    val step3: String,
    val underReviewNote: String,
    val directUpiBanner: String,
    val subscriptionHeadline: String,
    val subscriptionDisclaimer: String,
    val createLink: String,
    val markedBySeller: String,
    val confirmedBySeller: String,
    val waitingForPayment: String,
)

object AppStrings {
    private val EN = LocalizedCopy(
        navHome = "Home",
        navLinks = "Links",
        navMore = "Settings",
        payWithUpi = "Pay with UPI App",
        payNow = "Pay now",
        iHavePaid = "I have paid",
        iAlreadyPaid = "I already paid",
        enterUtrHint = "12-digit UTR / Ref number",
        copyUpiId = "Copy UPI ID",
        copyAmount = "Copy amount",
        shareQr = "Share QR",
        doublePayWarning = "Do not pay again while your payment is being verified.",
        verifyPayeeNote = "Always verify the payee name in your UPI app before paying.",
        step1 = "Choose your UPI app or scan QR",
        step2 = "Check payee name & exact INR amount",
        step3 = "Wait for bank confirmation receipt",
        underReviewNote = "Seller verifies the bank credit alert before marking PAID.",
        directUpiBanner = "Direct to UPI • Verify payments in your bank",
        subscriptionHeadline = "Rs 499 mein poora saal. Har payment par hamara 0% commission.",
        subscriptionDisclaimer = "Hum payment gateway nahi hain. Payment apne bank mein zaroor check karein.",
        createLink = "Create Link",
        markedBySeller = "Status updated by seller (verify in bank)",
        confirmedBySeller = "Confirmed by seller (not bank-verified)",
        waitingForPayment = "Waiting for payment",
    )

    private val HI = LocalizedCopy(
        navHome = "होम",
        navLinks = "लिंक्स",
        navMore = "सेटिंग्स",
        payWithUpi = "UPI ऐप से भुगतान करें",
        payNow = "अभी भुगतान करें",
        iHavePaid = "मैंने भुगतान कर दिया",
        iAlreadyPaid = "मैं पहले ही भुगतान कर चुका हूँ",
        enterUtrHint = "12-अंकों का UTR / रेफरेंस नंबर",
        copyUpiId = "UPI ID कॉपी करें",
        copyAmount = "राशि कॉपी करें",
        shareQr = "QR शेयर करें",
        doublePayWarning = "सत्यापन के दौरान दोबारा भुगतान न करें।",
        verifyPayeeNote = "भुगतान से पहले अपने UPI ऐप में प्राप्तकर्ता का नाम ज़रूर जाँचें।",
        step1 = "UPI ऐप चुनें या QR स्कैन करें",
        step2 = "नाम और सही ₹ राशि की जाँच करें",
        step3 = "बैंक पुष्टि रसीद की प्रतीक्षा करें",
        underReviewNote = "PAID मार्क करने से पहले विक्रेता बैंक अलर्ट की जाँच करते हैं।",
        directUpiBanner = "सीधा UPI भुगतान • अपने बैंक में ज़रूर जाँचें",
        subscriptionHeadline = "Rs 499 mein poora saal. Har payment par hamara 0% commission.",
        subscriptionDisclaimer = "Hum payment gateway nahi hain. Payment apne bank mein zaroor check karein.",
        createLink = "लिंक बनाएँ",
        markedBySeller = "विक्रेता द्वारा अपडेट (बैंक में जाँचें)",
        confirmedBySeller = "विक्रेता द्वारा पुष्ट (बैंक सत्यापित नहीं)",
        waitingForPayment = "भुगतान की प्रतीक्षा है",
    )

    private val UR = EN.copy(
        navHome = "ہوم",
        navLinks = "لنکس",
        navMore = "سیٹنگز",
        payWithUpi = "UPI ایپ سے ادائیگی کریں",
        payNow = "ابھی ادا کریں",
        iHavePaid = "میں نے ادائیگی کر دی ہے",
        copyUpiId = "UPI ID کاپی کریں",
        copyAmount = "رقم کاپی کریں",
        shareQr = "QR شیئر کریں",
        doublePayWarning = "جائزے کے دوران دوبارہ ادائیگی نہ کریں۔",
        verifyPayeeNote = "ادائیگی سے پہلے UPI ایپ میں وصول کنندہ کا نام چیک کریں۔",
        createLink = "لنک بنائیں",
        directUpiBanner = "براہ راست UPI — ادائیگی اپنے بینک میں تصدیق کریں",
        waitingForPayment = "ادائیگی کا انتظار ہے",
    )

    private val BN = EN.copy(
        navHome = "হোম", navLinks = "লিংক", navMore = "সেটিংস",
        payWithUpi = "UPI অ্যাপ দিয়ে পেমেন্ট করুন", payNow = "এখনই পে করুন", iHavePaid = "আমি পেমেন্ট করেছি",
        copyUpiId = "UPI ID কপি করুন", copyAmount = "টাকার পরিমাণ কপি করুন", createLink = "লিংক তৈরি করুন",
        verifyPayeeNote = "পেমেন্টের আগে UPI অ্যাপে প্রাপকের নাম যাচাই করুন।",
        doublePayWarning = "পর্যালোচনা চলাকালীন আবার পেমেন্ট করবেন না।",
        waitingForPayment = "পেমেন্টের জন্য অপেক্ষা করা হচ্ছে",
    )

    private val TE = EN.copy(
        navHome = "హోమ్", navLinks = "లింక్‌లు", navMore = "సెట్టింగ్స్",
        payWithUpi = "UPI యాప్‌తో చెల్లించండి", payNow = "ఇప్పుడే చెల్లించండి", iHavePaid = "నేను చెల్లించాను",
        copyUpiId = "UPI ID కాపీ చేయండి", copyAmount = "మొత్తం కాపీ చేయండి", createLink = "లింక్ సృష్టించండి",
        verifyPayeeNote = "చెల్లించే ముందు UPI యాప్‌లో పేరు సరిచూడండి.",
        waitingForPayment = "చెల్లింపు కోసం వేచి ఉంది",
    )

    private val MR = EN.copy(
        navHome = "होम", navLinks = "लिंक्स", navMore = "सेटिंग्ज",
        payWithUpi = "UPI अ‍ॅपने पैसे द्या", payNow = "आत्ता भरा", iHavePaid = "मी पेमेंट केले आहे",
        copyUpiId = "UPI ID कॉपी करा", copyAmount = "रक्कम कॉपी करा", createLink = "लिंक तयार करा",
        verifyPayeeNote = "पैसे देण्यापूर्वी UPI अ‍ॅपमध्ये नाव तपासा.",
        waitingForPayment = "पेमेंटची प्रतीक्षा आहे",
    )

    private val TA = EN.copy(
        navHome = "முகப்பு", navLinks = "இணைப்புகள்", navMore = "அமைப்புகள்",
        payWithUpi = "UPI செயலி மூலம் செலுத்தவும்", payNow = "இப்போதே செலுத்தவும்", iHavePaid = "நான் செலுத்திவிட்டேன்",
        copyUpiId = "UPI ID நகலெடுக்கவும்", copyAmount = "தொகையை நகலெடுக்கவும்", createLink = "இணைப்பை உருவாக்கு",
        verifyPayeeNote = "செலுத்தும் முன் UPI செயலியில் பெயரைச் சரிபார்க்கவும்.",
        waitingForPayment = "கட்டணத்திற்காக காத்திருக்கிறது",
    )

    private val GU = EN.copy(
        navHome = "હોમ", navLinks = "લિંક્સ", navMore = "સેટિંગ્સ",
        payWithUpi = "UPI એપથી ચૂકવો", payNow = "હમણાં ચૂકવો", iHavePaid = "મેં ચુકવણી કરી દીધી છે",
        copyUpiId = "UPI ID કોપી કરો", copyAmount = "રકમ કોપી કરો", createLink = "લિંક બનાવો",
        verifyPayeeNote = "ચુકવણી પહેલાં UPI એપમાં નામ ચકાસો.",
        waitingForPayment = "ચુકવણીની રાહ જોવાઈ રહી છે",
    )

    private val KN = EN.copy(
        navHome = "ಹೋಮ್", navLinks = "ಲಿಂಕ್‌ಗಳು", navMore = "ಸೆಟ್ಟಿಂಗ್ಸ್",
        payWithUpi = "UPI ಆ್ಯಪ್‌ನಲ್ಲಿ ಪಾವತಿಸಿ", payNow = "ಈಗ ಪಾವತಿಸಿ", iHavePaid = "ನಾನು ಪಾವತಿಸಿದ್ದೇನೆ",
        copyUpiId = "UPI ID ಕಾಪಿ ಮಾಡಿ", copyAmount = "ಮೊತ್ತ ಕಾಪಿ ಮಾಡಿ", createLink = "ಲಿಂಕ್ ರಚಿಸಿ",
        verifyPayeeNote = "ಪಾವತಿಸುವ ಮೊದಲು UPI ಆ್ಯಪ್‌ನಲ್ಲಿ ಹೆಸರನ್ನು ಪರಿಶೀಲಿಸಿ.",
        waitingForPayment = "ಪಾವತಿಗಾಗಿ ಕಾಯಲಾಗುತ್ತಿದೆ",
    )

    private val OR = EN.copy(
        navHome = "ହୋମ୍", navLinks = "ଲିଙ୍କ୍", navMore = "ସେଟିଂସ୍",
        payWithUpi = "UPI ଆପ୍‌ରେ ଦିଅନ୍ତୁ", payNow = "ଏବେ ପେ କରନ୍ତୁ", iHavePaid = "ମୁଁ ପେମେଣ୍ଟ କରିସାରିଛି",
        createLink = "ଲିଙ୍କ୍ ତିଆରି କରନ୍ତୁ",
        waitingForPayment = "ପେମେଣ୍ଟ ପାଇଁ ଅପେକ୍ଷା କରାଯାଉଛି",
    )

    private val ML = EN.copy(
        navHome = "ഹോം", navLinks = "ലിങ്കുകൾ", navMore = "സെറ്റിംഗ്സ്",
        payWithUpi = "UPI ആപ്പിൽ അടയ്ക്കുക", payNow = "ഇപ്പോൾ അടയ്ക്കുക", iHavePaid = "ഞാൻ അടച്ചു കഴിഞ്ഞു",
        createLink = "ലിങ്ക് ഉണ്ടാക്കുക",
        waitingForPayment = "പേയ്‌മെന്റിനായി കാത്തിരിക്കുന്നു",
    )

    private val PA = EN.copy(
        navHome = "ਹੋਮ", navLinks = "ਲਿੰਕ", navMore = "ਸੈਟਿੰਗਾਂ",
        payWithUpi = "UPI ਐਪ ਨਾਲ ਭੁਗਤਾਨ ਕਰੋ", payNow = "ਹੁਣੇ ਭੁਗਤਾਨ ਕਰੋ", iHavePaid = "ਮੈਂ ਭੁਗਤਾਨ ਕਰ ਦਿੱਤਾ ਹੈ",
        createLink = "ਲਿੰਕ ਬਣਾਓ",
        waitingForPayment = "ਭੁਗਤਾਨ ਦੀ ਉਡੀਕ ਹੈ",
    )

    private val AS = EN.copy(
        navHome = "হোম", navLinks = "লিংক", navMore = "ছেটিংছ",
        payWithUpi = "UPI এপৰ জৰিয়তে পৰিশোধ কৰক", payNow = "এতিয়াই পৰিশোধ কৰক", iHavePaid = "মই পৰিশোধ কৰিলোঁ",
        createLink = "লিংক বনাওক",
        waitingForPayment = "পেমেণ্টৰ বাবে অপেক্ষা কৰি আছে",
    )

    fun forCode(code: String): LocalizedCopy = when (code) {
        "hi" -> HI
        "ur" -> UR
        "bn" -> BN
        "te" -> TE
        "mr" -> MR
        "ta" -> TA
        "gu" -> GU
        "kn" -> KN
        "or" -> OR
        "ml" -> ML
        "pa" -> PA
        "as" -> AS
        else -> EN
    }

    fun isRtl(code: String): Boolean = SUPPORTED_LANGUAGES.firstOrNull { it.code == code }?.isRtl == true
}
