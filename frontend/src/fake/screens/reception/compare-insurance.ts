import type { Insurance } from "@/fake/types";

const INSURANCE_ITEMS: { label: string; value: (insurance: Insurance) => string }[] = [
  { label: "保険制度", value: (i) => i.insuranceSystem },
  { label: "保険者番号", value: (i) => i.insurerNumber },
  { label: "番号", value: (i) => i.number },
  { label: "本人・家族", value: (i) => i.relationship },
  { label: "負担割合", value: (i) => `${i.burdenRate}割` },
];

/** 登録内容と資格情報を項目ごとに比べる。1 文字でも違えば不一致とする（BR-032）。 */
export function compareInsurance(registered: Insurance, checked: Insurance) {
  return INSURANCE_ITEMS.map(({ label, value }) => ({
    label,
    registered: value(registered),
    checked: value(checked),
    differs: value(registered) !== value(checked),
  }));
}
