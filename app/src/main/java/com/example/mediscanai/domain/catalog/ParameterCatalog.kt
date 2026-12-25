package com.example.mediscanai.domain.catalog

import com.example.mediscanai.domain.model.ReportType

enum class ParameterCategory(val label: String, val reportType: ReportType) {
    BLOOD_COUNT("Blood count", ReportType.BLOOD_COUNT),
    DIABETES("Blood sugar", ReportType.DIABETES),
    LIPID("Lipids", ReportType.LIPID),
    KIDNEY("Kidney", ReportType.KIDNEY),
    LIVER("Liver", ReportType.LIVER),
    THYROID("Thyroid", ReportType.THYROID),
    HEART("Heart", ReportType.HEART),
    /** Usually printed as part of a kidney profile. */
    ELECTROLYTES("Electrolytes", ReportType.KIDNEY),
    VITAMINS("Vitamins", ReportType.VITAMINS),
    MINERALS("Minerals", ReportType.VITAMINS),
    IRON("Iron", ReportType.IRON),
    HORMONES("Hormones", ReportType.HORMONES),
    INFLAMMATION("Inflammation", ReportType.INFLAMMATION),
    COAGULATION("Clotting", ReportType.COAGULATION),
    ENZYMES("Enzymes", ReportType.ENZYMES),
    TUMOR_MARKERS("Tumor markers", ReportType.TUMOR_MARKERS),
    URINE("Urine", ReportType.URINE),
    INFECTION("Infections", ReportType.INFECTION),
}

/**
 * Describes a lab test. Deliberately contains NO reference values: ranges differ by laboratory,
 * method, age and sex, so they only ever come from the user's own report.
 */
data class ParameterDefinition(
    val key: String,
    val name: String,
    val category: ParameterCategory,
    val aliases: List<String>,
    val about: String,
    val whenHigh: String,
    val whenLow: String,
)

/**
 * Maps printed test names to known parameters.
 *
 * The wording is general education text. It should be reviewed by a qualified clinician before
 * the app is released to the public.
 */
object ParameterCatalog {

    private fun def(
        key: String,
        name: String,
        category: ParameterCategory,
        aliases: String,
        about: String,
        high: String,
        low: String,
    ) = ParameterDefinition(key, name, category, aliases.split('|').map { it.trim() }, about, high, low)

    private val BC = ParameterCategory.BLOOD_COUNT
    private val DM = ParameterCategory.DIABETES
    private val LP = ParameterCategory.LIPID
    private val KD = ParameterCategory.KIDNEY
    private val LV = ParameterCategory.LIVER
    private val TH = ParameterCategory.THYROID
    private val HT = ParameterCategory.HEART
    private val EL = ParameterCategory.ELECTROLYTES
    private val VT = ParameterCategory.VITAMINS

