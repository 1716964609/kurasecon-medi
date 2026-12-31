import type { Disease, DpcClassification } from "@/fake/types";

export type CodingCheck = { severity: "不可" | "警告"; message: string };

/** 分類の根拠にできない病名を知らせる（UC-063 の A1）。見本の決まり */
export function checkCoding(disease: Disease | undefined): CodingCheck[] {
  if (!disease) return [{ severity: "不可", message: "「医療資源を最も投入」の病名を選んでください。" }];
  if (disease.icd10.startsWith("R"))
    return [{ severity: "不可", message: `${disease.displayName}は症状の名前なので、使えません。` }];
  if (disease.isSuspected) return [{ severity: "警告", message: `${disease.displayName}は疑いのままです。` }];
  if (disease.icd10.endsWith(".9"))
    return [
      {
        severity: "警告",
        message: `${disease.displayName}（${disease.icd10}）は詳細が不明な病名です。詳しい病名があれば替えてください。`,
      },
    ];
  return [];
}

export function classify(classifications: DpcClassification[], disease: Disease | undefined) {
  return disease && classifications.find((c) => disease.icd10.startsWith(c.icd10));
}

/** 入院から何日目が、どの期間に入るか。Ⅲを超えると出来高になる（BR-175） */
export function periodOn(classification: DpcClassification, day: number) {
  const index = classification.days.findIndex((limit) => day <= limit);
  return index < 0 ? null : { name: (["Ⅰ", "Ⅱ", "Ⅲ"] as const)[index], points: classification.points[index] };
}

export function dayOfStay(countedFrom: string, on: string) {
  return Math.round((Date.parse(on.slice(0, 10)) - Date.parse(countedFrom)) / 86_400_000) + 1;
}
