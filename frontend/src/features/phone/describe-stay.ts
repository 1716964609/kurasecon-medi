import { formatAge, formatTime, toLocal } from "@/lib/format";
import type { Inpatient } from "./phone-ward";

/** 2027-01-04 → 1/4 */
export const monthDay = (date: string) => `${Number(date.slice(5, 7))}/${Number(date.slice(8, 10))}`;

/** 例：今日 9:10、1/1 20:00 */
export function describeAt(at: string, today: string) {
  const local = toLocal(at);
  return `${local.startsWith(today) ? "今日" : monthDay(local)} ${formatTime(local)}`;
}

/** 例：303-1　75歳 男　1/4 退院予定 */
export const describeStay = ({ place, patient, plannedDischargeOn }: Inpatient, today: string) =>
  [
    place,
    `${formatAge(patient.birthDate, today)} ${patient.sex}`,
    plannedDischargeOn && `${monthDay(plannedDischargeOn)} 退院予定`,
  ]
    .filter(Boolean)
    .join("　");
