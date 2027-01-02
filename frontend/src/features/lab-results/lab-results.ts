import { graphql } from "@/gql";
import type { LabResultsQuery } from "@/gql/graphql";
import { addDays } from "@/lib/format";
import { useData } from "@/lib/query";

const LAB_RESULTS_QUERY = graphql(`
  query LabResults($patientId: Long!, $from: Date!, $to: Date!) {
    labTestResults(patientId: $patientId, from: $from, to: $to) {
      name
      rows {
        labTest {
          id
          name
          unit
        }
        range {
          lowerLimit
          upperLimit
        }
        cells {
          orderId
          testedOn
          isWaiting
          result {
            value
            abnormalFlag
            comment
          }
        }
      }
    }
  }
`);

/** 一度に読めるのは 1 年分まで */
const DAYS_TO_SHOW = 364;

/** この 1 年の、検体検査の結果 */
export const useLabResults = (patientId: number, today: string) =>
  useData(LAB_RESULTS_QUERY, { patientId, from: addDays(today, -DAYS_TO_SHOW), to: today });

export type LabCategory = LabResultsQuery["labTestResults"][number];
export type LabOrder = { id: number; testedOn: string };

/** 検査した日の新しい順に、count 件まで */
export function latestOrdersOf(categories: LabCategory[], count: number): LabOrder[] {
  const cells = categories.flatMap(({ rows }) => rows.flatMap((row) => row.cells));
  const orders = new Map(cells.map(({ orderId, testedOn }) => [orderId, { id: orderId, testedOn }]));
  return [...orders.values()].sort((a, b) => b.testedOn.localeCompare(a.testedOn) || b.id - a.id).slice(0, count);
}
