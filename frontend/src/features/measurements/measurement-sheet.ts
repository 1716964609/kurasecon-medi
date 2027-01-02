import { graphql } from "@/gql";
import type { MeasurementSheetQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

const SHEET = graphql(`
  query MeasurementSheet($patientId: Long!, $categoryId: Long!) {
    measurementSheet(patientId: $patientId, measurementCategoryId: $categoryId) {
      items {
        isVisible
        item {
          id
          name
          section
          unit
          description
          inputType
          decimalPlaces
          isRequired
          acceptsOutOfRange
          aggregateMethod
        }
        normalRange {
          lowerLimit
          upperLimit
        }
        options {
          label
          score
        }
      }
    }
  }
`);

export type SheetItem = MeasurementSheetQuery["measurementSheet"]["items"][number];

/** 一つの分類の項目。廃止した項目は含まない（BR-070） */
export function useMeasurementSheet(patientId: number, categoryId: number | undefined) {
  const { data, isPlaceholderData, ...query } = useData(
    SHEET,
    { patientId, categoryId: categoryId ?? 0 },
    { enabled: categoryId !== undefined },
  );
  // 分類を変えた直後に、前の分類の項目を見せない
  return { ...query, data: isPlaceholderData ? undefined : data?.measurementSheet.items };
}

export const MEASUREMENTS = graphql(`
  query Measurements($patientId: Long!, $categoryId: Long!, $from: Date!, $to: Date!) {
    measurements(patientId: $patientId, measurementCategoryId: $categoryId, from: $from, to: $to) {
      recordedBy
      updatedBy
      record {
        id
        recordedAt
        updatedAt
      }
      values {
        measurementItemId
        value
        memo
        abnormalFlag
      }
    }
  }
`);

/** 一つの分類の記録。古い順。一度に 1 年分まで */
export function useMeasurements(patientId: number, categoryId: number | undefined, from: string, to: string) {
  const { data, isPlaceholderData, ...query } = useData(
    MEASUREMENTS,
    { patientId, categoryId: categoryId ?? 0, from, to },
    { enabled: categoryId !== undefined },
  );
  return { ...query, data: isPlaceholderData ? undefined : data?.measurements };
}

export type Measurement = NonNullable<ReturnType<typeof useMeasurements>["data"]>[number];
