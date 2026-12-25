package com.example.mediscanai.domain

import com.example.mediscanai.domain.analysis.StatusEvaluator
import com.example.mediscanai.domain.catalog.ParameterCatalog
import com.example.mediscanai.domain.model.ExtractedParameter
import com.example.mediscanai.domain.model.ParameterStatus
import com.example.mediscanai.domain.model.ReferenceRange
import com.example.mediscanai.domain.model.ReviewReason
import com.example.mediscanai.domain.model.ValueQualifier
import com.example.mediscanai.domain.parsing.LabRowParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabRowParserTest {
    private val parser = LabRowParser(StatusEvaluator())

    private fun one(vararg rows: String): ExtractedParameter = parser.parse(rows.toList()).single()

    private fun check(row: String, key: String, value: Double, unit: String, low: Double?, high: Double?) {
        val p = one(row)
        assertEquals(row, key, p.key)
        assertEquals(row, value, p.value, 0.0)
        assertEquals(row, unit, p.unit)
        assertEquals(row, low, p.range?.low)
        assertEquals(row, high, p.range?.high)
        assertEquals(row, emptySet<ReviewReason>(), p.reviewReasons)
    }

    @Test fun `reads common row layouts`() {
        check("Hemoglobin  11.2  g/dL  13.0 - 17.0", "hemoglobin", 11.2, "g/dL", 13.0, 17.0)
        check("Haemoglobin (Hb)  11.2  13.0-17.0  gm/dl", "hemoglobin", 11.2, "g/dL", 13.0, 17.0)
        check("1. Total WBC Count  7,500  cells/cumm  4,000 - 11,000", "wbc", 7500.0, "/µL", 4000.0, 11000.0)
        check("Platelet Count  250  10^3/µL  150 - 450", "platelets", 250.0, "10^3/µL", 150.0, 450.0)
        check("Platelet Count  2.5  lakhs/cumm  1.5 to 4.5", "platelets", 2.5, "lakh/µL", 1.5, 4.5)
        check("Platelets | 2,50,000 | /cumm | 1,50,000 - 4,50,000", "platelets", 250000.0, "/µL", 150000.0, 450000.0)
        check("RBC Count  4.51  x10^6/uL  4.5–5.5", "rbc", 4.51, "10^6/µL", 4.5, 5.5)
        check("S. Creatinine  0.9 mg/dL (0.7 - 1.3)", "creatinine", 0.9, "mg/dL", 0.7, 1.3)
        check("Albumin  42  g/L  35 - 50", "albumin", 42.0, "g/L", 35.0, 50.0)
        check("MCV  88.1  fL  83 - 101", "mcv", 88.1, "fL", 83.0, 101.0)
        check("MCH  29.4  pg  27 - 32", "mch", 29.4, "pg", 27.0, 32.0)
        check("TSH (3rd Generation)  2.31  µIU/mL  0.4 - 4.0", "tsh", 2.31, "µIU/mL", 0.4, 4.0)
        check("SGPT (ALT)  80  U/L  Up to 40", "alt", 80.0, "U/L", null, 40.0)
        check("S.G.O.T  30  IU/L  < 35", "ast", 30.0, "U/L", null, 35.0)
        check("HDL Cholesterol  38 mg/dL  > 40", "hdl", 38.0, "mg/dL", 40.0, null)
    }

    @Test fun `digits inside units are not values`() {
        check("eGFR  42  mL/min/1.73m2  >60", "egfr", 42.0, "mL/min/1.73m²", 60.0, null)
        check("WBC  7.5  10*9/L  4.0 - 10.0", "wbc", 7.5, "10^9/L", 4.0, 10.0)
        check("Platelet Count  250  103/uL  150 - 450", "platelets", 250.0, "10^3/µL", 150.0, 450.0)
    }

    @Test fun `tolerates typical OCR mistakes in units and flags unreadable ones`() {
        check("Total WBC Count  7,500  fcumm  4,000 - 11,000", "wbc", 7500.0, "/µL", 4000.0, 11000.0)
        check("SGPT (ALT)  80  UL  Up to 40", "alt", 80.0, "U/L", null, 40.0)
        check("VLDL Cholesterol  24  mgldL  <30", "vldl", 24.0, "mg/dL", null, 30.0)
        check("C-Reactive Protein  3.1  mglL  < 5.0", "crp", 3.1, "mg/L", null, 5.0)
        check("Ferritin  9  ng/m  13- 150", "ferritin", 9.0, "ng/mL", 13.0, 150.0)
        check("TSH  2.31  ulU/mL  0.4 - 4.0", "tsh", 2.31, "µIU/mL", 0.4, 4.0)
        assertEquals(setOf(ReviewReason.UNIT_UNCLEAR), one("Urea  28  rnq/dl  15 - 40").reviewReasons)
        assertEquals(emptySet<ReviewReason>(), one("Urea  28  High  15 - 20").reviewReasons)
        assertEquals(emptySet<ReviewReason>(), one("Urea  28  Up to 40").reviewReasons)
    }

    @Test fun `does not confuse similar tests`() {
        check("HbA1c  7.8  %  4.0 - 5.6", "hba1c", 7.8, "%", 4.0, 5.6)
        check("Glycosylated Hemoglobin (HbA1c)  7.8 %  4.0 - 5.6", "hba1c", 7.8, "%", 4.0, 5.6)
        check("Mean Corpuscular Hemoglobin  29  pg  27 - 32", "mch", 29.0, "pg", 27.0, 32.0)
        check("Blood Urea Nitrogen  14  mg/dL  7 - 20", "bun", 14.0, "mg/dL", 7.0, 20.0)
        check("Blood Urea  28  mg/dL  15 - 40", "urea", 28.0, "mg/dL", 15.0, 40.0)
        check("Non HDL Cholesterol  120  mg/dL  0 - 130", "non_hdl", 120.0, "mg/dL", 0.0, 130.0)
        check("Free T4  1.2  ng/dL  0.8 - 1.8", "ft4", 1.2, "ng/dL", 0.8, 1.8)
        check("Bilirubin Direct  0.2  mg/dL  0.0 - 0.3", "bilirubin_direct", 0.2, "mg/dL", 0.0, 0.3)
        check("Glucose, 2 hr Post Prandial  180  mg/dL  70 - 140", "glucose_pp", 180.0, "mg/dL", 70.0, 140.0)
        check("Glucose - Fasting  92  mg/dL  70 - 99", "glucose_fasting", 92.0, "mg/dL", 70.0, 99.0)
        listOf(
            "Creatinine Clearance 90 mL/min", "TSH Receptor Antibody 1.1", "Patient Name  Hb Singh 45 years",
            "Cholesterol is a fatty substance found in 100 foods",
        ).forEach { assertEquals(it, emptyList<ExtractedParameter>(), parser.parse(listOf(it))) }
    }

    @Test fun `reads vitamins and electrolytes`() {
        check("Sodium (Na+)  140  mmol/L  136 - 145", "sodium", 140.0, "mmol/L", 136.0, 145.0)
        check("Serum Sodium  132  mEq/L  135 - 145", "sodium", 132.0, "mEq/L", 135.0, 145.0)
        check("POTASSIUM, SERUM  4.2  mEq/L  3.5 - 5.1", "potassium", 4.2, "mEq/L", 3.5, 5.1)
        check("Potassium (K+)  5.6  mmol/L  3.5 - 5.1", "potassium", 5.6, "mmol/L", 3.5, 5.1)
        check("Vitamin B12  310  pg/mL  200 - 900", "vitamin_b12", 310.0, "pg/mL", 200.0, 900.0)
        check("VITAMIN B-12, SERUM  150  pg/mL  211 - 911", "vitamin_b12", 150.0, "pg/mL", 211.0, 911.0)
        check("Vitamin B12 (Cyanocobalamin)  310  pmol/L  148 - 660", "vitamin_b12", 310.0, "pmol/L", 148.0, 660.0)
        listOf(
            "Vitamin D", "25-Hydroxy Vitamin D", "25 - OH Vitamin D (Total)", "25(OH) Vitamin D", "Vitamin D (25-OH)",
            "VITAMIN D, 25 - HYDROXY, SERUM", "Vitamin D Total (25 Hydroxy)", "Vitamin D 25-Hydroxy (25 OH Vit D)", "25-Hydroxyvitamin D",
        ).forEach { check("$it  18.4  ng/mL  30 - 100", "vitamin_d", 18.4, "ng/mL", 30.0, 100.0) }

        val tiers = one("Vitamin D  18.4  ng/mL  Deficient: < 20  Insufficient: 20 - 29  Sufficient: 30 - 100")
        assertEquals(18.4, tiers.value, 0.0)
        assertEquals(ReferenceRange(30.0, 100.0), tiers.range)

        listOf(
            "1,25-Dihydroxy Vitamin D  45  pg/mL  20 - 80", "Vitamin D 1,25 Dihydroxy  45  pg/mL  20 - 80",
            "Sodium Fluoride Plasma  2  mL", "Sodium, Urine  80  mmol/L  40 - 220", "Urine Potassium  40  mmol/L  25 - 125",
        ).forEach { row -> assertTrue(row, parser.parse(listOf(row)).none { it.key != null }) }
        assertEquals(listOf("Vitamin D (25-OH)"), parser.parseReport(listOf("25-Hydroxy Vitamin D  ng/mL  30 - 100")).withoutResult)
    }

    @Test fun `reads less common tests`() {
        check("Neutrophils  60  %  40 - 80", "neutrophils", 60.0, "%", 40.0, 80.0)
        check("Neutrophils  4.2  10^3/uL  2.0 - 7.0", "neutrophils_abs", 4.2, "10^3/µL", 2.0, 7.0)
        check("Absolute Eosinophil Count  320  /cumm  20 - 500", "eosinophils_abs", 320.0, "/µL", 20.0, 500.0)
        check("ESR (Westergren)  12  mm/1st hr  0 - 15", "esr", 12.0, "mm/hr", 0.0, 15.0)
        check("C-Reactive Protein (CRP)  3.1  mg/L  < 5.0", "crp", 3.1, "mg/L", null, 5.0)
        check("C-Reactive Protein, High Sensitivity  0.8  mg/L  < 1.0", "hs_crp", 0.8, "mg/L", null, 1.0)
        check("Prothrombin Time  12.5  seconds  11.0 - 13.5", "pt", 12.5, "sec", 11.0, 13.5)
        check("INR  1.05  0.8 - 1.2", "inr", 1.05, "", 0.8, 1.2)
        check("Cholesterol/HDL Ratio  4.2  < 5.0", "chol_hdl_ratio", 4.2, "", null, 5.0)
        check("Albumin / Globulin Ratio  1.5  1.0 - 2.0", "ag_ratio", 1.5, "", 1.0, 2.0)
        check("SGOT/SGPT Ratio  0.9  0.7 - 1.4", "ast_alt_ratio", 0.9, "", 0.7, 1.4)
        check("Creatine Kinase  120  U/L  30 - 200", "ck", 120.0, "U/L", 30.0, 200.0)
        check("Total Iron Binding Capacity (TIBC)  320  ug/dL  250 - 450", "tibc", 320.0, "µg/dL", 250.0, 450.0)
        check("Transferrin Saturation  28  %  20 - 50", "transferrin_saturation", 28.0, "%", 20.0, 50.0)
        check("Calcium, Total  9.4  mg/dL  8.6 - 10.2", "calcium", 9.4, "mg/dL", 8.6, 10.2)
        check("Magnesium  2.0  mg/dL  1.7 - 2.4", "magnesium", 2.0, "mg/dL", 1.7, 2.4)
        check("CA 125  18  U/mL  0 - 35", "ca_125", 18.0, "U/mL", 0.0, 35.0)
        check("CA 19-9  12  U/mL  0 - 37", "ca_19_9", 12.0, "U/mL", 0.0, 37.0)
        check("Prolactin  14.2  ng/mL  4.0 - 15.2", "prolactin", 14.2, "ng/mL", 4.0, 15.2)
        check("FSH  6.1  mIU/mL  1.5 - 12.4", "fsh", 6.1, "mIU/mL", 1.5, 12.4)
        check("Anti TPO Antibody  9  IU/mL  0 - 34", "anti_tpo", 9.0, "IU/mL", 0.0, 34.0)
        check("Urine Albumin Creatinine Ratio  12  mg/g  0 - 30", "uacr", 12.0, "mg/g", 0.0, 30.0)
        check("Alkaline Phosphatase  80  U/L  40 - 129", "alp", 80.0, "U/L", 40.0, 129.0)
    }

    @Test fun `unlisted tests keep their printed name and must be confirmed`() {
        fun unlisted(row: String, name: String, value: Double) {
            val p = one(row)
            assertNull(row, p.key)
            assertEquals(name, p.name)
            assertEquals(row, value, p.value, 0.0)
            assertEquals(row, setOf(ReviewReason.UNLISTED_TEST), p.reviewReasons)
        }
        unlisted("Ceruloplasmin  28  mg/dL  20 - 60", "Ceruloplasmin", 28.0)
        unlisted("4. Aldolase 5.1 U/L 1.0 - 7.5", "Aldolase", 5.1)
        unlisted("Sodium, Urine  80  mmol/L  40 - 220", "Sodium, Urine", 80.0)
        val two = parser.parse(listOf("Ceruloplasmin  28  mg/dL  20 - 60", "Aldolase  5.1  U/L  1.0 - 7.5"))
        assertTrue(two.none { ReviewReason.DUPLICATE in it.reviewReasons })
        listOf(
            "Age  25  Years", "Borderline  5.9  %  5.7 - 6.4", "Page 1 of 6", "Reference Range  10  mg/dL  5 - 20",
            "Ceruloplasmin  mg/dL  20 - 60", "Ceruloplasmin  28", "Ceruloplasmin  28  mg/dL", "Collected  23/7/2024  6:39:00AM",
            "Drink  2  L  1 - 3 of water in the day", "Extreme (B)  >=30  >=60  <30  <60",
        ).forEach { assertEquals(it, emptyList<ExtractedParameter>(), parser.parse(listOf(it))) }
    }

    @Test fun `every alias belongs to one test and finds it`() {
        val owners = ParameterCatalog.all.flatMap { d -> d.aliases.map { it to d.key } }.groupBy({ it.first }, { it.second })
        assertEquals(emptyMap<String, List<String>>(), owners.filterValues { it.distinct().size > 1 })
        assertEquals(ParameterCatalog.all.size, ParameterCatalog.all.map { it.key }.distinct().size)
        ParameterCatalog.all.forEach { d -> d.aliases.forEach { assertEquals(it, d.key, ParameterCatalog.findByName(it)?.key) } }
    }

    private fun checkText(row: String, key: String, text: String, expected: String?, vararg reasons: ReviewReason) {
        val p = one(row)
        assertEquals(row, listOf(key, text, expected), listOf(p.key, p.textValue, p.expectedText))
        assertEquals(row, reasons.toSet(), p.reviewReasons)
    }

    @Test fun `reads worded results`() {
        checkText("HBsAg  Non Reactive  Non Reactive", "hbsag", "Non-reactive", "Non-reactive")
        checkText("Hepatitis B Surface Antigen (HBsAg)  NEGATIVE  Negative", "hbsag", "Negative", "Negative")
        checkText("HIV 1 & 2 Antibody (Rapid Card Test)  Non-Reactive  Non-Reactive", "hiv", "Non-reactive", "Non-reactive")
        checkText("HIV I and II Antibodies  NonReactive", "hiv", "Non-reactive", null)
        checkText("Dengue NS1 Antigen  Positive  Negative", "dengue_ns1", "Positive", "Negative", ReviewReason.NOT_AS_EXPECTED)
        checkText("Dengue IgG Antibody  Not Detected  Not Detected", "dengue_igg", "Not detected", "Not detected")
        checkText("Malaria Parasite Smear  Not Seen", "malaria_parasite", "Not seen", null)
        checkText("VDRL  Negative (-ve)", "vdrl", "Negative", null)
        checkText("Anti HCV  Non Reactive  0.12", "anti_hcv", "Non-reactive", null, ReviewReason.MULTIPLE_VALUES)
        checkText("C-Reactive Protein (CRP)  Negative  Negative", "crp", "Negative", "Negative")
        check("Anti HCV  0.05  S/CO  < 1.0", "anti_hcv", 0.05, "S/CO", null, 1.0)
        check("Anti HBs  120  mIU/mL  > 10", "anti_hbs", 120.0, "mIU/mL", 10.0, null)
        val next = one("HBsAg", "Non Reactive")
        assertEquals("Non-reactive", next.textValue)
        assertEquals(setOf(ReviewReason.VALUE_ON_NEXT_LINE), next.reviewReasons)
        val split = one("HBsAg  Non", "Reactive")
        assertEquals("Non-reactive", split.textValue)
    }

    @Test fun `a misread or missing word never turns a negative result into a positive one`() {
        listOf(
            "HBsAg  N0n Reactive", "HBsAg  Nan Reactive", "HIV  Mon-Reactive  Non-Reactive", "HBsAg  N0t Detected", "HBsAg  Reactive / Non Reactive",
            "HBsAg  Negative: < 0.9", "HIV positive people should talk to their doctor", "HBsAg confirmatory  Positive",
            "A negative test does not rule out infection", "Blood Group  B Positive", "Rh Factor  Positive", "Dengue IgG & IgM  Negative",
            "TSH  Negative",
        ).forEach { row -> assertEquals(row, emptyList<String?>(), parser.parse(listOf(row)).map { it.textValue }.filterNotNull()) }
    }

    @Test fun `reads a urine report without mixing it up with blood tests`() {
        val report = parser.parse(
            listOf(
                "Hemoglobin  13.2  g/dL  13.0 - 17.0", "Glucose  92  mg/dL  70 - 140", "Protein  7.1  g/dL  6.0 - 8.0",
                "URINE ROUTINE EXAMINATION", "pH  6.0  5.0 - 8.0", "Specific Gravity  1.015  1.005 - 1.030", "Protein  Trace  Negative",
                "Glucose  Nil  Nil", "Ketones  Negative  Negative", "Bilirubin  Negative  Negative", "Urobilinogen  Normal  Normal",
                "Blood  1+  Negative", "Nitrite  Negative  Negative", "Pus Cells  2-3  /hpf  0-5", "RBC  Nil  /hpf  0-2",
                "Epithelial Cells  4  /HPF  0 - 5", "Casts  Absent  Absent",
                "COMPLETE BLOOD COUNT", "RBC  4.51  10^6/uL  4.5 - 5.5",
            ),
        )
        assertEquals(
            listOf(
                "hemoglobin", "glucose_random", null, "urine_ph", "urine_specific_gravity", "urine_protein", "urine_glucose", "urine_ketones",
                "urine_bilirubin", "urine_urobilinogen", "urine_blood", "urine_nitrite", "urine_pus_cells", "urine_rbc", "urine_epithelial",
                "urine_casts", "rbc",
            ),
            report.map { it.key },
        )
        val pus = report.first { it.key == "urine_pus_cells" }
        assertEquals(listOf("2-3", "/hpf", ReferenceRange(0.0, 5.0)), listOf(pus.textValue, pus.unit, pus.range))
        assertEquals(emptySet<ReviewReason>(), pus.reviewReasons)
        assertEquals(ReferenceRange(0.0, 2.0), report.first { it.key == "urine_rbc" }.range)
        assertEquals("1+", report.first { it.key == "urine_blood" }.textValue)

        check("Urine Glucose 15 mg/dL", "urine_glucose", 15.0, "mg/dL", null, null)
        checkText("Glucose, Urine  Negative", "urine_glucose", "Negative", null)
        // Blood gas, stool and empty rows.
        assertTrue(parser.parse(listOf("ARTERIAL BLOOD GAS", "pH  7.38  7.35 - 7.45")).none { it.key != null })
        assertTrue(parser.parse(listOf("STOOL EXAMINATION", "Pus Cells  2-3  /hpf", "Occult Blood  Positive")).isEmpty())
        assertEquals(listOf("Urine Pus Cells"), parser.parseReport(listOf("Urine", "Pus Cells  /hpf  0-5")).withoutResult)
    }

    @Test fun `unlisted worded tests need an expected result and must be confirmed`() {
        val p = one("Brucella Antibody  Negative  Negative")
        assertNull(p.key)
        assertEquals(listOf("Brucella Antibody", "Negative", "Negative"), listOf(p.name, p.textValue, p.expectedText))
        assertEquals(setOf(ReviewReason.UNLISTED_TEST), p.reviewReasons)
        listOf("Brucella Antibody  Negative", "Result  Negative  Negative", "Interpretation  Positive  Negative")
            .forEach { assertEquals(it, emptyList<ExtractedParameter>(), parser.parse(listOf(it))) }
    }

    @Test fun `reads specialist tests`() {
        check("Protein C Activity  95  %  70 - 140", "protein_c", 95.0, "%", 70.0, 140.0)
        check("Vitamin B6  12  ng/mL  5 - 50", "vitamin_b6", 12.0, "ng/mL", 5.0, 50.0)
        check("Vitamin B1  80  nmol/L  70 - 180", "vitamin_b1", 80.0, "nmol/L", 70.0, 180.0)
        check("CA 72-4  3.1  U/mL  0 - 6.9", "ca_72_4", 3.1, "U/mL", 0.0, 6.9)
        check("CYFRA 21-1  1.8  ng/mL  < 3.3", "cyfra_21_1", 1.8, "ng/mL", null, 3.3)
        check("Immunoglobulin A (IgA)  210  mg/dL  70 - 400", "iga", 210.0, "mg/dL", 70.0, 400.0)
        check("17-OH Progesterone  1.1  ng/mL  0.2 - 1.7", "ohp_17", 1.1, "ng/mL", 0.2, 1.7)
        check("Urine Protein Creatinine Ratio  0.12  0 - 0.2", "upcr", 0.12, "", 0.0, 0.2)
        check("Serum Osmolality  290  mOsm/kg  275 - 295", "osmolality", 290.0, "mOsm/kg", 275.0, 295.0)
    }

    @Test fun `reads flags`() {
        assertEquals(ParameterStatus.LOW, one("Hemoglobin  11.2 L  g/dL  13.0 - 17.0").labFlag)
        assertEquals(ParameterStatus.LOW, one("Hemoglobin  L 11.2  g/dL  13.0 - 17.0").labFlag)
        assertEquals(ParameterStatus.HIGH, one("Urea  58  High  mg/dL  15 - 40").labFlag)
        val spelled = one("Hemoglobin  11.2  Low  13.0 - 17.0  g/dL")
        assertEquals(ParameterStatus.LOW, spelled.labFlag)
        assertEquals(ReferenceRange(13.0, 17.0), spelled.range)
        assertNull(one("Albumin  42  g/L  35 - 50").labFlag)
        val conflict = one("Hemoglobin  14.0 L  g/dL  13.0 - 17.0")
        assertTrue(ReviewReason.FLAG_CONFLICT in conflict.reviewReasons)
    }

    @Test fun `uses only the tier the lab calls normal`() {
        val p = one("Total Cholesterol  240 mg/dL  Desirable: <200  Borderline: 200-239  High: >=240")
        assertEquals(240.0, p.value, 0.0)
        assertEquals(ReferenceRange(high = 200.0, highInclusive = false), p.range)
        assertNull(p.labFlag)

        val next = one("LDL Cholesterol  160  mg/dL", "Optimal: < 100", "High: 160 - 189")
        assertEquals(100.0, next.range?.high)

        val a1c = one("HbA1c  6.0 %  Non-diabetic: < 5.7  Prediabetic: 5.7 - 6.4  Diabetic: >= 6.5")
        assertEquals(5.7, a1c.range?.high)
    }

    @Test fun `never guesses a range that depends on the patient or a risk tier`() {
        val sex = one("Hemoglobin  12.5  g/dL  M: 13.0 - 17.0  F: 12.0 - 15.0")
        assertEquals(12.5, sex.value, 0.0)
        assertNull(sex.range)
        assertTrue(ReviewReason.RANGE_UNCLEAR in sex.reviewReasons)

        val risk = one("HbA1c  6.0 %  Diabetic: > 6.5")
        assertNull(risk.range)
        assertTrue(ReviewReason.RANGE_UNCLEAR in risk.reviewReasons)
    }

    @Test fun `results beyond the measurable limit`() {
        val p = one("TSH  <0.01  uIU/mL  0.4 - 4.0")
        assertEquals(ValueQualifier.LESS_THAN, p.qualifier)
        assertEquals(0.01, p.value, 0.0)
        assertEquals(ReferenceRange(0.4, 4.0), p.range)

        val alone = one("TSH  <0.01  uIU/mL")
        assertEquals(ValueQualifier.LESS_THAN, alone.qualifier)
        assertNull(alone.range)
        assertTrue(ReviewReason.RANGE_UNCLEAR in alone.reviewReasons)
    }

    @Test fun `an empty result column is reported, never filled from the range`() {
        val report = parser.parseReport(
            listOf(
                "Test Name  Results  Units  Bio. Ref. Interval",
                "APOLIPOPROTEIN B (Apo B)  46.00  mg/dL  46 - 174", "(Immunoturbidimetry)",
                "GLUCOSE, FASTING (F), PLASMA  mg/dL  70 - 100", "(GOD POD)",
                "CARDIO C-REACTIVE PROTEIN (hsCRP), SERUM  1.00  mg/L  <1.00",
                "LIPOPROTEIN(a); Lpla), SERUM  mgldL  <20",
                "TROPONIN- I, SERUM  HIGH SENSITIVE  4  ng/L", "(CMIA)",
                "Cholesterol  Total  mg/dL  <200", "(CHO-POD)", "HDL Cholesterol  mg/dL  >40",
                "LDL Cholesterol,Direct  mg/dL  <100", "LDL Cholesterol  mg/dL  <100.00",
                "VLDL Cholesterol  mgldL  <30",
                "HbA1c  %  4.00 - 5.60",
                "HbA1c in %  4.0-5.6  5.7-6.4  >= 6.5  <7.0",
                "TROPONIN- I, SERUM  HIGH SENSITIVE, LIPID PROFILE, BASIC, SERUM, HbA1c (GLYCOSYLATED HEMOGLOBIN),",
            ),
        )
        assertEquals(
            listOf("apo_b" to 46.0, "hs_crp" to 1.0, "troponin_i" to 4.0), report.parameters.map { it.key to it.value },
        )
        assertEquals(listOf("mg/dL", "mg/L", "ng/L"), report.parameters.map { it.unit })
        assertEquals(ReferenceRange(46.0, 174.0), report.parameters[0].range)
        assertEquals(ReferenceRange(high = 1.0, highInclusive = false), report.parameters[1].range)
        assertNull(report.parameters[2].range)
        assertTrue(report.parameters.all { it.reviewReasons.isEmpty() })
        assertEquals(
            listOf("Glucose (Fasting)", "Lipoprotein(a)", "Total Cholesterol", "HDL Cholesterol", "LDL Cholesterol", "VLDL Cholesterol", "HbA1c"),
            report.withoutResult,
        )
    }

    @Test fun `asks for review when text is ambiguous`() {
        fun reasons(vararg r: String) = one(*r).reviewReasons
        assertTrue(ReviewReason.SCALE_MISMATCH in reasons("Platelet Count  250  /uL  150000 - 450000"))
        assertTrue(ReviewReason.MULTIPLE_VALUES in reasons("Hemoglobin  11.2  12.4  g/dL  13.0 - 17.0"))
        assertTrue(ReviewReason.NAME_GUESSED in reasons("Haemoglobln  11.2  g/dL  13.0 - 17.0"))
        assertTrue(ReviewReason.VALUE_ON_NEXT_LINE in reasons("Triglycerides", "210 mg/dL  < 150"))
        val repaired = one("Hemoglobin  l3.5  g/dL  13.0 - 17.0")
        assertEquals(13.5, repaired.value, 0.0)
        assertTrue(ReviewReason.NUMBER_REPAIRED in repaired.reviewReasons)
        val chain = one("Hemoglobin  11.2 - 13.0 - 17.0")
        assertEquals(11.2, chain.value, 0.0)
        assertTrue(ReviewReason.RANGE_UNCLEAR in chain.reviewReasons)
        val twice = parser.parse(listOf("Urea 28 mg/dL 15 - 40", "Urea 58 mg/dL 15 - 40", "Urea 28 mg/dL 15 - 40"))
        assertEquals(2, twice.size)
        assertTrue(twice.all { ReviewReason.DUPLICATE in it.reviewReasons })
    }
}
