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
    val navStore: String,
    val navCheckout: String,
    val navLinks: String,
    val navAdmin: String,
    val navAccount: String,
    val payWithUpi: String,
    val payNow: String,
    val cashOnDelivery: String,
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
    val experimentalBanner: String,
    val pricingHeadline: String,
    val pricingComparison: String,
    val pricingDisclaimer: String,
    val createLink: String,
    val markedByCreator: String,
    val confirmedBySeller: String,
)

object AppStrings {
    private val EN = LocalizedCopy(
        navStore = "Store",
        navCheckout = "Checkout",
        navLinks = "Links",
        navAdmin = "Admin",
        navAccount = "More",
        payWithUpi = "Pay with UPI App",
        payNow = "Pay now",
        cashOnDelivery = "Cash on Delivery",
        iHavePaid = "I have paid",
        iAlreadyPaid = "I already paid (submit UTR)",
        enterUtrHint = "12-digit UTR / Ref number",
        copyUpiId = "Copy UPI ID",
        copyAmount = "Copy amount",
        shareQr = "Share QR",
        doublePayWarning = "Do not pay again while your payment is under review.",
        verifyPayeeNote = "Always verify the payee name in your UPI app before paying.",
        step1 = "Tap 'Pay with UPI App' or scan QR",
        step2 = "Check payee name & exact INR amount",
        step3 = "Return here & tap 'I have paid' with UTR",
        underReviewNote = "Admin checks your bank account before marking PAID.",
        experimentalBanner = "Experimental — verify payments in your bank",
        pricingHeadline = "Rs 599 mein poora saal. Har payment par hamara 0% commission.",
        pricingComparison = "Many payment gateways charge around 2% + GST platform fee. On Rs 1,00,000 in payments that is about Rs 2,360.",
        pricingDisclaimer = "We are not a payment gateway. Money goes straight to your UPI. You must verify payments in your bank. Bank and UPI app limits apply.",
        createLink = "Create Link",
        markedByCreator = "Marked by creator (not bank-verified)",
        confirmedBySeller = "Confirmed by seller (not bank-verified)",
    )

    private val HI = LocalizedCopy(
        navStore = "स्टोर",
        navCheckout = "चेकआउट",
        navLinks = "लिंक्स",
        navAdmin = "एडमिन",
        navAccount = "अधिक",
        payWithUpi = "UPI ऐप से भुगतान करें",
        payNow = "अभी भुगतान करें",
        cashOnDelivery = "कैश ऑन डिलीवरी",
        iHavePaid = "मैंने भुगतान कर दिया",
        iAlreadyPaid = "मैं पहले ही भुगतान कर चुका हूँ (UTR)",
        enterUtrHint = "12-अंकों का UTR / रेफरेंस नंबर",
        copyUpiId = "UPI ID कॉपी करें",
        copyAmount = "राशि कॉपी करें",
        shareQr = "QR शेयर करें",
        doublePayWarning = "समीक्षा के दौरान दोबारा भुगतान न करें।",
        verifyPayeeNote = "भुगतान से पहले अपने UPI ऐप में प्राप्तकर्ता का नाम ज़रूर जाँचें।",
        step1 = "'UPI ऐप से भुगतान करें' दबाएँ या QR स्कैन करें",
        step2 = "नाम और सही ₹ राशि की जाँच करें",
        step3 = "वापस आकर UTR के साथ 'मैंने भुगतान कर दिया' दबाएँ",
        underReviewNote = "बैंक खाता जाँचने के बाद ही एडमिन PAID मार्क करेंगे।",
        experimentalBanner = "प्रयोगात्मक — भुगतान अपने बैंक में जाँचें",
        pricingHeadline = "Rs 599 mein poora saal. Har payment par hamara 0% commission.",
        pricingComparison = "Kai payment gateways lagbhag 2% + GST platform fee lete hain. Rs 1,00,000 ki payments par yeh lagbhag Rs 2,360 hota hai.",
        pricingDisclaimer = "Hum payment gateway nahi hain. Paisa seedha aapke UPI par aata hai. Payment aapko apne bank mein check karni hogi. Bank ya UPI app ke apne niyam aur limits lagu honge.",
        createLink = "लिंक बनाएँ",
        markedByCreator = "निर्माता द्वारा चिह्नित (बैंक सत्यापित नहीं)",
        confirmedBySeller = "विक्रेता द्वारा पुष्ट (बैंक सत्यापित नहीं)",
    )

