#!/usr/bin/env python3
"""Trains the on-device *report type* classifier and writes a .tflite file.

What it does : bag-of-words -> report category (blood count, lipid, liver, ...).
What it is NOT: it never sees or interprets a patient's values. Normal/High/Low is
decided by deterministic Kotlin code against the range printed by the laboratory.

DATA: training text is SYNTHETIC - assembled below from the vocabulary printed on
common lab panels, plus OCR-style noise. The accuracy printed here is therefore an
optimistic upper bound. Before relying on the classifier, evaluate it on real,
consented and de-identified reports. The app always lets the user change the type.

Usage:
    pip install numpy flatbuffers tflite tflite-runtime
    python3 tools/ml/train_report_classifier.py
"""
import json
import pathlib
import random
import re

import flatbuffers
import numpy as np
import tflite
from tflite_runtime.interpreter import Interpreter

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets/ml"
GOLDEN = ROOT / "app/src/test/resources/classifier_golden.json"
SEED = 7

# Must match domain ReportType names in Kotlin (OTHER -> "not recognised").
PANELS = {
    "BLOOD_COUNT": "hemoglobin haemoglobin hb rbc wbc leucocyte leukocyte erythrocyte platelet platelets "
                   "pcv hematocrit haematocrit mcv mch mchc rdw neutrophils neutrophil lymphocytes lymphocyte "
                   "monocytes eosinophils basophils cbc hemogram haemogram hematology haematology esr mpv",
    "LIPID": "cholesterol hdl ldl vldl triglycerides triglyceride lipid lipoprotein",
    "LIVER": "bilirubin sgot sgpt ast alt alp ggt alkaline phosphatase albumin globulin liver lft hepatic "
             "aspartate alanine transaminase aminotransferase conjugated unconjugated",
    "KIDNEY": "creatinine urea bun uric egfr gfr kidney renal kft rft sodium potassium chloride electrolytes "
              "nitrogen glomerular",
    "THYROID": "tsh t3 t4 ft3 ft4 thyroid thyroxine triiodothyronine thyrotropin tft",
    "DIABETES": "glucose sugar hba1c glycated glycosylated a1c fasting prandial postprandial diabetes diabetic "
                "prediabetic insulin eag ngsp fbs ppbs",
    "HEART": "troponin hs trop cardiac heart bnp probnp ntprobnp natriuretic ckmb mb homocysteine apolipoprotein "
             "apo myoglobin",
    "VITAMINS": "vitamin vitamins b12 cobalamin cyanocobalamin folate folic hydroxy cholecalciferol calcium "
                "phosphorus phosphate magnesium zinc copper mineral minerals selenium",
    "IRON": "iron ferritin tibc uibc transferrin saturation binding capacity",
    "HORMONES": "hormone hormones cortisol prolactin lh fsh luteinizing luteinising follicle estradiol oestradiol "
                "progesterone testosterone dhea dheas amh mullerian hcg parathyroid pth peptide",
    "INFLAMMATION": "crp reactive procalcitonin rheumatoid ra ccp citrullinated aso streptolysin ige immunoglobulin "
                    "ana antinuclear inflammation arthritis",
    "COAGULATION": "prothrombin pt inr aptt ptt thromboplastin fibrinogen dimer coagulation clotting bleeding",
    "ENZYMES": "amylase lipase ldh lactate dehydrogenase creatine kinase ck cpk pancreatic aldolase",
    "TUMOR_MARKERS": "psa prostate cea carcinoembryonic afp alpha fetoprotein ca ca125 ca19 ca15 tumor tumour "
                     "marker markers antigen",
    "URINE": "urine urinalysis urinary routine microscopy pus epithelial casts crystals ketones nitrite specific "
             "gravity colour color appearance turbidity urobilinogen microalbumin",
    "INFECTION": "dengue malaria typhoid widal hiv hbsag hcv hepatitis vdrl syphilis igg igm ns1 antibody "
                 "antibodies reactive nonreactive covid influenza culture parasite salmonella",
    "OTHER": "invoice amount tax payment due bank account order shipping price subtotal gst receipt ticket "
             "flight hotel booking agreement tenant salary menu recipe chapter school subscription",
}
LABELS = list(PANELS)
# Words that appear on any report. In the vocabulary so the model learns to ignore them.
SHARED = ("laboratory lab patient test result unit reference range interval sample serum blood plasma "
          "report total direct indirect protein ratio method normal high low collected doctor").split()
