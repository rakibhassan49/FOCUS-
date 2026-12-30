package com.example.domain.logic

import com.example.data.model.AppSettings
import com.example.data.repository.GwenCentralBrainRepository
import com.example.domain.behavior.UserBehaviorCoach
import com.example.domain.cbs.Designation
import com.example.domain.gwen.GwenDailyQuotaManager
import com.example.domain.gwen.GwenPriorityProspectReminderPolicy
import com.example.domain.prospect.ProspectFinancialAnalyzer
import com.example.domain.prospect.ProspectPriorityScorer
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import com.example.domain.update.AppVersionScheme

enum class LogicCategory(val key: String, val labelBn: String, val colorHex: Long) {
    FINANCIAL("FINANCIAL", "আর্থিক বিশ্লেষণ", 0xFF2E7D32),
    PROFILE("PROFILE", "প্রোফাইল ও পদবী", 0xFF3949AB),
    TIME_CYCLE("TIME_CYCLE", "ব্যবসায়িক মাস ও সময়", 0xFF00838F),
    ATTENDANCE("ATTENDANCE", "হাজিরা ও রিমাইন্ডার", 0xFFEF6C00),
    PROSPECT("PROSPECT", "প্রস্পেক্ট ও পাইপলাইন", 0xFF6A1B9A),
    GWEN("GWEN", "গোয়েন ও হলোগ্রাম", 0xFFAD1457),
    SYSTEM("SYSTEM", "অ্যাপ আপডেট ও নিরাপত্তা", 0xFF455A64),
    DYNAMIC_RULE("DYNAMIC_RULE", "লাইভ ডায়নামিক রুলস", 0xFFD84315)
}

data class AppLogicEntry(
    val id: String,
    val titleBn: String,
    val category: LogicCategory,
    val shortSummaryBn: String,
    val purposeBn: String,
    val currentRuleBn: String,
    val usedInBn: List<String>,
    val sourceLabelBn: String,
    val isActive: Boolean = true,
    val isDynamic: Boolean = false
)

/**
 * Live dynamic registry of all application business logic.
 * - Built-in entries read live constants directly from active Kotlin policy objects
 *   so any code change automatically updates what Admin sees.
 * - Dynamic Firestore entries (`gwen_rules`) are merged in real time so any added,
 *   edited, or deleted rule updates automatically without app changes.
 */
object AppLogicRegistry {

