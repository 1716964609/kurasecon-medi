import type { FacilityStandard } from "@/fake/types";
import { addMonths } from "@/lib/format";

export type StandardJudgement = "適合" | "一時的変動" | "不適合";

/** 1 割以内、3 か月以内なら届出のいらない「一時的変動」とする（BR-140） */
export function judgeStandard({ criterion }: FacilityStandard): StandardJudgement {
  if (!criterion) return "適合";
  const { value, threshold, comparison, allowsVariation, monthsOutside } = criterion;
  if (comparison === "以上" ? value >= threshold : value <= threshold) return "適合";
  const limit = comparison === "以上" ? threshold * 0.9 : threshold * 1.1;
  const isSmall = comparison === "以上" ? value >= limit : value <= limit;
  return allowsVariation && isSmall && monthsOutside <= 3 ? "一時的変動" : "不適合";
}

/** 月末までの受理は翌月 1 日から、その月の最初の開庁日の受理は当月 1 日から算定する（BR-142） */
export function calculationStartDate(receivedOn: string) {
  const first = new Date(`${receivedOn.slice(0, 7)}-01T00:00:00Z`);
  while (first.getUTCDay() === 0 || first.getUTCDay() === 6) first.setUTCDate(first.getUTCDate() + 1);
  const isFirstOpenDay = first.toISOString().slice(0, 10) === receivedOn;
  return isFirstOpenDay ? `${receivedOn.slice(0, 7)}-01` : addMonths(`${receivedOn.slice(0, 7)}-01`, 1);
}

/** 期限の 30 日前から知らせる（UC-055 の A2） */
export function daysUntil(today: string, dueOn: string) {
  return Math.round((Date.parse(dueOn) - Date.parse(today)) / 86_400_000);
}
export const NOTICE_DAYS = 30;