    private val UR = EN.copy(
        navStore = "اسٹور",
        navCheckout = "چیک آؤٹ",
        navLinks = "لنکس",
        navAdmin = "ایڈمن",
        navAccount = "مزید",
        payWithUpi = "UPI ایپ سے ادائیگی کریں",
        payNow = "ابھی ادا کریں",
        cashOnDelivery = "کیش آن ڈیلیوری",
        iHavePaid = "میں نے ادائیگی کر دی ہے",
        copyUpiId = "UPI ID کاپی کریں",
        copyAmount = "رقم کاپی کریں",
        shareQr = "QR شیئر کریں",
        doublePayWarning = "جائزے کے دوران دوبارہ ادائیگی نہ کریں۔",
        verifyPayeeNote = "ادائیگی سے پہلے UPI ایپ میں وصول کنندہ کا نام چیک کریں۔",
        createLink = "لنک بنائیں",
        experimentalBanner = "تجرباتی — ادائیگی اپنے بینک میں تصدیق کریں",
    )

    private val BN = EN.copy(
        navStore = "স্টোর", navCheckout = "চেকআউট", navLinks = "লিংক", navAdmin = "অ্যাডমিন", navAccount = "আরও",
        payWithUpi = "UPI অ্যাপ দিয়ে পেমেন্ট করুন", payNow = "এখনই পে করুন", iHavePaid = "আমি পেমেন্ট করেছি",
        copyUpiId = "UPI ID কপি করুন", copyAmount = "টাকার পরিমাণ কপি করুন", createLink = "লিংক তৈরি করুন",
        verifyPayeeNote = "পেমেন্টের আগে UPI অ্যাপে প্রাপকের নাম যাচাই করুন।",
        doublePayWarning = "পর্যালোচনা চলাকালীন আবার পেমেন্ট করবেন না।",
    )

    private val TE = EN.copy(
        navStore = "స్టోర్", navCheckout = "చెక్‌అవుట్", navLinks = "లింక్‌లు", navAdmin = "అడ్మిన్", navAccount = "మరిన్ని",
        payWithUpi = "UPI యాప్‌తో చెల్లించండి", payNow = "ఇప్పుడే చెల్లించండి", iHavePaid = "నేను చెల్లించాను",
        copyUpiId = "UPI ID కాపీ చేయండి", copyAmount = "మొత్తం కాపీ చేయండి", createLink = "లింక్ సృష్టించండి",
        verifyPayeeNote = "చెల్లించే ముందు UPI యాప్‌లో పేరు సరిచూడండి.",
    )

    private val MR = EN.copy(
        navStore = "स्टोअर", navCheckout = "चेकआउट", navLinks = "लिंक्स", navAdmin = "अ‍ॅडमिन", navAccount = "अधिक",
        payWithUpi = "UPI अ‍ॅपने पैसे द्या", payNow = "आत्ता भरा", iHavePaid = "मी पेमेंट केले आहे",
        copyUpiId = "UPI ID कॉपी करा", copyAmount = "रक्कम कॉपी करा", createLink = "लिंक तयार करा",
        verifyPayeeNote = "पैसे देण्यापूर्वी UPI अ‍ॅपमध्ये नाव तपासा.",
    )

    private val TA = EN.copy(
        navStore = "கடை", navCheckout = "செக்அவுட்", navLinks = "இணைப்புகள்", navAdmin = "நிர்வாகி", navAccount = "மேலும்",
        payWithUpi = "UPI செயலி மூலம் செலுத்தவும்", payNow = "இப்போதே செலுத்தவும்", iHavePaid = "நான் செலுத்திவிட்டேன்",
        copyUpiId = "UPI ID நகலெடுக்கவும்", copyAmount = "தொகையை நகலெடுக்கவும்", createLink = "இணைப்பை உருவாக்கு",
        verifyPayeeNote = "செலுத்தும் முன் UPI செயலியில் பெயரைச் சரிபார்க்கவும்.",
    )

