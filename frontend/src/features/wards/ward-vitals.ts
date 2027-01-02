import { graphql } from "@/gql";
import type { WardMeasurementSheetsQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

const VITALS_CATEGORY = graphql(`
  query VitalsCategory {
    measurementCategories {
      category {
        id
        name
        isStandard
      }
    }
  }
`);

const SHEETS = graphql(`
  query WardMeasurementSheets($wardId: Long!, $categoryId: Long!) {
    wardMeasurementSheets(wardId: $wardId, measurementCategoryId: $categoryId) {
      patient {
        id
        patientNumber
        name
      }
      items {
        isVisible
        item {
          id
          name
          unit
          inputType
          decimalPlaces
        }
        normalRange {
          lowerLimit
          upperLimit
        }
      }
    }
  }
`);

export const SAVE_VITALS = graphql(`
  mutation SaveWardMeasurements($categoryId: Long!, $rows: [WardMeasurementRowInput!]!) {
    saveWardMeasurements(measurementCategoryId: $categoryId, rows: $rows) {
      recordedBy
    }
  }
`);

/** 一括入力に使う標準の分類 */
const VITALS = "バイタルサイン";

/** 標準の「バイタルサイン」の分類の番号。読み終わるまでは空 */
export function useVitalsCategory() {
  const categories = useData(VITALS_CATEGORY, {}).data?.measurementCategories;
  return categories?.find(({ category }) => category.isStandard && category.name === VITALS)?.category.id;
}

/** 病棟の患者ごとの、入れる項目と正常範囲 */
export function useVitalSheets(wardId: number | undefined, categoryId: number | undefined) {
  const { data, ...query } = useData(
    SHEETS,
    { wardId: wardId ?? 0, categoryId: categoryId ?? 0 },
    { enabled: wardId !== undefined && categoryId !== undefined },
  );
  return { ...query, data: data?.wardMeasurementSheets };
}

export type VitalSheet = WardMeasurementSheetsQuery["wardMeasurementSheets"][number];