# Realistic cross-panel leakage (e.g. a glucose row on a kidney panel).
VOCAB = sorted({w for words in PANELS.values() for w in words.split()} | set(SHARED))
INDEX = {w: i for i, w in enumerate(VOCAB)}


def features(text: str) -> np.ndarray:
    """Kept in lock-step with TextFeatureExtractor.kt - checked by a golden-file test."""
    x = np.zeros(len(VOCAB), np.float32)
    for tok in re.findall(r"[a-z][a-z0-9]*", text.lower()):
        if tok in INDEX:
            x[INDEX[tok]] = 1.0
    return x


def corrupt(word: str, rng: random.Random) -> str:
    if rng.random() > 0.06 or len(word) < 3:
        return word
    i = rng.randrange(len(word))
    return word[:i] + rng.choice("il1o0ce") + word[i + 1:]


def make_sample(label: str, rng: random.Random) -> str:
    words = PANELS[label].split()
    picked = rng.sample(words, rng.randint(2, max(3, int(len(words) * 0.7))))
    if label == "OTHER":
        picked += rng.sample(SHARED, rng.randint(0, 5))
    else:
        picked += rng.sample(SHARED, rng.randint(3, 16))
        if rng.random() < 0.35:
            other = rng.choice([p for p in LABELS if p not in (label, "OTHER")])
            picked += rng.sample(PANELS[other].split(), rng.randint(1, 2))
    rng.shuffle(picked)
    return " ".join(corrupt(w, rng) for w in picked)