    private val GU = EN.copy(
        navStore = "સ્ટોર", navCheckout = "ચેકઆઉટ", navLinks = "લિંક્સ", navAdmin = "એડમિન", navAccount = "વધુ",
        payWithUpi = "UPI એપથી ચૂકવો", payNow = "હમણાં ચૂકવો", iHavePaid = "મેં ચુકવણી કરી દીધી છે",
        copyUpiId = "UPI ID કોપી કરો", copyAmount = "રકમ કોપી કરો", createLink = "લિંક બનાવો",
        verifyPayeeNote = "ચુકવણી પહેલાં UPI એપમાં નામ ચકાસો.",
    )

    private val KN = EN.copy(
        navStore = "ಸ್ಟೋರ್", navCheckout = "ಚೆಕ್‌ಔಟ್", navLinks = "ಲಿಂಕ್‌ಗಳು", navAdmin = "ಅಡ್ಮಿನ್", navAccount = "ಇನ್ನಷ್ಟು",
        payWithUpi = "UPI ಆ್ಯಪ್‌ನಲ್ಲಿ ಪಾವತಿಸಿ", payNow = "ಈಗ ಪಾವತಿಸಿ", iHavePaid = "ನಾನು ಪಾವತಿಸಿದ್ದೇನೆ",
        copyUpiId = "UPI ID ಕಾಪಿ ಮಾಡಿ", copyAmount = "ಮೊತ್ತ ಕಾಪಿ ಮಾಡಿ", createLink = "ಲಿಂಕ್ ರಚಿಸಿ",
        verifyPayeeNote = "ಪಾವತಿಸುವ ಮೊದಲು UPI ಆ್ಯಪ್‌ನಲ್ಲಿ ಹೆಸರನ್ನು ಪರಿಶೀಲಿಸಿ.",
    )

    private val OR = EN.copy(
        navStore = "ଷ୍ଟୋର୍", navCheckout = "ଚେକ୍‌ଆଉଟ୍", navLinks = "ଲିଙ୍କ୍", navAdmin = "ଆଡମିନ୍", navAccount = "ଅଧିକ",
        payWithUpi = "UPI ଆପ୍‌ରେ ଦିଅନ୍ତୁ", payNow = "ଏବେ ପେ କରନ୍ତୁ", iHavePaid = "ମୁଁ ପେମେଣ୍ଟ କରିସାରିଛି",
        createLink = "ଲିଙ୍କ୍ ତିଆରି କରନ୍ତୁ",
    )

    private val ML = EN.copy(
        navStore = "സ്റ്റോർ", navCheckout = "ചെക്ക്ഔട്ട്", navLinks = "ലിങ്കുകൾ", navAdmin = "അഡ്മിൻ", navAccount = "കൂടുതൽ",
        payWithUpi = "UPI ആപ്പിൽ അടയ്ക്കുക", payNow = "ഇപ്പോൾ അടയ്ക്കുക", iHavePaid = "ഞാൻ അടച്ചു കഴിഞ്ഞു",
        createLink = "ലിങ്ക് ഉണ്ടാക്കുക",
    )

    private val PA = EN.copy(
        navStore = "ਸਟੋਰ", navCheckout = "ਚੈੱਕਆਉਟ", navLinks = "ਲਿੰਕ", navAdmin = "ਐਡਮਿਨ", navAccount = "ਹੋਰ",
        payWithUpi = "UPI ਐਪ ਨਾਲ ਭੁਗਤਾਨ ਕਰੋ", payNow = "ਹੁਣੇ ਭੁਗਤਾਨ ਕਰੋ", iHavePaid = "ਮੈਂ ਭੁਗਤਾਨ ਕਰ ਦਿੱਤਾ ਹੈ",
        createLink = "ਲਿੰਕ ਬਣਾਓ",
    )

    private val AS = EN.copy(
        navStore = "ষ্টোৰ", navCheckout = "চেকআউট", navLinks = "লিংক", navAdmin = "এডমিন", navAccount = "অধিক",
        payWithUpi = "UPI এপৰ জৰিয়তে পৰিশোধ কৰক", payNow = "এতিয়াই পৰিশোধ কৰক", iHavePaid = "মই পৰিশোধ কৰিলোঁ",
        createLink = "লিংক বনাওক",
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