    val all: List<ParameterDefinition> = listOf(
        def(
            "hemoglobin", "Hemoglobin", BC, "hemoglobin|haemoglobin|hb|hgb|hemoglobin hb|haemoglobin hb",
            "The protein in red blood cells that carries oxygen around the body.",
            "Higher readings can be seen with dehydration, smoking, living at high altitude, or some lung, heart and bone marrow conditions.",
            "Lower readings can be a sign of anemia. Possible reasons include low iron or vitamin levels, blood loss and long-term illness.",
        ),
        def(
            "rbc", "RBC Count", BC,
            "rbc|rbc count|red blood cell count|red blood cells|red blood cell|total rbc count|total rbc|erythrocyte count|red cell count",
            "The number of red blood cells, which carry oxygen from the lungs to the rest of the body.",
            "Higher counts can be seen with dehydration, smoking, high altitude, or some lung, heart and bone marrow conditions.",
            "Lower counts can be seen with blood loss, low iron or vitamins, kidney problems and long-term illness.",
        ),
        def(
            "wbc", "WBC Count", BC,
            "wbc|wbc count|total wbc count|total wbc|white blood cell count|white blood cells|white blood cell|tlc|total leucocyte count|total leukocyte count|leucocyte count|leukocyte count|total leucocytes count",
            "The number of white blood cells, which help the body fight infection.",
            "Higher counts are often seen with infection, inflammation, physical stress and some medicines such as steroids.",
            "Lower counts can follow some viral infections and medicines, or relate to nutrition, immune or bone marrow conditions.",
        ),
        def(
            "platelets", "Platelet Count", BC, "platelet count|platelets|platelet|plt|platelets count|plt count",
            "Small cell fragments that help blood to clot.",
            "Higher counts can be seen with inflammation, infection, low iron, or some bone marrow conditions.",
            "Lower counts can be seen with some infections, medicines, and immune, liver or bone marrow conditions, and may affect clotting.",
        ),
        def(
            "hematocrit", "Hematocrit (PCV)", BC, "hematocrit|haematocrit|pcv|hct|packed cell volume",
            "The share of blood volume made up of red blood cells.",
            "Higher readings are often related to dehydration or an increased number of red cells.",
            "Lower readings usually go together with low hemoglobin.",
        ),
        def(
            "mcv", "MCV", BC, "mcv|mean corpuscular volume|mean cell volume",
            "The average size of red blood cells.",
            "Larger cells can be seen with low vitamin B12 or folate, alcohol use, thyroid or liver conditions, and some medicines.",
            "Smaller cells can be seen with low iron or inherited traits such as thalassemia.",
        ),
        def(
            "mch", "MCH", BC, "mch|mean corpuscular hemoglobin|mean corpuscular haemoglobin|mean cell hemoglobin|mean cell haemoglobin",
            "The average amount of hemoglobin in each red blood cell.",
            "Higher readings usually accompany larger red cells.",
            "Lower readings usually accompany smaller red cells, for example with low iron.",
        ),
        def(
            "mchc", "MCHC", BC,
            "mchc|mean corpuscular hemoglobin concentration|mean corpuscular haemoglobin concentration|mean cell hemoglobin concentration|mean cell haemoglobin concentration",
            "How concentrated the hemoglobin is inside red blood cells.",
            "Higher readings can be caused by sample handling or by some inherited and immune red-cell conditions.",
            "Lower readings can be seen with low iron and some inherited conditions.",
        ),
        def(
            "rdw", "RDW", BC, "rdw|rdw cv|red cell distribution width|red cell distribution width cv",
            "How much red blood cells vary in size.",
            "Higher readings mean the cells vary more in size, which can be seen with low iron, B12 or folate.",
            "Lower readings are generally not considered significant on their own.",
        ),
        def(
            "glucose_fasting", "Glucose (Fasting)", DM,
            "glucose fasting|fasting glucose|fasting blood glucose|fasting blood sugar|blood sugar fasting|blood glucose fasting|fasting plasma glucose|plasma glucose fasting|glucose fasting plasma|fbs|fbg|fpg|bsf|sugar fasting",
            "The amount of sugar in the blood after not eating overnight.",
            "Higher readings can be related to food eaten before the test, stress, illness, some medicines, prediabetes or diabetes. Repeat or additional testing is normally needed.",
            "Lower readings can follow long fasting, alcohol, or glucose-lowering medicines. Very low sugar with symptoms needs prompt medical care.",
        ),
        def(
            "glucose_pp", "Glucose (After meal)", DM,
            "glucose pp|glucose post prandial|glucose postprandial|post prandial glucose|postprandial glucose|post prandial blood sugar|postprandial blood sugar|post prandial blood glucose|postprandial blood glucose|blood sugar pp|blood sugar post prandial|blood glucose pp|ppbs|ppbg|ppg|2 hr pp glucose",
            "The amount of sugar in the blood a set time, often two hours, after eating.",
            "Higher readings can be related to the timing or content of the meal, illness, some medicines, prediabetes or diabetes.",
            "Lower readings can be seen after some meals, after stomach surgery, or with glucose-lowering medicines.",
        ),
        def(
            "glucose_random", "Glucose (Random)", DM,
            "glucose random|random glucose|random blood sugar|random blood glucose|random plasma glucose|blood sugar random|blood glucose random|rbs|rbg|grbs|glucose|blood glucose|blood sugar|plasma glucose|glucose plasma",
            "The amount of sugar in the blood at the time the sample was taken.",
            "Higher readings can be related to recent food, stress, illness, some medicines, prediabetes or diabetes.",
            "Lower readings can follow missed meals, alcohol, or glucose-lowering medicines. Very low sugar with symptoms needs prompt medical care.",
        ),
        def(
            "hba1c", "HbA1c", DM,
            "hba1c|hb a1c|hemoglobin a1c|haemoglobin a1c|a1c|glycated hemoglobin|glycated haemoglobin|glycosylated hemoglobin|glycosylated haemoglobin|glycated hemoglobin hba1c|glycated haemoglobin hba1c|glycosylated hemoglobin hba1c|glycosylated haemoglobin hba1c|hba1c glycated hemoglobin|hba1c glycosylated hemoglobin",
            "Reflects average blood sugar over roughly the past two to three months.",
            "Higher readings suggest that average blood sugar has been raised. A doctor interprets this with other tests and your history.",
            "Lower readings can reflect lower average sugar, or conditions that shorten the life of red blood cells.",
        ),
        def(
            "cholesterol_total", "Total Cholesterol", LP, "total cholesterol|cholesterol total|cholesterol|s cholesterol|cholesterol serum",
            "The total amount of cholesterol, a fat-like substance the body needs, in the blood.",
            "Higher readings can be related to diet, family history, thyroid, kidney or liver conditions. Doctors consider it together with overall heart risk.",
            "Lower readings can be related to cholesterol-lowering medicine, nutrition, an overactive thyroid or liver conditions.",
        ),
        def(
            "hdl", "HDL Cholesterol", LP, "hdl cholesterol|hdl|hdl c|cholesterol hdl|hdl cholesterol direct|high density lipoprotein|high density lipoprotein cholesterol|hdl chol",
            "Often called \"good\" cholesterol because it helps carry cholesterol away from the arteries.",
            "Higher readings are often considered favourable, although very high levels are not always protective.",
            "Lower readings can be related to smoking, inactivity, excess weight or genetics, and are considered when assessing heart risk.",
        ),
        def(
            "ldl", "LDL Cholesterol", LP, "ldl cholesterol|ldl|ldl c|cholesterol ldl|ldl cholesterol direct|low density lipoprotein|low density lipoprotein cholesterol|ldl chol",
            "Often called \"bad\" cholesterol because high levels can build up in the arteries.",
            "Higher readings can be related to diet, genetics, thyroid or kidney conditions. Target levels depend on personal heart risk.",
            "Lower readings are often intended when taking cholesterol-lowering medicine.",
        ),
        def(
            "vldl", "VLDL Cholesterol", LP, "vldl cholesterol|vldl|vldl c|cholesterol vldl|very low density lipoprotein|vldl chol",
            "A type of cholesterol particle that mainly carries triglycerides.",
            "Higher readings usually accompany raised triglycerides.",
            "Lower readings are generally not considered significant on their own.",
        ),
        def(
            "non_hdl", "Non-HDL Cholesterol", LP, "non hdl cholesterol|non hdl|non hdl c|cholesterol non hdl|non hdl chol",
            "All cholesterol other than HDL. It is calculated from total cholesterol and HDL.",
            "Higher readings are considered when assessing heart risk.",
            "Lower readings are often intended when taking cholesterol-lowering medicine.",
        ),
        def(
            "triglycerides", "Triglycerides", LP, "triglycerides|triglyceride|tg|tgl|triglycerides level",
            "A type of fat in the blood that the body stores and uses for energy.",
            "Higher readings can be related to recent food, alcohol, excess weight, raised blood sugar, some medicines or genetics.",
            "Lower readings can be related to a low-fat diet, nutrition or an overactive thyroid.",
        ),
        def(
            "creatinine", "Creatinine", KD, "creatinine|creatinine serum|s creatinine",
            "A waste product from muscles that is filtered out by the kidneys.",
            "Higher readings can be related to dehydration, high muscle mass, some medicines or reduced kidney filtering.",
            "Lower readings are often related to lower muscle mass or pregnancy.",
        ),
        def(
            "urea", "Urea", KD, "urea|blood urea|urea serum",
            "A waste product made when the body breaks down protein. It is removed by the kidneys.",
            "Higher readings can be related to dehydration, a high-protein diet, bleeding in the gut or reduced kidney filtering.",
            "Lower readings can be related to low protein intake, pregnancy or liver conditions.",
        ),
        def(
            "bun", "Blood Urea Nitrogen (BUN)", KD, "blood urea nitrogen|bun|urea nitrogen|blood urea nitrogen bun|urea nitrogen blood",
            "The nitrogen part of urea in the blood, used to help assess kidney function.",
            "Higher readings can be related to dehydration, a high-protein diet or reduced kidney filtering.",
            "Lower readings can be related to low protein intake, pregnancy or liver conditions.",
        ),
        def(
            "uric_acid", "Uric Acid", KD, "uric acid|uric acid serum",
            "A waste product formed when the body breaks down substances called purines.",
            "Higher readings can be related to diet, alcohol, dehydration, some medicines, gout or reduced kidney filtering.",
            "Lower readings are uncommon and can be related to some medicines or diet.",
        ),
        def(
            "egfr", "eGFR", KD, "egfr|e gfr|gfr|estimated gfr|glomerular filtration rate|estimated glomerular filtration rate|gfr estimated|egfr ckd epi",
            "An estimate of how well the kidneys filter blood, calculated from creatinine, age and sex.",
            "Higher readings are usually not a concern on their own.",
            "Lower readings can mean the kidneys are filtering less than expected. Doctors look at repeat results over time.",
        ),
        def(
            "bilirubin_total", "Bilirubin (Total)", LV, "total bilirubin|bilirubin total|bilirubin|t bilirubin|bilirubin serum",
            "A yellow substance made when old red blood cells break down. It is cleared by the liver.",
            "Higher readings can be related to fasting, a harmless inherited trait called Gilbert's syndrome, liver or bile duct conditions, or faster red-cell breakdown.",
            "Lower readings are generally not considered significant.",
        ),
        def(
            "bilirubin_direct", "Bilirubin (Direct)", LV, "direct bilirubin|bilirubin direct|conjugated bilirubin|bilirubin conjugated|d bilirubin",
            "The part of bilirubin that has already been processed by the liver.",
            "Higher readings can be related to liver or bile duct conditions, or some medicines.",
            "Lower readings are generally not considered significant.",
        ),
        def(
            "bilirubin_indirect", "Bilirubin (Indirect)", LV, "indirect bilirubin|bilirubin indirect|unconjugated bilirubin|bilirubin unconjugated",
            "The part of bilirubin that has not yet been processed by the liver.",
            "Higher readings can be related to fasting, Gilbert's syndrome or faster red-cell breakdown.",
            "Lower readings are generally not considered significant.",
        ),
        def(
            "alt", "ALT (SGPT)", LV,
            "alt|sgpt|s g p t|alt sgpt|sgpt alt|alanine aminotransferase|alanine transaminase|alanine aminotransferase alt|alanine transaminase alt|alanine aminotransferase alt sgpt",
            "An enzyme found mainly in the liver.",
            "Higher readings can be related to fatty liver, alcohol, viral infections, some medicines or strenuous exercise.",
            "Lower readings are generally not considered significant.",
        ),
        def(
            "ast", "AST (SGOT)", LV,
            "ast|sgot|s g o t|ast sgot|sgot ast|aspartate aminotransferase|aspartate transaminase|aspartate aminotransferase ast|aspartate transaminase ast|aspartate aminotransferase ast sgot",
            "An enzyme found in the liver, heart and muscles.",
            "Higher readings can be related to liver conditions, alcohol, muscle injury, strenuous exercise or some medicines.",
            "Lower readings are generally not considered significant.",
        ),
        def(
            "alp", "Alkaline Phosphatase", LV, "alkaline phosphatase|alp|alk phos|alkaline phosphatase alp|alp alkaline phosphatase",
            "An enzyme found mainly in the liver, bile ducts and bones.",
            "Higher readings can be related to bone growth, pregnancy, healing fractures, or liver, bile duct and bone conditions.",
            "Lower readings can be related to nutrition or some uncommon inherited conditions.",
        ),
        def(
            "ggt", "GGT", LV, "ggt|ggtp|gamma gt|gamma glutamyl transferase|gamma glutamyl transpeptidase|gamma glutamyl transferase ggt",
            "An enzyme found mainly in the liver and bile ducts.",
            "Higher readings can be related to alcohol, some medicines, or liver and bile duct conditions.",
            "Lower readings are generally not considered significant.",
        ),
        def(
            "protein_total", "Total Protein", LV, "total protein|protein total|total proteins|proteins total",
            "The combined amount of albumin and globulin proteins in the blood.",
            "Higher readings can be related to dehydration, long-term inflammation or some immune and blood conditions.",
            "Lower readings can be related to nutrition, or to liver, kidney or gut conditions.",
        ),
        def(
            "albumin", "Albumin", LV, "albumin|albumin serum",
            "A protein made by the liver that keeps fluid in the bloodstream and carries substances around the body.",
            "Higher readings are usually related to dehydration.",
            "Lower readings can be related to inflammation, nutrition, or liver, kidney and gut conditions.",
        ),
        def(
            "globulin", "Globulin", LV, "globulin|globulin serum",
            "A group of proteins that includes antibodies.",
            "Higher readings can be related to infection, inflammation, or some immune and blood conditions.",
            "Lower readings can be related to kidney, liver or immune conditions.",
        ),
        def(
            "tsh", "TSH", TH,
            "tsh|thyroid stimulating hormone|thyroid stimulating hormone tsh|tsh thyroid stimulating hormone|tsh ultrasensitive|ultrasensitive tsh|thyrotropin",
            "A hormone that tells the thyroid gland how much thyroid hormone to make.",
            "Higher readings can mean the thyroid is being asked to work harder, as with an underactive thyroid. Doctors read it together with T4.",
            "Lower readings can be seen with an overactive thyroid, thyroid medicine, pregnancy or illness. Doctors read it together with T4 and T3.",
        ),
        def(
            "t3", "T3 (Total)", TH, "t3|total t3|t3 total|triiodothyronine|triiodothyronine total|total triiodothyronine|triiodothyronine t3|total triiodothyronine t3|tri iodothyronine",
            "One of the two main hormones made by the thyroid, which help control how the body uses energy.",
            "Higher readings can be seen with an overactive thyroid, pregnancy or some medicines.",
            "Lower readings can be seen with an underactive thyroid or during other illness.",
        ),
        def(
            "t4", "T4 (Total)", TH, "t4|total t4|t4 total|thyroxine|thyroxine total|total thyroxine|thyroxine t4|total thyroxine t4",
            "The main hormone made by the thyroid, which helps control how the body uses energy.",
            "Higher readings can be seen with an overactive thyroid, thyroid medicine, pregnancy or some other medicines.",
            "Lower readings can be seen with an underactive thyroid or during other illness.",
        ),
        def(
            "ft3", "Free T3", TH, "free t3|ft3|t3 free|free triiodothyronine|free triiodothyronine ft3|triiodothyronine free",
            "The active, unbound part of the thyroid hormone T3.",
            "Higher readings can be seen with an overactive thyroid or some medicines.",
            "Lower readings can be seen with an underactive thyroid or during other illness.",
        ),
        def(
            "ft4", "Free T4", TH, "free t4|ft4|t4 free|free thyroxine|free thyroxine ft4|thyroxine free",
            "The active, unbound part of the thyroid hormone T4.",
            "Higher readings can be seen with an overactive thyroid or thyroid medicine.",
            "Lower readings can be seen with an underactive thyroid or some illnesses.",
        ),
        def(
            "eag", "Estimated Average Glucose", DM, "estimated average glucose|average glucose|eag|average blood glucose|estimated average blood glucose|mean blood glucose|mean plasma glucose",
            "An estimate of the average blood sugar over the past two to three months, calculated from HbA1c.",
            "Higher readings mean blood sugar has been higher on average. Doctors read it together with HbA1c.",
            "Lower readings mean blood sugar has been lower on average. Conditions that affect red blood cells can also change it.",
        ),
        def(
            "hs_crp", "hs-CRP", HT,
            "hscrp|hs crp|cardio c reactive protein|cardio crp|high sensitivity c reactive protein|high sensitive c reactive protein|high sensitivity crp|c reactive protein hscrp|c reactive protein hs|c reactive protein high sensitivity|crp hs|crp high sensitivity",
            "A sensitive measure of C-reactive protein, a sign of inflammation. Doctors use it as one of several factors when looking at heart risk.",
            "Higher readings can be seen with infection, injury, long-term inflammation, smoking or excess weight, and are linked with higher heart risk. Doctors often repeat the test after a few weeks.",
            "Lower readings are generally not a concern.",
        ),
        def(
            "troponin_i", "Troponin I", HT,
            "troponin i|troponin l|troponin 1|hs troponin i|hstni|high sensitivity troponin i|high sensitive troponin i|cardiac troponin i|trop i",
            "A protein released into the blood when heart muscle is damaged.",
            "Higher readings can be a sign of strain or damage to the heart muscle, and can also be seen with kidney disease or after very hard exercise. If you have chest pain or trouble breathing, get emergency help.",
            "Lower readings are generally not a concern.",
        ),
        def(
            "apo_b", "Apolipoprotein B", HT, "apolipoprotein b|apo b|apob|apolipoproteins b|apolipoprotein b100|apolipoprotein b 100",
            "The main protein on LDL and other particles that carry cholesterol into artery walls.",
            "Higher readings mean more of these particles are in the blood, which is linked with higher heart risk.",
            "Lower readings can be seen with cholesterol medicine, an overactive thyroid, poor nutrition, or some inherited conditions.",
        ),
        def(
            "apo_a1", "Apolipoprotein A1", HT, "apolipoprotein a1|apo a1|apoa1|apolipoproteins a1|apolipoprotein a 1|apo a 1",
            "The main protein on HDL, the particles that help remove cholesterol from the blood.",
            "Higher readings are generally not a concern and usually go with higher HDL cholesterol.",
            "Lower readings usually go with lower HDL cholesterol and are linked with higher heart risk.",
        ),
        def(
            "lp_a", "Lipoprotein(a)", HT, "lipoprotein a|lp a|lpa",
            "A cholesterol-carrying particle. Its level is mostly inherited and changes little over a lifetime.",
            "Higher readings are usually inherited and are linked with higher heart risk. Doctors read them together with other risk factors.",
            "Lower readings are generally not a concern.",
        ),
        def(
            "sodium", "Sodium", EL, "sodium|sodium na|na sodium|sodium serum",
            "A mineral that helps control the balance of water in the body and helps nerves and muscles work.",
            "Higher readings are often linked with not having enough water in the body, and can be seen with some hormone or kidney conditions.",
            "Lower readings can be seen with too much water in the body, vomiting or diarrhea, some medicines such as water tablets, and heart, kidney or liver conditions.",
        ),
        def(
            "potassium", "Potassium", EL, "potassium|potassium k|k potassium|potassium serum",
            "A mineral that helps the heart, nerves and muscles work.",
            "Higher readings can be seen with kidney problems or some blood pressure medicines, or when blood cells break during sampling. A clearly high result needs prompt medical advice, because it can affect the heartbeat.",
            "Lower readings can be seen with vomiting, diarrhea or water tablets. A clearly low result needs prompt medical advice, because it can affect the heartbeat.",
        ),
        def(
            "vitamin_b12", "Vitamin B12", VT,
            "vitamin b12|vitamin b 12|vit b12|vit b 12|b12|cobalamin|cyanocobalamin|vitamin b12 cyanocobalamin|vitamin b12 cobalamin|vitamin b12 level",
            "A vitamin needed to make red blood cells and keep nerves healthy.",
            "Higher readings are often due to supplements or injections, and can sometimes be seen with liver, kidney or blood conditions.",
            "Lower readings can be seen with a diet low in animal foods, poor absorption, or some medicines such as metformin. Low levels can cause anemia and nerve symptoms.",
        ),
        def(
            "vitamin_d", "Vitamin D (25-OH)", VT,
            "vitamin d|vit d|vitamin d3|vit d3|vitamin d total|total vitamin d|hydroxy vitamin d|hydroxyvitamin d|oh vitamin d|oh vit d|hydroxy vitamin d total|vitamin d 25 hydroxy|vitamin d 25 oh|vitamin d3 25 hydroxy|vitamin d3 25 oh|vitamin d total 25 hydroxy|vitamin d 25 hydroxy total|oh d",
            "A vitamin that helps the body absorb calcium and keep bones and muscles healthy.",
            "Higher readings are usually caused by taking too much of a supplement.",
            "Lower readings are common and can be seen with little sunlight, diet, or poor absorption.",
        ),
    ) + moreTests + specialistTests + urineTests + infectionTests