def dataset(n, rng):
    xs, ys = [], []
    for _ in range(n):
        for i, label in enumerate(LABELS):
            xs.append(features(make_sample(label, rng)))
            ys.append(i)
    for _ in range(n // 4):  # Nothing recognised at all -> OTHER.
        xs.append(np.zeros(len(VOCAB), np.float32))
        ys.append(LABELS.index("OTHER"))
    return np.stack(xs), np.array(ys)


def softmax(z):
    e = np.exp(z - z.max(1, keepdims=True))
    return e / e.sum(1, keepdims=True)


def train(x, y, hidden=32, epochs=60, lr=0.01, l2=1e-4, batch=64):
    rng = np.random.default_rng(SEED)
    p = [rng.normal(0, 0.1, (x.shape[1], hidden)), np.zeros(hidden),
         rng.normal(0, 0.1, (hidden, len(LABELS))), np.zeros(len(LABELS))]
    m, v, step = [np.zeros_like(a) for a in p], [np.zeros_like(a) for a in p], 0
    for _ in range(epochs):
        order = rng.permutation(len(x))
        for s in range(0, len(x), batch):
            idx = order[s:s + batch]
            xb, yb = x[idx], y[idx]
            h = np.maximum(xb @ p[0] + p[1], 0)
            d = softmax(h @ p[2] + p[3])
            d[np.arange(len(yb)), yb] -= 1
            d /= len(yb)
            dh = (d @ p[2].T) * (h > 0)
            grads = [xb.T @ dh + l2 * p[0], dh.sum(0), h.T @ d + l2 * p[2], d.sum(0)]
            step += 1
            for i, g in enumerate(grads):  # Adam
                m[i] = 0.9 * m[i] + 0.1 * g
                v[i] = 0.999 * v[i] + 0.001 * g * g
                p[i] -= lr * (m[i] / (1 - 0.9 ** step)) / (np.sqrt(v[i] / (1 - 0.999 ** step)) + 1e-8)
    return [a.astype(np.float32) for a in p]


def write_tflite(p) -> bytes:
    """Serialises FC(relu) -> FC -> SOFTMAX using the official TFLite schema."""
    b = flatbuffers.Builder(1 << 16)
    n_vocab, hidden, n_out = p[0].shape[0], p[0].shape[1], p[2].shape[1]

    def int_vec(start, values):
        start(b, len(values))
        for value in reversed(values):
            b.PrependInt32(value)
        return b.EndVector()

    def offset_vec(start, offsets):
        start(b, len(offsets))
        for o in reversed(offsets):
            b.PrependUOffsetTRelative(o)
        return b.EndVector()

    blobs = [b"", p[0].T.tobytes(), p[1].tobytes(), p[2].T.tobytes(), p[3].tobytes()]
    buffers = []
    for blob in blobs:
        data = None
        if blob:
            tflite.BufferStartDataVector(b, len(blob))  # force_align: 16 in the schema
            b.head -= len(blob)
            b.Bytes[b.head:b.head + len(blob)] = blob
            data = b.EndVector()
        tflite.BufferStart(b)
        if data:
            tflite.BufferAddData(b, data)
        buffers.append(tflite.BufferEnd(b))

    tensors = []
    for name, shape, buf in [("tokens", [1, n_vocab], 0), ("w1", [hidden, n_vocab], 1), ("b1", [hidden], 2),
                             ("hidden", [1, hidden], 0), ("w2", [n_out, hidden], 3), ("b2", [n_out], 4),
                             ("logits", [1, n_out], 0), ("probabilities", [1, n_out], 0)]:
        s, sh = b.CreateString(name), int_vec(tflite.TensorStartShapeVector, shape)
        tflite.TensorStart(b)
        tflite.TensorAddShape(b, sh)
        tflite.TensorAddType(b, tflite.TensorType.FLOAT32)
        tflite.TensorAddBuffer(b, buf)
        tflite.TensorAddName(b, s)
        tensors.append(tflite.TensorEnd(b))

    codes = []
    for op in (tflite.BuiltinOperator.FULLY_CONNECTED, tflite.BuiltinOperator.SOFTMAX):
        tflite.OperatorCodeStart(b)
        tflite.OperatorCodeAddDeprecatedBuiltinCode(b, op)
        tflite.OperatorCodeAddBuiltinCode(b, op)
        tflite.OperatorCodeAddVersion(b, 1)
        codes.append(tflite.OperatorCodeEnd(b))

    ops = []
    for code, ins, outs, act in [(0, [0, 1, 2], [3], tflite.ActivationFunctionType.RELU),
                                 (0, [3, 4, 5], [6], tflite.ActivationFunctionType.NONE), (1, [6], [7], None)]:
        if code == 0:
            tflite.FullyConnectedOptionsStart(b)
            tflite.FullyConnectedOptionsAddFusedActivationFunction(b, act)
            opt, kind = tflite.FullyConnectedOptionsEnd(b), tflite.BuiltinOptions.FullyConnectedOptions
        else:
            tflite.SoftmaxOptionsStart(b)
            tflite.SoftmaxOptionsAddBeta(b, 1.0)
            opt, kind = tflite.SoftmaxOptionsEnd(b), tflite.BuiltinOptions.SoftmaxOptions
        i, o = int_vec(tflite.OperatorStartInputsVector, ins), int_vec(tflite.OperatorStartOutputsVector, outs)
        tflite.OperatorStart(b)
        tflite.OperatorAddOpcodeIndex(b, code)
        tflite.OperatorAddInputs(b, i)
        tflite.OperatorAddOutputs(b, o)
        tflite.OperatorAddBuiltinOptionsType(b, kind)
        tflite.OperatorAddBuiltinOptions(b, opt)
        ops.append(tflite.OperatorEnd(b))

    tv, ov = offset_vec(tflite.SubGraphStartTensorsVector, tensors), offset_vec(tflite.SubGraphStartOperatorsVector, ops)
    gi, go = int_vec(tflite.SubGraphStartInputsVector, [0]), int_vec(tflite.SubGraphStartOutputsVector, [7])
    tflite.SubGraphStart(b)
    tflite.SubGraphAddTensors(b, tv)
    tflite.SubGraphAddInputs(b, gi)
    tflite.SubGraphAddOutputs(b, go)
    tflite.SubGraphAddOperators(b, ov)
    graph = tflite.SubGraphEnd(b)

    cv, gv = offset_vec(tflite.ModelStartOperatorCodesVector, codes), offset_vec(tflite.ModelStartSubgraphsVector, [graph])
    bv, desc = offset_vec(tflite.ModelStartBuffersVector, buffers), b.CreateString("MediScan report-type classifier v1")
    tflite.ModelStart(b)
    tflite.ModelAddVersion(b, 3)
    tflite.ModelAddOperatorCodes(b, cv)
    tflite.ModelAddSubgraphs(b, gv)
    tflite.ModelAddDescription(b, desc)
    tflite.ModelAddBuffers(b, bv)
    b.Finish(tflite.ModelEnd(b), file_identifier=b"TFL3")
    return bytes(b.Output())


# Hand-written texts, deliberately not produced by make_sample().
HELD_OUT = [
    ("City Lab Patient Name Complete Blood Count Hemoglobin 11.2 g/dL Total WBC Count 7500 Platelet Count 2.5 lakh RBC 4.1", "BLOOD_COUNT"),
    ("Lipid Profile Total Cholesterol 240 mg/dL HDL Cholesterol 38 LDL Cholesterol 160 Triglycerides 210", "LIPID"),
    ("Liver Function Test Bilirubin Total 1.8 SGOT (AST) 65 SGPT (ALT) 80 Alkaline Phosphatase 110 Albumin 4.1", "LIVER"),
    ("Renal profile. Blood Urea 58 mg/dl Serum Creatinine 1.9 Uric Acid 8.1 eGFR 42", "KIDNEY"),
    ("Thyroid stimulating hormone TSH 8.2 uIU/mL Total T3 1.1 Total T4 7.6", "THYROID"),
    ("Fasting Blood Sugar 148 mg/dL Post Prandial Blood Sugar 220 HbA1c 7.8 %", "DIABETES"),
    ("Cardiac markers Troponin I High Sensitive 12 ng/L NT-proBNP 320 pg/mL CK-MB 3.1", "HEART"),
    ("Vitamin B12 210 pg/mL Vitamin D 25-Hydroxy 18 ng/mL Folate 6.2", "VITAMINS"),
    ("Serum Calcium 9.4 mg/dL Phosphorus 3.6 Magnesium 2.0", "VITAMINS"),
    ("Iron Studies Serum Iron 45 ug/dL TIBC 410 Transferrin Saturation 11 % Ferritin 8", "IRON"),
    ("Hormone assay FSH 6.1 mIU/mL LH 5.4 Prolactin 14.2 Estradiol 48", "HORMONES"),
    ("C-Reactive Protein CRP 14 mg/L Rheumatoid Factor 22 IU/mL Anti CCP 9", "INFLAMMATION"),
    ("Coagulation profile Prothrombin Time 13.2 sec INR 1.1 aPTT 31 sec", "COAGULATION"),
    ("Serum Amylase 88 U/L Serum Lipase 41 U/L LDH 190", "ENZYMES"),
    ("Tumour markers CEA 2.1 ng/mL CA 125 18 U/mL AFP 3.4", "TUMOR_MARKERS"),
    ("Prostate Specific Antigen PSA Total 1.9 ng/mL", "TUMOR_MARKERS"),
    ("Urine Routine Examination Colour pale yellow Specific Gravity 1.015 Pus Cells 2-3 Epithelial Cells Nitrite negative", "URINE"),
    ("Dengue NS1 Antigen Negative Dengue IgG IgM Non Reactive", "INFECTION"),
    ("HBsAg Non Reactive HIV I and II Non Reactive HCV antibody Non Reactive", "INFECTION"),
    ("Order receipt cast iron pan Amount 1,200 Shipping 80 Total price 1,280", "OTHER"),
    ("Invoice no 4432 Bill to Acme Amount due 4,300 GST 18% Subtotal Payment within 30 days", "OTHER"),
    ("The quick brown fox jumps over the lazy dog", "OTHER"),
]


def main():
    rng = random.Random(SEED)
    x, y = dataset(500, rng)
    params = train(x, y)
    model = write_tflite(params)

    interp = Interpreter(model_content=model)
    interp.allocate_tensors()
    i, o = interp.get_input_details()[0]["index"], interp.get_output_details()[0]["index"]

    def predict(vec):
        interp.set_tensor(i, vec[None])
        interp.invoke()
        return interp.get_tensor(o)[0].copy()

    xt, yt = dataset(100, random.Random(SEED + 1))
    print(f"synthetic hold-out accuracy: {np.mean([predict(a).argmax() == t for a, t in zip(xt, yt)]):.3f}")
    golden = []
    for text, expected in HELD_OUT:
        prob = predict(features(text))
        got = LABELS[int(prob.argmax())]
        print(f"  {'ok ' if got == expected else 'BAD'} {expected:12} -> {got:12} {prob.max():.2f}")
        golden.append({"text": text, "label": expected, "active": np.flatnonzero(features(text)).tolist()})
        assert got == expected

    ASSETS.mkdir(parents=True, exist_ok=True)
    GOLDEN.parent.mkdir(parents=True, exist_ok=True)
    (ASSETS / "report_type_classifier.tflite").write_bytes(model)
    (ASSETS / "report_type_vocab.txt").write_text("\n".join(VOCAB) + "\n")
    (ASSETS / "report_type_labels.txt").write_text("\n".join(LABELS) + "\n")
    GOLDEN.write_text(json.dumps(golden, indent=1) + "\n")
    print(f"model: {len(model)} bytes, vocab: {len(VOCAB)}")


if __name__ == "__main__":
    main()
