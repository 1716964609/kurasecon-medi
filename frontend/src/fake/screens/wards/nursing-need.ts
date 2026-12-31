import type { NursingNeedAssessment } from "@/fake/types";
import { ageOn } from "@/lib/format";
import { dayOfStay } from "@/fake/screens/dpc/dpc";

/** B の項目と、選べる状態の点。点と基準は見本 */
export const B_ITEMS: { name: string; options: string[] }[] = [
  { name: "寝返り", options: ["できる", "何かにつかまればできる", "できない"] },
  { name: "移乗", options: ["自分でできる", "一部を介助", "全部を介助"] },
  { name: "口腔清潔", options: ["自分でできる", "介助が必要"] },
  { name: "食事摂取", options: ["自分でできる", "一部を介助", "全部を介助"] },
  { name: "衣服の着脱", options: ["自分でできる", "一部を介助", "全部を介助"] },
  { name: "指示が通じる", options: ["はい", "いいえ"] },
  { name: "危険行動", options: ["ない", "ある"] },
];

export const bTotal = (scores: Record<string, number>) => Object.values(scores).reduce((sum, score) => sum + score, 0);

export function meetsCriterion({
  aScore,
  cScore,
  bScores,
}: Pick<NursingNeedAssessment, "aScore" | "cScore" | "bScores">) {
  return (aScore >= 2 && bTotal(bScores) >= 3) || aScore >= 3 || cScore >= 1;
}

/** 入院 1～4 日目は毎日、5 日目からは 7 日ごと、退院日にも評価する（BR-137） */
export function needsAssessmentOn(admittedOn: string, dischargedOn: string | undefined, today: string) {
  const day = dayOfStay(admittedOn, today);
  return day <= 4 || (day - 5) % 7 === 0 || dischargedOn === today;
}

export function exemptReasonOf(birthDate: string, today: string): NursingNeedAssessment["exemptReason"] {
  return birthDate && ageOn(birthDate, today) < 15 ? "15歳未満" : undefined;
}