    fun buildEntries(
        centralRules: List<GwenCentralBrainRepository.CentralRule> = emptyList(),
        appSettings: AppSettings = AppSettings(),
        hologramConfig: GwenCentralBrainRepository.HologramConfig = GwenCentralBrainRepository.HologramConfig()
    ): List<AppLogicEntry> {
        val bn = { v: Any -> BangladeshTime.toBengaliDigits(v.toString()) }
        val builtIns = listOf(
            AppLogicEntry(
                id = "fin_expense_base",
                titleBn = "পারিবারিক বেস খরচ ও বৃদ্ধি হিসাব",
                category = LogicCategory.FINANCIAL,
                shortSummaryBn = "পরিবারের সদস্য ও সন্তানের ভিত্তিতে ৮ খাতের মাসিক খরচ হিসাব।",
                purposeBn = "প্রস্পেক্টের মাসিক আয় ও পরিবারের তথ্য থেকে বাস্তবসম্মত মাসিক ব্যয় বের করা, যাতে সঠিকভাবে সঞ্চয় বা ঘাটতি বোঝা যায়।",
                currentRuleBn = buildString {
                    appendLine("• খাদ্য: জনপ্রতি ৳${bn(ProspectFinancialAnalyzer.FOOD_PER_MEMBER.toLong())}")
                    appendLine("• বাসস্থান: ১-২ জন ৳${bn(ProspectFinancialAnalyzer.HOUSING_2_MEMBERS.toLong())}, ৩ জন ৳${bn(ProspectFinancialAnalyzer.HOUSING_3_MEMBERS.toLong())}, ৪ জন ৳${bn(ProspectFinancialAnalyzer.HOUSING_4_MEMBERS.toLong())}, এর বেশি হলে প্রতি অতিরিক্ত সদস্যে +৳${bn(ProspectFinancialAnalyzer.HOUSING_EXTRA_PER_MEMBER_ABOVE_4.toLong())}")
                    appendLine("• শিক্ষা: প্রতি সন্তান ৳${bn(ProspectFinancialAnalyzer.EDUCATION_PER_CHILD.toLong())} (সন্তান ০ হলে বাদ)")
                    appendLine("• যাতায়াত: জনপ্রতি ৳${bn(ProspectFinancialAnalyzer.TRANSPORT_PER_MEMBER.toLong())}")
                    appendLine("• বস্ত্র: জনপ্রতি ৳${bn(ProspectFinancialAnalyzer.CLOTHING_PER_MEMBER.toLong())}")
                    appendLine("• চিকিৎসা: জনপ্রতি ৳${bn(ProspectFinancialAnalyzer.MEDICAL_PER_MEMBER.toLong())}")
                    appendLine("• বিল: ফিক্সড ৳${bn(ProspectFinancialAnalyzer.UTILITY_BILL_FIXED.toLong())}")
                    appendLine("• বিনোদন: ফিক্সড ৳${bn(ProspectFinancialAnalyzer.ENTERTAINMENT_FIXED.toLong())}")
                    append("• আয় ৳${bn(ProspectFinancialAnalyzer.BASE_INCOME_THRESHOLD.toLong())}-এর বেশি হলে প্রতি অতিরিক্ত ৳১,০০০ আয়ে +১% খরচ বাড়ে (সীমাহীন স্কেলিং)।")
                },
                usedInBn = listOf("আর্থিক বিশ্লেষণ স্ক্রিন", "প্রস্পেক্ট কার্ড ব্যাজ", "প্রস্পেক্ট গুরুত্ব নির্ণয়"),
                sourceLabelBn = "কোড: ProspectFinancialAnalyzer"
            ),
            AppLogicEntry(
                id = "fin_surplus_deficit",
                titleBn = "লাভ/উদ্বৃত্ত ও ক্ষতি/লস নির্ণয়",
                category = LogicCategory.FINANCIAL,
                shortSummaryBn = "মোট খরচ আয়ের চেয়ে বেশি হলেই কেবল ক্ষতি/লস দেখাবে।",
                purposeBn = "আয় যতই হোক না কেন, যদি খরচ আয়ের চেয়ে কম থাকে তবে তাকে ভুল করে ক্ষতি না দেখিয়ে সম্ভাব্য সঞ্চয় হিসেবে দেখানো।",
                currentRuleBn = "• সূত্র: উদ্বৃত্ত = মাসিক আয় − মোট খরচ (কাস্টম খরচসহ)।\n• মোট খরচ ≤ মাসিক আয় → সবুজ (উদ্বৃত্ত/সঞ্চয়যোগ্য)।\n• মোট খরচ > মাসিক আয় → লাল (ক্ষতি/লস)।\n• উদাহরণ: আয় ৳২৫,০০০ এবং খরচ ৳১৮,৫০০ হলে উদ্বৃত্ত +৳৬,৫০০ (ক্ষতি নয়)।",
                usedInBn = listOf("আর্থিক বিশ্লেষণ স্ক্রিন", "ডোনাট চার্ট স্ট্যাটাস কার্ড", "প্রস্পেক্ট তালিকা ব্যাজ"),
                sourceLabelBn = "কোড: ProspectFinancialAnalyzer"
            ),
            AppLogicEntry(
                id = "fin_custom_expense",
                titleBn = "কাস্টম খরচ যোগ, পরিবর্তন ও মুছে ফেলা",
                category = LogicCategory.FINANCIAL,
                shortSummaryBn = "ডোনাট চার্টের (+) বাটন থেকে নতুন খরচের নাম ও টাকা যোগ।",
                purposeBn = "অটো-হিসাবের বাইরে কোনো প্রস্পেক্টের বিশেষ খরচ (যেমন: কিস্তি, ওষুধ, টিউশন) যুক্ত করে নির্ভুল হিসাব রাখা।",
                currentRuleBn = "• খরচের নাম ও পরিমাণ (০-এর বেশি) দিয়ে নতুন খাত যোগ করা যায়।\n• ডোনাট চার্টের নিচে % এর বদলে সরাসরি টাকার পরিমাণ দেখানো হয়।\n• যেকোনো খাতে ট্যাপ করে পরিমাণ পরিবর্তন বা কাস্টম খরচ মুছে ফেলা যায়।\n• অফলাইন (Room) ও অনলাইন (Firestore) উভয় জায়গায় সংরক্ষিত হয়।",
                usedInBn = listOf("আর্থিক বিশ্লেষণ ডোনাট চার্ট", "প্রস্পেক্ট ডেটাবেজ (expenseOverrides)"),
                sourceLabelBn = "কোড: ProspectAnalysisScreen"
            ),
            AppLogicEntry(
                id = "fin_importance",
                titleBn = "প্রস্পেক্ট প্রায়োরিটি স্কোরিং লজিক",
                category = LogicCategory.FINANCIAL,
                shortSummaryBn = "আয় (আনলিমিটেড), বয়স, পরিবার ও সাক্ষাতের ভিত্তিতে A+/A/B/C স্কোর ও গ্রেড।",
                purposeBn = "কোন প্রস্পেক্টকে সর্বোচ্চ অগ্রাধিকার দিয়ে আগে যোগাযোগ বা ফলোআপ করতে হবে তা নির্ভুলভাবে নির্ণয় করা।",
                currentRuleBn = buildString {
                    appendLine("• মাসিক আয় (কোনো ক্যাপ নেই): (মাসিক আয় / ১০০০) × ০.৪০ (০ বা কম হলে ০)")
                    appendLine("• বয়স (১৮–৫৫ বছর): আদর্শ সীমা = এজেন্টের বয়স ±১০ বছর (১৮ ও ৫৫ সীমার ভেতরে)।")
                    appendLine("  – সীমার ভেতরে: (maxAge − বয়স) + ১")
                    appendLine("  – maxAge-এর বেশি: maxAge − বয়স (ঋণাত্মক)")
                    appendLine("  – minAge-এর কম: বয়স − minAge (ঋণাত্মক)")
                    appendLine("• পরিবার ও দায়িত্ব: ব্যাচেলর (৪), ব্যাচেলর দায়িত্বসহ (৮), বিবাহিত সন্তান নেই (১২), ১ সন্তান (১৬), ২+ সন্তান (২০)")
                    appendLine("• সাক্ষাতের সহজলভ্যতা: কঠিন (৫), মাঝারি (১২), সহজ (১৯)")
                    append("• গ্রেড: ≥ ৯৫.০ → A+ (সবুজ), ৭০.০–৯৪.৯ → A (নীল), ৪০.০–৬৯.৯ → B (কমলা), < ৪০.০ → C (লাল)।")
                },
                usedInBn = listOf("প্রস্পেক্ট বিস্তারিত পেজ (স্ট্যাটাসের বামে A+/A/B/C ব্যাজ)", "প্রস্পেক্ট অ্যাড/এডিট প্রিভিউ", "গোয়েন প্রায়োরিটি রিমাইন্ডার"),
                sourceLabelBn = "কোড: ProspectPriorityScorer"
            ),
            AppLogicEntry(
                id = "profile_mandatory",
                titleBn = "প্রোফাইল বাধ্যতামূলক তথ্য ও গোয়েন রিমাইন্ডার",
                category = LogicCategory.PROFILE,
                shortSummaryBn = "নাম, বয়স/জন্ম তারিখ ও জেন্ডার খালি থাকলে কেবল সেই তথ্য পূরণের তাগিদ।",
                purposeBn = "প্রতিটি ব্যবহারকারীর সঠিক সম্বোধন ও হিসাব নিশ্চিত করা, তবে তথ্য পূর্ণ থাকলে বারবার বিরক্ত না করা।",
                currentRuleBn = "• বাধ্যতামূলক তথ্য: নাম, বয়স বা জন্ম তারিখ (দিন/মাস/সাল ফরম্যাট), জেন্ডার।\n• তিনটি তথ্য পূর্ণ থাকলে গোয়েন কখনোই রিমাইন্ডার দেবে না।\n• কোনো তথ্য খালি থাকলে কেবল সেই খালি তথ্যের নাম উল্লেখ করে মনে করাবে।",
                usedInBn = listOf("প্রোফাইল স্ক্রিন", "হলোগ্রাম ও স্ন্যাকবার রিমাইন্ডার (MainActivity)"),
                sourceLabelBn = "কোড: MainActivity & ProfileScreen"
            ),
            AppLogicEntry(
                id = "profile_dob_format",
                titleBn = "জন্ম তারিখ ফরম্যাট ও স্বয়ংক্রিয় বয়স হিসাব",
                category = LogicCategory.PROFILE,
                shortSummaryBn = "প্রস্পেক্ট/নমিনির মতো দিন/মাস/সাল (dd/MM/yyyy) ফরম্যাটে টাইপিং।",
                purposeBn = "পুরো অ্যাপে একই সহজ জন্ম তারিখ ফরম্যাট রাখা এবং বাংলাদেশ সময় অনুযায়ী সঠিক বয়স হিসাব করা।",
                currentRuleBn = "• বাংলা বা ইংরেজি সংখ্যায় ৮ অঙ্ক টাইপ করলেই স্বয়ংক্রিয়ভাবে '/' বসে (যেমন: ১৬/১০/১৯৯৬)।\n• ভবিষ্যৎ তারিখ বা ১৯০০-এর আগের তারিখ গ্রহণ করা হয় না।\n• সঠিক তারিখ লিখলে বাংলাদেশ সময় (Asia/Dhaka) অনুযায়ী বয়স স্বয়ংক্রিয়ভাবে আপডেট হয়।",
                usedInBn = listOf("প্রোফাইল স্ক্রিন", "প্রস্পেক্ট এডিট", "নমিনি তথ্য", "পলিসি সার্চ"),
                sourceLabelBn = "কোড: DobInputHelper"
            ),
            AppLogicEntry(
                id = "profile_designation_lock",
                titleBn = "পদবী স্তর ও পরিবর্তনের অনুমতি",
                category = LogicCategory.PROFILE,
                shortSummaryBn = "FA < UM < BM < AM; লিডার/অ্যাডমিন অনুমোদন ছাড়া পদবী লক থাকে।",
                purposeBn = "ব্যবসায়িক পদবীর শৃঙ্খলা রক্ষা করা যাতে কেউ ভুলক্রমে বা অননুমোদিতভাবে পদবী পরিবর্তন না করতে পারে।",
                currentRuleBn = "• পদবীর ক্রম: ${Designation.entries.joinToString(" < ") { "${it.code} (${it.labelBn})" }}।\n• সাধারণ ব্যবহারকারী নিজের পদবী পরিবর্তন করতে পারবেন না যতক্ষণ না অ্যাডমিন বা টিম লিডার পরিবর্তন/অনুমোদন করেন।\n• টিম ড্যাশবোর্ড থেকে লিডার পদবী নির্ধারণ করলে সদস্য নিজেও পরবর্তীতে পরিবর্তনের অনুমতি পান।",
                usedInBn = listOf("প্রোফাইল স্ক্রিন", "টিম ড্যাশবোর্ড", "Firestore Security Rules"),
                sourceLabelBn = "কোড: Designation & firestore.rules"
            ),
            AppLogicEntry(
                id = "time_bdt_cycle",
                titleBn = "বাংলাদেশ সময় ও ব্যবসায়িক মাসের চক্র",
                category = LogicCategory.TIME_CYCLE,
                shortSummaryBn = "সব হিসাব Asia/Dhaka (UTC+6) এবং কাস্টম মাসের তারিখ অনুযায়ী চলে।",
                purposeBn = "গার্ডিয়ান লাইফের ব্যবসায়িক মাসের (ডিফল্ট ১৬ তারিখ থেকে পরের মাসের ১৫ তারিখ) সাথে সব রিপোর্ট ১০০% মিলিয়ে রাখা।",
                currentRuleBn = "• টাইমজোন: Asia/Dhaka (UTC+6)।\n• বর্তমান চক্র শেষের দিন: প্রতি মাসের ${bn(appSettings.cycleEndDay)} তারিখ।\n• নির্ধারিত তারিখের ${bn(AccountingCyclePolicy.AUTO_CLOSE_GRACE_DAYS)} দিন পর পর্যন্ত ক্লোজিং না হলে অটো-ক্লোজ হয়।\n• একই দিনে ক্লোজিং করলে আগামীকাল থেকে নতুন মাস দেখায়।",
                usedInBn = listOf("ড্যাশবোর্ড", "মাসিক রিপোর্ট", "অ্যাডমিন তারিখ সেকশন", "হাজিরা"),
                sourceLabelBn = "কোড: BangladeshTime & AccountingCyclePolicy"
            ),
            AppLogicEntry(
                id = "att_checkin_suppress",
                titleBn = "চেক-ইন রিমাইন্ডার বন্ধ রাখার সুরক্ষা",
                category = LogicCategory.ATTENDANCE,
                shortSummaryBn = "একবার চেক-ইন করলে সেই দিন আর কোনো চেক-ইন অ্যালার্ট যাবে না।",
                purposeBn = "অফলাইন/বিলম্বিত সিঙ্ক হলেও ব্যবহারকারীকে ভুল করে 'আপনি চেক-ইন করেননি' নোটিফিকেশন পাঠানো বন্ধ রাখা।",
                currentRuleBn = "• আজকের চেক-ইন লোকালি ও সার্ভারে উভয় স্থানে সংরক্ষিত থাকে।\n• সময়-স্ট্রিং ('07:30 AM', 'সকাল ৭:৩০'), সেশন তালিকা, বা activeCheckInMs যেকোনো একটি থাকলে চেক-ইন নিশ্চিত ধরা হয়।\n• সকাল ৯টা, ১০টা, ১১টা ও ১২টার লিডার অ্যালার্ট তাৎক্ষণিকভাবে বাতিল হয়।",
                usedInBn = listOf("ব্যবহারকারীর আচরণ কোচ", "নোটিফিকেশন সিঙ্ক", "ব্যাকগ্রাউন্ড ইঞ্জিন"),
                sourceLabelBn = "কোড: UserBehaviorCoach & BehaviorCoachStore"
            ),
            AppLogicEntry(
                id = "att_auto_checkout_9pm",
                titleBn = "রাত ৯টা অটো চেক-আউট ও ৩ দিনের সতর্কতা",
                category = LogicCategory.ATTENDANCE,
                shortSummaryBn = "শেষ ৩ কর্মদিবসেই রাত ৯টায় অটো চেক-আউট হলেই কেবল সতর্কতা আসবে।",
                purposeBn = "যারা প্রতিদিন নিজে চেক-আউট করেন তাদের অযথা সতর্ক না করে, কেবল ধারাবাহিকভাবে ভুলে যাওয়াদের মনে করানো।",
                currentRuleBn = "• বিগত দিনের খোলা হাজিরা রাত ৯:০০ BDT-এ অটো চেক-আউট হয়।\n• শেষ ৩টি কাজ করা দিনে যদি প্রতিটিতেই অটো চেক-আউট হয়, কেবল তখনই 'চেক আউট করেন না' সতর্কতা পাঠানো হবে।",
                usedInBn = listOf("ব্যবহারকারীর আচরণ কোচ", "হাজিরা সেটেলমেন্ট"),
                sourceLabelBn = "কোড: UserBehaviorCoach"
            ),
            AppLogicEntry(
                id = "prospect_phone_direct",
                titleBn = "সরাসরি নাম্বার কল ও ডুপ্লিকেট চেক",
                category = LogicCategory.PROSPECT,
                shortSummaryBn = "নির্দিষ্ট নাম্বারের কল বাটনে ক্লিক করলে সরাসরি সেই নাম্বারেই ডায়াল।",
                purposeBn = "একাধিক নাম্বার থাকা প্রস্পেক্টের নির্দিষ্ট নাম্বারে এক ট্যাপে কল করা এবং একই নাম্বার দুবার এন্ট্রি রোধ করা।",
                currentRuleBn = "• প্রতিটি নাম্বার ১১ ডিজিটের 01XXXXXXXXX ফরম্যাটে নরমালাইজ হয়।\n• প্রস্পেক্ট বিস্তারিত পেজে যে নাম্বারের পাশে কল বাটন চাপবেন, ডায়ালার সরাসরি সেই নাম্বারেই যাবে।\n• কল শেষে মন্তব্য/ফলাফল সংরক্ষণের পপআপ খোলে।",
                usedInBn = listOf("প্রস্পেক্ট বিস্তারিত পেজ", "প্রস্পেক্ট অ্যাড/এডিট", "phone_registry"),
                sourceLabelBn = "কোড: BdPhoneUtils & CallAndCommonDialogs"
            ),
            AppLogicEntry(
                id = "gwen_hologram_routing",
                titleBn = "হলোগ্রাম স্পিচ বাবল ও কাস্টমাইজেশন",
                category = LogicCategory.GWEN,
                shortSummaryBn = "হলোগ্রাম চালু থাকলে সব বার্তা/টোস্ট শুধু গোয়েনের স্পিচ বাবলে দেখায়।",
                purposeBn = "স্ক্রিনে আলাদা স্ন্যাকবার ও গোয়েনের মেসেজ একসাথে দেখিয়ে বিশৃঙ্খলা তৈরি না করা এবং সবার জন্য গ্লোবাল হলোগ্রাম সেটিং সিঙ্ক রাখা।",
                currentRuleBn = "• হলোগ্রাম অন → সব বার্তা স্পিচ বাবলে (হালকা বাউন্স অ্যানিমেশনসহ); স্ন্যাকবার হাইড।\n• হলোগ্রাম অফ → বার্তা ফ্লোটিং স্ন্যাকবারে দেখাবে।\n• বর্তমান লাইভ সেটিং: তীব্রতা ${bn(String.format(java.util.Locale.US, "%.2f", hologramConfig.lightIntensity))}, উচ্চতা ${bn(String.format(java.util.Locale.US, "%.2f", hologramConfig.lightHeight))}, স্কেল ${bn(String.format(java.util.Locale.US, "%.2f", hologramConfig.gwenScale))}।",
                usedInBn = listOf("হলোগ্রাম ওভারলে", "অ্যাডমিন গোয়েন কাস্টমাইজেশন", "gwen_brain/hologram_config"),
                sourceLabelBn = "কোড & Firestore: HologramGwenOverlay"
            ),
            AppLogicEntry(
                id = "gwen_quota_iq",
                titleBn = "গোয়েন দৈনিক কোটা ও মুড-লকিং",
                category = LogicCategory.GWEN,
                shortSummaryBn = "লোকাল API দিয়ে দিনে অন্তত ৩০ বার অটো-ট্রেনিং ও ৮০/২০ কোটা নিয়ন্ত্রণ।",
                purposeBn = "গোয়েনের কথাবার্তা বাস্তব ও সামঞ্জস্যপূর্ণ রাখা এবং দৈনিক ফ্রি লোকাল API সীমা অতিক্রম না করে নিয়মিত ট্রেনিং চালু রাখা।",
                currentRuleBn = "• ডিফল্ট দৈনিক API লিমিট: ${bn(GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT)} কল (৮০% অটো বাজেট = ${bn(GwenDailyQuotaManager.computeAutoBudget(GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT))}, ন্যূনতম লক্ষ্য: ${bn(GwenDailyQuotaManager.MIN_DAILY_AUTO_TRAINING_TARGET)} বার/দিন)।\n• অটো-ট্রেনিং শিডিউল: প্রতি ৪৫ মিনিট পরপর (দিনে ৩২টি স্লট, শুধু লোকাল API কী ব্যবহার করে; Firebase AI Logic সম্পূর্ণ অপসারিত)।\n• মুড-লকিং: ANNOYED বা SULKY অবস্থায় কখনোই 'সাবাস' বা প্রশংসা বাক্য ব্যবহার করা নিষিদ্ধ।\n• বাংলায় নাম: গোয়েন; ইংরেজিতে: G.W.E.N।",
                usedInBn = listOf("গোয়েন ব্রেন ইঞ্জিন", "GwenMidnightTrainingWorker", "অ্যাডমিন গোয়েন ড্যাশবোর্ড"),
                sourceLabelBn = "কোড: GwenDailyQuotaManager & GwenMidnightTrainingWorker"
            ),
            AppLogicEntry(
                id = "gwen_priority_prospect_reminder",
                titleBn = "গোয়েন স্কোর-ভিত্তিক প্রস্পেক্ট রিমাইন্ডার",
                category = LogicCategory.GWEN,
                shortSummaryBn = "স্কোর ≥ ৯৫ (A+) বা PLAN_SHOWN প্রস্পেক্টের জন্য ১/২/৩/৭ দিনের স্মার্ট রিমাইন্ডার।",
                purposeBn = "উচ্চ স্কোরের ও প্ল্যান দেখানো প্রস্পেক্টগুলোকে সর্বোচ্চ গুরুত্ব দেওয়া যাতে ক্লোজিং সুযোগ হাতছাড়া না হয়।",
                currentRuleBn = "• অগ্রাধিকার: স্কোর যত বেশি, গোয়েন তাকে তত বেশি গুরুত্ব দেয়।\n• যোগ্যতা: স্কোর ≥ ${bn(ProspectPriorityScorer.HOT_SCORE_THRESHOLD)} অথবা স্ট্যাটাস == PLAN_SHOWN (CUSTOMER ও TEAM_MEMBER বাদে)।\n• কুলডাউন: প্রতিদিন বা দিনে একাধিকবার নয়; ${GwenPriorityProspectReminderPolicy.COOLDOWN_INTERVALS_DAYS.joinToString(", ") { bn(it) }} দিনের ব্যবধানে (ফ্রি/কম কাজের সময়ে) বিস্তারিত বিশ্লেষণ ও উৎসাহমূলক বার্তা পাঠায়।",
                usedInBn = listOf("GwenStudentBackgroundEngine", "প্রস্পেক্ট বিস্তারিত লিংক নোটিফিকেশন"),
                sourceLabelBn = "কোড: GwenPriorityProspectReminderPolicy"
            ),
            AppLogicEntry(
                id = "att_work_hours",
                titleBn = "চেক-ইন / চেক-আউট ও কর্মঘণ্টা হিসাব",
                category = LogicCategory.ATTENDANCE,
                shortSummaryBn = "প্রতিদিনের একাধিক সেশনের মোট কাজ করা সময় ও চলমান চেক-ইন ডিউরেশন।",
                purposeBn = "ব্যবহারকারী প্রতিদিন কতক্ষণ কাজ করেছেন এবং কখন চেক-ইন করেছেন তা বাংলাদেশ সময় অনুযায়ী নির্ভুলভাবে দেখানো।",
                currentRuleBn = "• প্রতিটি চেক-ইন → চেক-আউট জোড়া একটি সেশন হিসেবে যোগ হয়।\n• চলমান সেশনের জন্য: (বর্তমান সময় − checkInMs) মিনিট।\n• স্টার্টআপে লোকাল মেমোরি থেকে 'কতক্ষণ আগে চেক-ইন করেছেন' সরাসরি দেখায়।\n• রাত ৯:০০ BDT-এ ভুলে যাওয়া খোলা সেশন অটো চেক-আউট হয়।",
                usedInBn = listOf("হোমস্ক্রিন হেডার", "মাসিক রিপোর্ট (দৈনিক উপস্থিতি)", "স্টার্টআপ স্ন্যাপশট"),
                sourceLabelBn = "কোড: MonthlyReportCalculator & LocalStartupSnapshotStore"
            ),
            AppLogicEntry(
                id = "target_all_counters",
                titleBn = "টার্গেট হিসাব লজিক (দৈনিক/সাপ্তাহিক/মাসিক/বার্ষিক)",
                category = LogicCategory.PROSPECT,
                shortSummaryBn = "ইনভাইট, ফলোআপ, প্ল্যান শো, প্রপোজাল, পলিসি সেল, ট্রেনিং ও বই পড়ার সঠিক গণনা।",
                purposeBn = "ব্যবহারকারীর নির্বাচিত সময়সীমা (দৈনিক/সাপ্তাহিক/মাসিক/বার্ষিক) অনুযায়ী প্রতিটি লক্ষ্যমাত্রার অগ্রগতি শতভাগ নির্ভুল রাখা।",
                currentRuleBn = "• ইনভাইট = ওই সময়ে তৈরি নতুন প্রস্পেক্ট + prospectId-বিহীন ম্যানুয়াল INVITE লগ।\n• ফলোআপ (দৈনিক) = আজকের ডিউ ফলোআপের মধ্যে যেগুলোতে আজ বাস্তব CALL বা FOLLOWUP সম্পন্ন হয়েছে (নতুন প্রস্পেক্টের শুরুর কমেন্ট গণনা হয় না)।\n• প্ল্যান শো ও প্রপোজাল = বর্তমান র‍্যাংক যাচাইসহ প্রতিটি ইউনিক প্রস্পেক্ট সর্বোচ্চ ১ বার।\n• পলিসি সেল = CUSTOMER বা TEAM_MEMBER স্ট্যাটাসে রূপান্তরিত ইউনিক প্রস্পেক্ট।\n• ট্রেনিং/মিটিং = TRAINING লগ সংখ্যা; বই পড়া = BOOK_READING লগের মোট মিনিট।",
                usedInBn = listOf("প্রোফাইল টার্গেট কার্ড", "ড্যাশবোর্ড", "হোম উইজেড"),
                sourceLabelBn = "কোড: ProfileScreen & FocusViewModel"
            ),
            AppLogicEntry(
                id = "followup_interval_logic",
                titleBn = "ফলোআপ ও রিমাইন্ডার ইন্টারভাল লজিক",
                category = LogicCategory.PROSPECT,
                shortSummaryBn = "আজকের ডিউ, মিস হওয়া ফলোআপ ক্যারি-ওভার ও ৩/৭/১৫/৩০/৯০/১৮০ দিনের পুনরাবৃত্তি।",
                purposeBn = "কোনো প্রস্পেক্টের সাথে নির্ধারিত তারিখে যোগাযোগ মিস হলে পরের দিন স্বয়ংক্রিয়ভাবে সামনে আনা এবং নতুন প্রস্পেক্ট তৈরির শুরুর কমেন্টকে ভুল করে ফলোআপ কমপ্লিট না দেখানো।",
                currentRuleBn = "• followUpDate == আজ → আজকের ফলোআপ তালিকায় থাকবে।\n• followUpDate < আজ এবং তার পর কোনো বাস্তব কল/ফলোআপ হয়নি → ক্যারি-ওভার হিসেবে প্রতিদিন দেখাবে।\n• পুনরাবৃত্তি চক্র: ৩, ৭, ১৫, ৩০, ৯০ বা ১৮০ দিন পরপর।\n• আজ কল বা ফলোআপ করলে রাত ১১:৫৯:৫৯ BDT পর্যন্ত 'সম্পন্ন' হিসেবে নিচে দেখাবে।\n• নতুন প্রস্পেক্ট তৈরির শুরুর কমেন্ট কখনো 'আজকের ফলোআপ সম্পন্ন' হিসেবে গণনা হবে না।",
                usedInBn = listOf("হোমস্ক্রিন ফলোআপ ট্যাব", "প্রোফাইল ফলোআপ কাউন্টার", "ব্যক্তিগত ড্যাশবোর্ড"),
                sourceLabelBn = "কোড: FollowUpLogic"
            ),
            AppLogicEntry(
                id = "challenge_counting_logic",
                titleBn = "৯০ দিনের চ্যালেঞ্জ কাউন্টিং ও র‍্যাংকিং লজিক",
                category = LogicCategory.PROSPECT,
                shortSummaryBn = "নিজ ও টিমের লক্ষ্যমাত্রা, দৈনিক ভাগ এবং বর্তমান স্ট্যাটাস যাচাই।",
                purposeBn = "চলমান চ্যালেঞ্জে এজেন্ট ও টিমের প্রতিদিনের প্রকৃত অগ্রগতি, ঘাটতি ও শতাংশ হিসাব করা।",
                currentRuleBn = "• নিজ ও টিমের প্রস্পেক্ট, প্ল্যান শো, প্রপোজাল ও কনভার্শন আলাদাভাবে স্কোপ করা হয়।\n• প্রস্পেক্টের স্ট্যাটাস পেছনে ফিরিয়ে নিলে (revert) উচ্চ ধাপের গণনা স্বয়ংক্রিয়ভাবে শূন্য হয়।\n• চ্যালেঞ্জ চালু থাকলে প্রোফাইলে ডিফল্ট টার্গেটের বদলে চ্যালেঞ্জের দৈনিক লক্ষ্য দেখায়।",
                usedInBn = listOf("চ্যালেঞ্জ স্ক্রিন", "প্রোফাইল স্ক্রিন", "হোম উইজেড"),
                sourceLabelBn = "কোড: ChallengeEngine & ProspectPipelinePolicy"
            ),
            AppLogicEntry(
                id = "pipeline_rank_proposal",
                titleBn = "পাইপলাইন র‍্যাংক ও ১০-ফিল্ড প্রপোজাল যাচাই",
                category = LogicCategory.PROSPECT,
                shortSummaryBn = "LEAD < PLAN_SHOWN < PROPOSAL_COMPLETE < CUSTOMER < TEAM_MEMBER এবং বাধ্যতামূলক ১০টি তথ্য।",
                purposeBn = "অসম্পূর্ণ তথ্য নিয়ে কোনো প্রস্পেক্টকে গ্রাহক বা টিম মেম্বার করা রোধ করা এবং ভুল কাউন্ট বন্ধ রাখা।",
                currentRuleBn = "• গ্রাহক বা টিম মেম্বার করার আগে পলিসি নাম্বার, হোল্ডার নাম, পলিসির নাম, প্রিমিয়াম, প্রিমিয়াম ধরণ, মেয়াদ, জন্ম তারিখ ও নমিনি তথ্য (মোট ১০০% অংশসহ) বাধ্যতামূলক।\n• স্ট্যাটাস নিচের ধাপে নামালে উপরের ধাপের কাউন্ট ও কমিশন স্বয়ংক্রিয়ভাবে রিসেট হয়।",
                usedInBn = listOf("প্রস্পেক্ট এডিট", "মাসিক রিপোর্ট", "চ্যালেঞ্জ ইঞ্জিন"),
                sourceLabelBn = "কোড: ProspectPipelinePolicy"
            ),
            AppLogicEntry(
                id = "commission_monthly_report",
                titleBn = "কমিশন, বোনাস ও মাসিক রিপোর্ট তুলনা লজিক",
                category = LogicCategory.FINANCIAL,
                shortSummaryBn = "FYC কমিশন, ত্রৈমাসিক/বার্ষিক বোনাস ও পূর্ববর্তী সময়ের সাথে তুলনামূলক ব্যাজ।",
                purposeBn = "গার্ডিয়ান লাইফের পদবী অনুযায়ী কমিশন ও বোনাস নির্ণয় এবং বর্তমান বনাম আগের মাসের অগ্রগতি দেখানো।",
                currentRuleBn = "• প্রিমিয়াম ও পলিসি মেয়াদ (≥ ৩ বছর) এবং এজেন্টের পদবী (FA/UM/BM/AM) অনুযায়ী কমিশন হিসাব।\n• মাসিক রিপোর্টে প্রস্পেক্ট, কল, ফলোআপ, গ্রাহক, কনভার্শন রেট ও কমিশনের সাথে আগের চক্রের পার্থক্য দেখানো হয়।",
                usedInBn = listOf("ব্যক্তিগত ড্যাশবোর্ড", "মাসিক রিপোর্ট ক্যালেন্ডার", "অ্যাডমিন বন্ধ মাস রিপোর্ট"),
                sourceLabelBn = "কোড: CbsCalculator & MonthlyReportCalculator"
            ),
            AppLogicEntry(
                id = "sys_fast_local_startup",
                titleBn = "লোকাল-ফার্স্ট তাৎক্ষণিক অ্যাপ স্টার্টআপ লজিক",
                category = LogicCategory.SYSTEM,
                shortSummaryBn = "প্রথমে লোকাল মেমোরি থেকে লগইন, ফলোআপ, প্রস্পেক্ট সংখ্যা ও চেক-ইন যাচাই করে হোম চালু।",
                purposeBn = "নেটওয়ার্ক বা ভারী ডেটাবেজের অপেক্ষায় অ্যাপ চালু হতে ৩০-৪০ সেকেন্ড লাগা বন্ধ করা।",
                currentRuleBn = "• স্টার্টআপে < ২ মি.সে.-এ শুধু লোকাল স্ন্যাপশট (লগইন অবস্থা, আজকের ফলোআপ, মোট প্রস্পেক্ট সংখ্যা, চেক-ইন সময়) পড়ে সাথে সাথে হোমস্ক্রিন খোলে।\n• বাকি ডেটা ব্যাকগ্রাউন্ডে লোড হয়।\n• ব্যাকগ্রাউন্ড যাচাইয়ে লগইন না থাকলে সাথে সাথে লগআউট হয়ে লগইন পেজে নিয়ে যায়।\n• গোয়েন হলোগ্রাম অ্যাপ চালুর ১০ সেকেন্ড পর চালু হয়।",
                usedInBn = listOf("MainActivity", "InstantLocalHomePreview", "FocusApplication"),
                sourceLabelBn = "কোড: LocalStartupSnapshotStore"
            ),
            AppLogicEntry(
                id = "sys_app_update",
                titleBn = "অ্যাপ আপডেট প্রকাশ ও ভার্সন যাচাই",
                category = LogicCategory.SYSTEM,
                shortSummaryBn = "সর্বশেষ ভার্সন বর্তমান ইনস্টল করা ভার্সনের চেয়ে বড় হলে তবেই আপডেট প্রকাশ ও নোটিফিকেশন।",
                purposeBn = "সব ব্যবহারকারীকে নিরাপদে নতুন ভার্সনে আপগ্রেড করা এবং বাধ্যতামূলক আপডেট ট্র্যাক করা।",
                currentRuleBn = "• প্রকাশিত সর্বশেষ ভার্সন: ${AppVersionScheme.displayVersion(appSettings.latestVersionName.ifBlank { AppVersionScheme.INITIAL_VERSION_NAME })}।\n• বাংলা/ইংরেজি দুই সংখ্যার সেমভার সমর্থন করে (যেমন: v1.0.17, v১.০.১৭)।\n• আপডেট লিংক অবশ্যই http:// বা https:// দিয়ে শুরু হতে হবে।\n• PERMISSION_DENIED হলে স্বয়ংক্রিয়ভাবে অ্যাডমিন টোকেন রিফ্রেশ করে পুনরায় চেষ্টা করা হয়।",
                usedInBn = listOf("অ্যাডমিন অ্যাপ আপডেট সেকশন", "আপডেট নোটিফিকেশন", "app_config/global"),
                sourceLabelBn = "কোড: AppVersionScheme & InventoryAndSchoolRepository"
            )
        )

        val dynamicEntries = centralRules.map { rule ->
            AppLogicEntry(
                id = "rule_${rule.id}",
                titleBn = rule.title.ifBlank { "নামহীন ডায়নামিক রুল" },
                category = LogicCategory.DYNAMIC_RULE,
                shortSummaryBn = rule.pattern.ifBlank { "${rule.condition} → ${rule.action}" }.take(90),
                purposeBn = "Firestore (gwen_rules) থেকে রিয়েল-টাইমে যুক্ত/আপডেট হওয়া নিয়ম। এটি যোগ, পরিবর্তন বা ডিলিট করলে এই তালিকায় স্বয়ংক্রিয়ভাবে আপডেট হয়।",
                currentRuleBn = buildString {
                    appendLine("• ধরন: ${rule.ruleType}")
                    if (rule.condition.isNotBlank()) appendLine("• শর্ত (IF): ${rule.condition}")
                    if (rule.action.isNotBlank()) appendLine("• কাজ (THEN): ${rule.action}")
                    if (rule.pattern.isNotBlank()) appendLine("• প্যাটার্ন: ${rule.pattern}")
                    appendLine("• মুড: ${rule.mood} • অগ্রাধিকার: ${bn(rule.priority)}")
                    append("• তৈরি করেছেন: ${rule.createdBy}")
                },
                usedInBn = listOf("গোয়েন কেন্দ্রীয় ব্রেন", "সকল ব্যবহারকারীর ডিভাইসে লাইভ সিঙ্ক"),
                sourceLabelBn = "Firestore: gwen_rules/${rule.id}",
                isActive = rule.isActive,
                isDynamic = true
            )
        }

        return builtIns + dynamicEntries
    }
}
