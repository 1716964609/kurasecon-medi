"use client";

import { useState } from "react";
import { PatientLayout } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { LAB_RESULTS, PrintValuesDialog } from "@/features/calendar/print-values";
import type { DataViewProps } from "@/features/measurements/data-screen";
import { graphql } from "@/gql";
import type { LabResultsQuery } from "@/gql/graphql";
import { addDays, formatShortDate } from "@/lib/format";
import { useData } from "@/lib/query";
import { cn } from "@/lib/utils";
import { formatRange } from "./range";
import { LabResultDialog } from "./result-dialog";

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
/** 横に並べる検査の数 */
const COLUMNS = 6;

type LabCategory = LabResultsQuery["labTestResults"][number];
type LabOrder = { id: number; testedOn: string };

/** S07 データのうち、検体検査の結果。項目を縦、検査した日を横に並べる（UC-076 の手順 8） */
export function ResultsView({ patient, now, header }: DataViewProps) {
  const today = now.slice(0, 10);
  const query = useData(LAB_RESULTS_QUERY, { patientId: patient.id, from: addDays(today, -DAYS_TO_SHOW), to: today });
  const [opened, setOpened] = useState<LabOrder | null>(null);
  const [isPrinting, setIsPrinting] = useState(false);
  const orders = latestOrdersOf(query.data?.labTestResults ?? []);

  return (
    <PatientLayout patientId={patient.id} now={now} currentTab="データ">
      <div className="flex items-center">
        {header}
        {orders.length > 0 && (
          <Button variant="secondary" className="ml-auto" onClick={() => setIsPrinting(true)}>
            印刷
          </Button>
        )}
      </div>
      <Loaded query={query}>
        {({ labTestResults }) =>
          orders.length === 0 ? (
            <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">
              この 1 年の検体検査はありません。
            </p>
          ) : (
            <ResultsTable categories={labTestResults} orders={orders} onOpen={setOpened} />
          )
        }
      </Loaded>
      {isPrinting && (
        <PrintValuesDialog
          patient={patient}
          now={now}
          group={LAB_RESULTS}
          until={orders[0].testedOn}
          onClose={() => setIsPrinting(false)}
        />
      )}
      {opened && (
        <LabResultDialog
          order={{ id: opened.id, patientId: patient.id, startDate: opened.testedOn }}
          onClose={() => setOpened(null)}
        />
      )}
    </PatientLayout>
  );
}

/** 検査した日の新しい順 */
function latestOrdersOf(categories: LabCategory[]): LabOrder[] {
  const cells = categories.flatMap(({ rows }) => rows.flatMap((row) => row.cells));
  const orders = new Map(cells.map(({ orderId, testedOn }) => [orderId, { id: orderId, testedOn }]));
  return [...orders.values()].sort((a, b) => b.testedOn.localeCompare(a.testedOn) || b.id - a.id).slice(0, COLUMNS);
}

function ResultsTable({
  categories,
  orders,
  onOpen,
}: {
  categories: LabCategory[];
  orders: LabOrder[];
  onOpen: (order: LabOrder) => void;
}) {
  return (
    <div className="overflow-x-auto">
      <table className="table-fixed border-separate border-spacing-0">
        <thead>
          <tr>
            <th scope="col" className="w-48 pb-2 text-left text-xs font-normal text-muted-foreground">
              項目
            </th>
            <th scope="col" className="w-32 pb-2 text-left text-xs font-normal text-muted-foreground">
              基準値
            </th>
            {orders.map((order) => (
              <th key={order.id} scope="col" className="w-28 px-1 pb-2">
                <button
                  type="button"
                  className="w-full rounded-md bg-muted py-1.5 text-[0.8125rem] font-bold text-info outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
                  onClick={() => onOpen(order)}
                >
                  {formatShortDate(order.testedOn)}
                </button>
              </th>
            ))}
          </tr>
        </thead>
        {categories.map(({ name, rows }) => (
          <tbody key={name}>
            <tr>
              <th
                scope="rowgroup"
                colSpan={orders.length + 2}
                className="border-b pt-4 pb-1 text-left text-[0.9375rem] font-bold"
              >
                {name}
              </th>
            </tr>
            {rows.map(({ labTest, range, cells }) => (
              <tr key={labTest.id} className="[&>*]:border-b [&>*]:py-2">
                <th scope="row" className="text-left font-medium">
                  {labTest.name}
                  <span className="ml-2 text-xs font-normal text-muted-foreground">{labTest.unit}</span>
                </th>
                <td className="text-muted-foreground">{formatRange(range)}</td>
                {orders.map((order) => {
                  const cell = cells.find(({ orderId }) => orderId === order.id);
                  return (
                    <td key={order.id} className="px-1 text-center" title={cell?.result?.comment ?? undefined}>
                      {cell?.result ? (
                        <span
                          className={cn("inline-flex items-center gap-1.5", cell.result.abnormalFlag && "font-bold")}
                        >
                          {cell.result.value}
                          {cell.result.abnormalFlag && <Badge variant="problem">{cell.result.abnormalFlag}</Badge>}
                        </span>
                      ) : (
                        cell?.isWaiting && <span className="text-xs text-muted-foreground">結果待ち</span>
                      )}
                    </td>
                  );
                })}
              </tr>
            ))}
          </tbody>
        ))}
      </table>
      <p className="mt-3 text-xs text-muted-foreground">日付を押すと、その日の結果を入れたり、直したりできます。</p>
    </div>
  );
}
