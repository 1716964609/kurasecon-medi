import type { FormField, FormValues } from "@/components/form-dialog";
import type { OfficialExampleInput } from "@/gql/graphql";
import { medicineField, procedureField } from "./code-field";
import { isYes, numberOrNull, textOrNull } from "./master-values";

// 版の確定で照合する、公式の計算例（UC-009）。種類によって、使う欄と答えの名前が違う

type Kind = OfficialExampleInput["kind"];

/** 種類ごとの、答えの名前（計算結果の名前に合わせる） */
const ANSWERS: Record<Kind, string[]> = {
  診療行為の点数: ["点数"],
  一部保険外療養: ["特別の料金", "保険の自己負担", "合計"],
  長期収載品: ["特別の料金", "保険の自己負担", "合計"],
  高額療養費: ["上限額"],
  食事の費用: ["金額"],
  DPC: ["点数"],
};
const KINDS = Object.keys(ANSWERS) as Kind[];
export const MEAL_KINDS = [
  "食事（Ⅰ）",
  "食事（Ⅰ）流動食のみ",
  "食事（Ⅱ）",
  "食事（Ⅱ）流動食のみ",
  "特別食",
  "食堂",
  "温度・照明・給水",
  "生活療養（Ⅰ）",
  "生活療養（Ⅰ）流動食のみ",
  "生活療養（Ⅱ）",
];
export const AGE_GROUPS = ["70歳未満", "70歳以上"];

const when =
  (...kinds: Kind[]) =>
  (v: FormValues) =>
    kinds.includes(v.kind as Kind);
const isMedicine = when("一部保険外療養", "長期収載品");

export const EXAMPLE_FIELDS: FormField[] = [
  { name: "source", label: "出典（文書と例の番号）", required: true },
  { name: "kind", label: "種類", type: "select", options: KINDS, required: true, width: "half" },
  { name: "serviceDate", label: "診療日（空なら適用開始日）", type: "date", width: "half" },
  procedureField({ name: "procedureCode", label: "診療行為", required: true, when: when("診療行為の点数") }),
  medicineField({ name: "medicineCode", label: "医薬品", required: true, when: isMedicine }),
  { name: "quantityPerDay", label: "1 日分の数量", type: "number", required: true, width: "third", when: isMedicine },
  { name: "days", label: "日数", type: "number", unit: "日", required: true, width: "third", when: isMedicine },
  {
    name: "burdenRate",
    label: "負担割合",
    type: "number",
    unit: "割",
    required: true,
    width: "third",
    when: isMedicine,
  },
  {
    name: "ageGroup",
    label: "年齢",
    type: "select",
    options: AGE_GROUPS,
    required: true,
    width: "half",
    when: when("高額療養費"),
  },
  {
    name: "mealKind",
    label: "食事の種類",
    type: "select",
    options: MEAL_KINDS,
    required: true,
    when: when("食事の費用"),
  },
  { name: "incomeCategory", label: "所得区分", width: "half", when: when("高額療養費", "食事の費用") },
  {
    name: "medicalCost",
    label: "医療費",
    type: "number",
    unit: "円",
    required: true,
    width: "half",
    when: when("高額療養費"),
  },
  { name: "isMultiple", label: "多数回該当", type: "check", width: "half", when: when("高額療養費") },
  { name: "meals", label: "食数", type: "number", unit: "食", required: true, width: "half", when: when("食事の費用") },
  { name: "dpcCode", label: "分類番号（14 桁）", required: true, width: "half", when: when("DPC") },
  { name: "coefficient", label: "係数（空なら自院の係数）", type: "number", width: "half", when: when("DPC") },
  { name: "fromDay", label: "入院の何日目から", type: "number", required: true, width: "half", when: when("DPC") },
  { name: "toDay", label: "何日目まで", type: "number", required: true, width: "half", when: when("DPC") },
  ...[...new Set(Object.values(ANSWERS).flat())].map((item): FormField => ({
    name: answerName(item),
    label: `公式の答え：${item}`,
    type: "number",
    width: "third",
    when: (v) => ANSWERS[v.kind as Kind]?.includes(item) ?? false,
  })),
];

function answerName(item: string) {
  return `answer-${item}`;
}

export const hasAnswer = (v: FormValues) =>
  !v.kind || (ANSWERS[v.kind as Kind] ?? []).some((item) => v[answerName(item)]);

export const toExample = (v: FormValues): OfficialExampleInput => ({
  source: v.source,
  kind: v.kind as Kind,
  serviceDate: textOrNull(v.serviceDate),
  expected: ANSWERS[v.kind as Kind].flatMap((item) =>
    v[answerName(item)] ? [{ item, amount: v[answerName(item)] }] : [],
  ),
  procedureCodes: v.procedureCode ? [v.procedureCode] : [],
  medicineCode: textOrNull(v.medicineCode),
  quantityPerDay: textOrNull(v.quantityPerDay),
  days: numberOrNull(v.days),
  burdenRate: numberOrNull(v.burdenRate),
  ageGroup: textOrNull(v.ageGroup) as OfficialExampleInput["ageGroup"],
  mealKind: textOrNull(v.mealKind) as OfficialExampleInput["mealKind"],
  incomeCategory: textOrNull(v.incomeCategory),
  medicalCost: textOrNull(v.medicalCost),
  isMultiple: isYes(v.isMultiple),
  meals: numberOrNull(v.meals),
  dpcCode: textOrNull(v.dpcCode),
  coefficient: textOrNull(v.coefficient),
  fromDay: numberOrNull(v.fromDay),
  toDay: numberOrNull(v.toDay),
});
