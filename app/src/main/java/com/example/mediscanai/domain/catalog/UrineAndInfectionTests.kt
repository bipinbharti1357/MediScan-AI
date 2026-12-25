package com.example.mediscanai.domain.catalog

private fun urine(key: String, name: String, aliases: String, about: String, high: String, low: String = NOT_A_CONCERN) =
    ParameterDefinition(key, name, ParameterCategory.URINE, aliases.split('|'), about, high, low)

private fun infection(key: String, name: String, aliases: String, about: String, high: String = MAYBE_INFECTED, low: String = MAYBE_TOO_EARLY) =
    ParameterDefinition(key, name, ParameterCategory.INFECTION, aliases.split('|'), about, high, low)

private const val NOT_A_CONCERN = "A low or negative result is generally not a concern."
private const val MAYBE_INFECTED =
    "A positive result can mean a current or past infection. It can also be wrong, so doctors usually confirm it with a second test."
private const val MAYBE_TOO_EARLY =
    "A negative result makes an infection less likely, but a test done too early can miss one."
private const val PAST_OR_VACCINE =
    "A positive result can mean protection from a vaccine or a past infection."
private const val NO_PROTECTION = "A negative result can mean there is no protection from a vaccine or past infection."

/** Routine urine examination. Only matched in the urine part of a report, see LabRowParser. */
internal val urineTests: List<ParameterDefinition> = listOf(
    urine(
        "urine_ph", "Urine pH", "ph|urine ph|ph urine|reaction ph|ph reaction",
        "How acidic the urine is.",
        "Higher readings can be seen with a vegetarian diet, vomiting, some medicines or a urine infection.",
        "Lower readings can be seen with a high-protein diet, diarrhea or diabetes that isn't well controlled.",
    ),
    urine(
        "urine_specific_gravity", "Urine Specific Gravity", "specific gravity|urine specific gravity|specific gravity urine|sp gravity|sp gr",
        "How concentrated the urine is.",
        "Higher readings are often caused by drinking too little, and can be seen with sugar or protein in the urine.",
        "Lower readings are often caused by drinking a lot, and can be seen with some kidney or hormone conditions.",
    ),
    urine(
        "urine_protein", "Urine Protein", "urine protein|protein urine|urinary protein",
        "Protein that passes into the urine. Healthy kidneys keep most of it in the blood.",
        "Protein in the urine can be seen after exercise or fever, and with kidney conditions, diabetes or high blood pressure.",
    ),
    urine(
        "urine_glucose", "Urine Glucose", "urine glucose|glucose urine|urine sugar|sugar urine",
        "Sugar that passes into the urine.",
        "Sugar in the urine can be seen with high blood sugar, in pregnancy, and with some diabetes medicines.",
    ),
    urine(
        "urine_ketones", "Urine Ketones", "ketones|ketone|ketone bodies|urine ketones|ketones urine|urine ketone|acetone",
        "Substances made when the body burns fat instead of sugar.",
        "Ketones can be seen with fasting, a low-carbohydrate diet, vomiting or diabetes. With diabetes and feeling unwell, contact a doctor promptly.",
    ),
    urine(
        "urine_bilirubin", "Urine Bilirubin", "urine bilirubin|bilirubin urine|bile pigment|bile pigments",
        "A yellow substance from old red blood cells. It is normally not found in urine.",
        "Bilirubin in the urine can be seen with liver or bile duct conditions.",
    ),
    urine(
        "urine_urobilinogen", "Urine Urobilinogen", "urobilinogen|urine urobilinogen|urobilinogen urine",
        "A substance made in the gut from bilirubin. A small amount in urine is usual.",
        "Higher readings can be seen with liver conditions or faster breakdown of red blood cells.",
        "Lower readings can be seen when bile doesn't reach the gut, or with some antibiotics.",
    ),
    urine(
        "urine_blood", "Urine Blood", "urine blood|blood urine|occult blood|urine occult blood|blood occult",
        "Traces of blood that may not be visible.",
        "Blood in the urine can be seen with periods, exercise, infection, stones, or kidney and bladder conditions. It should be checked by a doctor.",
    ),
    urine(
        "urine_nitrite", "Urine Nitrite", "nitrite|nitrites|urine nitrite|nitrite urine|urine nitrites",
        "A substance made by some bacteria.",
        "Nitrite in the urine can be a sign of a urine infection.",
        "A negative result does not rule out a urine infection, because not all bacteria make nitrite.",
    ),
    urine(
        "urine_leukocytes", "Urine Leukocyte Esterase",
        "leukocyte esterase|leucocyte esterase|leukocytes esterase|leucocytes esterase|urine leukocytes|urine leucocytes|urine leukocyte esterase",
        "A substance from white blood cells.",
        "A positive result can be a sign of infection or inflammation in the urinary tract.",
    ),
    urine(
        "urine_pus_cells", "Urine Pus Cells", "pus cells|pus cell|urine pus cells|pus cells wbc|pus cells wbcs|pus cells leucocytes",
        "White blood cells seen in urine under a microscope.",
        "Higher counts can be seen with a urine infection, stones or inflammation.",
    ),
    urine(
        "urine_rbc", "Urine Red Blood Cells", "urine rbc|rbc urine|urine red blood cells|urine rbcs",
        "Red blood cells seen in urine under a microscope.",
        "Higher counts can be seen with periods, exercise, infection, stones, or kidney and bladder conditions. They should be checked by a doctor.",
    ),
    urine(
        "urine_epithelial", "Urine Epithelial Cells",
        "epithelial cells|epithelial cell|urine epithelial cells|squamous epithelial cells|epi cells",
        "Cells from the lining of the urinary tract or skin.",
        "Higher counts often mean skin cells got into the sample, and can sometimes be seen with inflammation.",
    ),
    urine(
        "urine_casts", "Urine Casts", "casts|cast|urine casts|hyaline casts|granular casts",
        "Tiny tube-shaped particles formed in the kidneys.",
        "Some casts can be seen after exercise or when dehydrated. Others can be a sign of a kidney condition.",
    ),
    urine(
        "urine_crystals", "Urine Crystals", "crystals|crystal|urine crystals|calcium oxalate crystals",
        "Small solid particles formed from minerals in urine.",
        "Crystals are common in concentrated urine. Some types are linked to kidney stones.",
    ),
    urine(
        "urine_bacteria", "Urine Bacteria", "bacteria|urine bacteria",
        "Bacteria seen in urine under a microscope.",
        "Bacteria can be a sign of infection, or can get into the sample from the skin.",
    ),
    urine(
        "urine_yeast", "Urine Yeast Cells", "yeast|yeast cells|budding yeast|budding yeast cells|urine yeast",
        "Yeast seen in urine under a microscope.",
        "Yeast can be a sign of a fungal infection, or can get into the sample from the skin.",
    ),
)

