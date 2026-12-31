import type { FakeData } from "@/fake/data";
import type { MeasurementItem, MeasurementRecord, Patient } from "@/fake/types";
import { ageOn } from "@/lib/format";

export type Judgement = "H" | "L" | null;

/**
 * 正常範囲から外れているかを判定する。見本の範囲は成人だけなので、13 歳未満は判定しない（BR-066）。
 * 生年月日がないときも判定しない（BR-069）。測定器の「Hi」と「Lo」は、範囲がなくても印を付ける（BR-251）。
 */
export function judge(item: MeasurementItem, value: string | undefined, isAdult: boolean): Judgement {
  if (item.allowsHiLo && value === "Hi") return "H";
  if (item.allowsHiLo && value === "Lo") return "L";
  if (!item.normalRange || !isAdult || !value || Number.isNaN(Number(value))) return null;
  const [low, high] = item.normalRange;
  return Number(value) > high ? "H" : Number(value) < low ? "L" : null;
}

export function isAdultOn(patient: Patient, today: string) {
  return patient.birthDate !== "" && ageOn(patient.birthDate, today) >= 13;
}

/** 選んだものの点数を合計する */
export function totalScore(items: MeasurementItem[], values: Record<string, string>) {
  return items.reduce(
    (sum, item) => sum + (item.options?.find((option) => option.label === values[item.id])?.score ?? 0),
    0,
  );
}

/** その患者に出す項目。出さないと決めたものを除く（UC-030 の A2、BR-230） */
export function visibleItems(data: FakeData, patient: Patient, category?: string) {
  const hidden = data.hiddenItems[patient.id] ?? [];
  return data.measurementItems.filter(
    (item) => (category === undefined || item.category === category) && !hidden.includes(item.id),
  );
}

/** 古い順。削除したものは出さない */
export function measurementsOf(data: FakeData, patient: Patient): MeasurementRecord[] {
  return data.measurements
    .filter((m) => m.patientId === patient.id && !m.isDeleted)
    .sort((a, b) => a.at.localeCompare(b.at));
}
