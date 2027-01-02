import { MEASUREMENTS } from "@/features/measurements/measurement-sheet";
import { useVitalsCategory } from "@/features/wards/ward-vitals";
import type { MeasurementsQuery } from "@/gql/graphql";
import { addDays } from "@/lib/format";
import { useDataList } from "@/lib/query";

/** 前回の値を探す日数 */
const DAYS_BACK = 3;

export type VitalRecord = MeasurementsQuery["measurements"][number];

/** 患者ごとの、この 3 日の検温。新しい順 */
export function useRecentVitals(patientIds: number[], today: string) {
  const categoryId = useVitalsCategory();
  const { data } = useDataList(
    MEASUREMENTS,
    patientIds.map((patientId) => ({
      patientId,
      categoryId: categoryId ?? 0,
      from: addDays(today, -DAYS_BACK),
      to: today,
    })),
    { enabled: categoryId !== undefined },
  );
  const records = new Map(patientIds.map((id, index) => [id, data?.[index]?.measurements.toReversed() ?? []]));
  return {
    isLoaded: patientIds.length === 0 || (categoryId !== undefined && data !== undefined),
    recordsOf: (patientId: number): VitalRecord[] => records.get(patientId) ?? [],
    isDoneToday: (patientId: number) => records.get(patientId)?.some((one) => one.record.recordedAt.startsWith(today)),
  };
}

/** その項目の、いちばん新しい値 */
export function latestOf(records: VitalRecord[], itemId: number) {
  for (const { record, values } of records) {
    const found = values.find(({ measurementItemId }) => measurementItemId === itemId);
    if (found) return { ...found, at: record.recordedAt };
  }
}