    private val byKey = all.associateBy { it.key }

    /** Aliases as token lists, longest first, so "LDL cholesterol" wins over "LDL". */
    internal val aliasIndex: List<Pair<List<String>, ParameterDefinition>> =
        all.flatMap { d -> d.aliases.distinct().map { it.split(' ') to d } }.sortedByDescending { it.first.size }

    fun find(key: String?): ParameterDefinition? = key?.let(byKey::get)

    /** Matches a complete name the user typed, e.g. "sgpt" -> ALT. */
    fun findByName(name: String): ParameterDefinition? {
        val tokens = tokenizeName(name).map { it.text }
        return aliasIndex.firstOrNull { it.first == tokens }?.second
            ?: all.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }

    /** Like [findByName] for a result that is a word or a count: "Glucose: Nil" can only be a urine test. */
    fun findByNameForText(name: String): ParameterDefinition? {
        val tokens = tokenizeName(name).map { it.text }
        return urineNames.firstOrNull { it.first == tokens }?.let { find(it.second) } ?: findByName(name)
    }

    internal data class Token(val text: String, val end: Int)

    private val TOKEN = Regex("[A-Za-z][A-Za-z0-9]*|\\d+")

    internal fun tokenizeName(text: String): List<Token> =
        TOKEN.findAll(text).map { Token(it.value.lowercase(), it.range.last + 1) }.toList()
}