/**
 * Names that mean something else in a blood test. In the urine part of a report "Glucose  Nil" is
 * sugar in the urine, not blood sugar.
 */
internal val urineNames: List<Pair<List<String>, String>> = listOf(
    "urine_protein" to "protein|proteins|albumin",
    "urine_glucose" to "glucose|sugar|reducing sugar",
    "urine_bilirubin" to "bilirubin",
    "urine_blood" to "blood|hemoglobin|haemoglobin",
    "urine_rbc" to "rbc|rbcs|red blood cells|red blood cell|red cells|erythrocytes",
    "urine_pus_cells" to "wbc|wbcs|white blood cells|white blood cell",
    "urine_leukocytes" to "leukocytes|leucocytes|leukocyte|leucocyte",
).flatMap { (key, names) -> names.split('|').map { it.split(' ') to key } }.sortedByDescending { it.first.size }

/** Counted per microscope field, so "2-3" is a result and not a range. */
internal val countedInFields = setOf("urine_pus_cells", "urine_rbc", "urine_epithelial", "urine_casts", "urine_crystals")

internal val infectionTests: List<ParameterDefinition> = listOf(
    infection(
        "hbsag", "HBsAg (Hepatitis B)",
        "hbsag|hbs ag|hepatitis b surface antigen|hepatitis b surface antigen hbsag|hbsag hepatitis b surface antigen|australia antigen|hepatitis b antigen",
        "Part of the hepatitis B virus. It is used to look for a current hepatitis B infection.",
    ),
    infection(
        "anti_hbs", "Anti-HBs (Hepatitis B)",
        "anti hbs|anti hbsag|hbsab|hepatitis b surface antibody|hepatitis b surface antibody anti hbs|anti hbs antibody|anti hbs titre|anti hbs titer",
        "Antibodies that protect against hepatitis B.", PAST_OR_VACCINE, NO_PROTECTION,
    ),
    infection(
        "anti_hbc", "Anti-HBc (Hepatitis B)", "anti hbc|anti hbc total|hbcab|hepatitis b core antibody|hepatitis b core antibody total|anti hbc antibody",
        "Antibodies made after contact with the hepatitis B virus. A vaccine doesn't cause them.",
    ),
    infection(
        "hbeag", "HBeAg (Hepatitis B)", "hbeag|hbe ag|hepatitis b e antigen|hepatitis b envelope antigen",
        "Part of the hepatitis B virus, used to follow a known infection.",
    ),
    infection(
        "anti_hcv", "Anti-HCV (Hepatitis C)",
        "anti hcv|hcv|hcv antibody|hcv antibodies|hepatitis c antibody|hepatitis c virus antibody|hepatitis c|hepatitis c virus|anti hcv antibody|anti hcv antibodies|hcv ab|hepatitis c antibody anti hcv",
        "Antibodies made after contact with the hepatitis C virus.",
        "A positive result shows contact with the virus at some time, not whether it is still there. A second test (HCV RNA) is used to check.",
    ),
    infection(
        "hav_igm", "Hepatitis A IgM", "hepatitis a igm|hav igm|anti hav igm|igm anti hav|hepatitis a virus igm|hepatitis a antibody igm",
        "Antibodies made early in a hepatitis A infection.",
    ),
    infection(
        "hev_igm", "Hepatitis E IgM", "hepatitis e igm|hev igm|anti hev igm|igm anti hev|hepatitis e virus igm|hepatitis e antibody igm",
        "Antibodies made early in a hepatitis E infection.",
    ),
    infection(
        "hiv", "HIV Screening",
        "hiv|hiv 1 2|hiv 1 and 2|hiv i ii|hiv i and ii|hiv 1 2 antibody|hiv 1 and 2 antibody|hiv 1 and 2 antibodies|hiv i and ii antibody|hiv i and ii antibodies|hiv i ii antibody|hiv 1 2 antibodies|anti hiv|anti hiv 1 2|anti hiv 1 and 2|anti hiv i ii|hiv antibody|hiv screening|hiv combo|hiv ag ab|hiv 1 2 ag ab|hiv 1 2 combo|human immunodeficiency virus",
        "Looks for signs of the human immunodeficiency virus.",
        "A reactive screening test is not a diagnosis. It must be confirmed with other tests, and effective treatment is available.",
        "A non-reactive result makes HIV unlikely, but an infection in the last few weeks can be missed.",
    ),
    infection(
        "vdrl", "VDRL / RPR (Syphilis)", "vdrl|rpr|vdrl rpr|rpr vdrl|vdrl test|rapid plasma reagin|vdrl qualitative|rpr qualitative",
        "A screening test for syphilis.",
        "A reactive result can mean syphilis, but can also be seen in pregnancy and with other illnesses. A second test is needed.",
    ),
    infection(
        "tpha", "TPHA (Syphilis)", "tpha|treponema pallidum antibody|treponema pallidum antibodies|treponema pallidum|syphilis antibody|syphilis",
        "Antibodies against the bacteria that cause syphilis.",
        "A positive result can mean a current or past syphilis infection. It often stays positive after treatment.",
    ),
    infection(
        "dengue_ns1", "Dengue NS1 Antigen", "dengue ns1|dengue ns1 antigen|dengue ns1 ag|ns1 antigen|dengue antigen|dengue antigen ns1|dengue virus ns1 antigen",
        "Part of the dengue virus, found in the first days of illness.",
        "A positive result can mean a current dengue infection. Stay in contact with a doctor, because dengue can get worse as the fever goes down.",
    ),
    infection(
        "dengue_igm", "Dengue IgM", "dengue igm|dengue igm antibody|dengue antibody igm|dengue virus igm|dengue fever igm",
        "Antibodies made about a week into a dengue infection.",
        "A positive result can mean a current or recent dengue infection.",
    ),
    infection(
        "dengue_igg", "Dengue IgG", "dengue igg|dengue igg antibody|dengue antibody igg|dengue virus igg|dengue fever igg",
        "Antibodies that stay in the blood after a dengue infection.",
        "A positive result can mean a past dengue infection, or a second one.",
    ),
    infection(
        "malaria_antigen", "Malaria Antigen", "malaria antigen|malarial antigen|malaria rapid test|malaria card test|malaria antigen test|malaria",
        "Parts of the malaria parasite in the blood.",
        "A positive result can mean malaria. It needs prompt treatment, so contact a doctor right away.",
        "A negative result makes malaria less likely. If fever continues, doctors often repeat the test.",
    ),
    infection(
        "malaria_parasite", "Malaria Parasite (Smear)", "malaria parasite|malarial parasite|malaria parasites|malarial parasites|mp smear|malaria parasite smear|smear for malaria parasite|smear for malarial parasite",
        "A search for malaria parasites in a drop of blood under a microscope.",
        "A positive result can mean malaria. It needs prompt treatment, so contact a doctor right away.",
        "A negative result makes malaria less likely. If fever continues, doctors often repeat the test.",
    ),
    infection("plasmodium_falciparum", "Plasmodium falciparum", "plasmodium falciparum|p falciparum|pf antigen|malaria pf|malaria p falciparum",
        "The parasite that causes the most serious form of malaria.",
        "A positive result can mean malaria. It needs prompt treatment, so contact a doctor right away."),
    infection("plasmodium_vivax", "Plasmodium vivax", "plasmodium vivax|p vivax|pv antigen|malaria pv|malaria p vivax",
        "A parasite that causes malaria.",
        "A positive result can mean malaria. It needs prompt treatment, so contact a doctor right away."),
    infection("typhoid_igm", "Typhoid IgM", "typhoid igm|typhi dot igm|typhidot igm|salmonella typhi igm|s typhi igm",
        "Antibodies made early in typhoid fever.", "A positive result can mean a current or recent typhoid infection. A blood culture is more reliable."),
    infection("typhoid_igg", "Typhoid IgG", "typhoid igg|typhi dot igg|typhidot igg|salmonella typhi igg|s typhi igg",
        "Antibodies that stay in the blood after typhoid fever.", "A positive result can mean a past or current typhoid infection, or a vaccine."),
    infection("chikungunya_igm", "Chikungunya IgM", "chikungunya igm|chikungunya antibody igm|chikungunya|chikungunya igm antibody",
        "Antibodies made early in a chikungunya infection."),
    infection("leptospira_igm", "Leptospira IgM", "leptospira igm|leptospira antibody igm|leptospirosis igm|leptospira",
        "Antibodies made in an infection caught from water or soil touched by animals."),
    infection("scrub_typhus_igm", "Scrub Typhus IgM", "scrub typhus igm|scrub typhus|scrub typhus antibody igm|orientia tsutsugamushi igm",
        "Antibodies made in an infection spread by mites."),
    infection("covid_antigen", "COVID-19 Antigen", "covid 19 antigen|covid antigen|sars cov 2 antigen|covid 19 rapid antigen|covid 19 antigen test|covid 19 rapid antigen test",
        "Parts of the virus that causes COVID-19."),
    infection("covid_pcr", "COVID-19 PCR", "covid 19 rt pcr|covid 19 pcr|sars cov 2 rt pcr|sars cov 2 pcr|sars cov 2 rna|sars cov 2|covid 19",
        "Genetic material of the virus that causes COVID-19.",
        "A detected result can mean a current infection. The test can also stay positive for weeks after recovery."),
    infection("influenza_a", "Influenza A", "influenza a|influenza a antigen|flu a|influenza a virus|influenza a rna", "Looks for one of the common flu viruses."),
    infection("influenza_b", "Influenza B", "influenza b|influenza b antigen|flu b|influenza b virus|influenza b rna", "Looks for one of the common flu viruses."),
    infection("h_pylori", "H. pylori", "h pylori|helicobacter pylori|h pylori antigen|helicobacter pylori antigen|h pylori antibody|h pylori igg|helicobacter pylori igg|h pylori stool antigen",
        "Looks for a stomach bacterium that can cause ulcers.",
        "A positive result can mean a current infection. Antibody tests can also stay positive after treatment."),
    infection("tb_igra", "TB (IGRA)", "tb gold|quantiferon tb gold|quantiferon|igra|tb igra|quantiferon tb|quantiferon tb gold plus|tb quantiferon",
        "Shows whether the immune system has met tuberculosis bacteria.",
        "A positive result can mean a sleeping or active tuberculosis infection. More tests are needed to tell them apart."),
    infection("toxoplasma_igg", "Toxoplasma IgG", "toxoplasma igg|toxoplasma gondii igg|toxo igg|toxoplasma antibody igg",
        "Antibodies that stay in the blood after a toxoplasma infection.", "A positive result usually means a past infection.",
        "A negative result usually means no past infection. In pregnancy, ask your doctor how to avoid one."),
    infection("toxoplasma_igm", "Toxoplasma IgM", "toxoplasma igm|toxoplasma gondii igm|toxo igm|toxoplasma antibody igm",
        "Antibodies made early in a toxoplasma infection.",
        "A positive result can mean a recent infection, but can stay positive for a long time. In pregnancy, talk to your doctor soon."),
    infection("rubella_igg", "Rubella IgG", "rubella igg|rubella antibody igg|rubella virus igg|german measles igg",
        "Antibodies that protect against rubella (German measles).", PAST_OR_VACCINE, NO_PROTECTION),
    infection("rubella_igm", "Rubella IgM", "rubella igm|rubella antibody igm|rubella virus igm|german measles igm",
        "Antibodies made early in a rubella infection.",
        "A positive result can mean a recent infection, but false positives are common. In pregnancy, talk to your doctor soon."),
    infection("cmv_igg", "CMV IgG", "cmv igg|cytomegalovirus igg|cytomegalovirus antibody igg|cytomegalovirus cmv igg",
        "Antibodies that stay in the blood after a cytomegalovirus infection.", "A positive result usually means a past infection, which is very common."),
    infection("cmv_igm", "CMV IgM", "cmv igm|cytomegalovirus igm|cytomegalovirus antibody igm|cytomegalovirus cmv igm",
        "Antibodies made early in a cytomegalovirus infection.",
        "A positive result can mean a recent infection, but false positives are common. In pregnancy, talk to your doctor soon."),
)

/** Other tests that laboratories report as either a word or a number. */
private val wordedTests = setOf(
    "crp", "rheumatoid_factor", "aso", "anti_ccp", "beta_hcg", "troponin_i", "troponin_t", "ana", "anti_dsdna", "ttg_iga",
    "hla_b27", "g6pd", "pregnancy_urine",
)

internal val ParameterDefinition.allowsWords: Boolean
    get() = category == ParameterCategory.URINE || category == ParameterCategory.INFECTION || key in wordedTests
