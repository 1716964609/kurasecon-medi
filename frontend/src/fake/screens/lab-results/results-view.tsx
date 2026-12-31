"use client";

import { useState } from "react";
import { PatientLayout } from "@/fake/screens/layout/patient-layout";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import type { Patient } from "@/fake/types";
import { LAB_RESULTS, PrintValuesDialog } from "@/fake/screens/calendar/print-values";
import { formatShortDate } from "@/lib/format";
import { cn } from "@/lib/utils";
import { LabResultDialog } from "./result-dialog";
import { groupByCategory, labOrdersOf, rangeLabel, resultItemsOf, type LabTestOrderRecord } from "./results";

/** 横に並べる検査の数 */
const COLUMNS = 6;

/** S07 データのうち、検体検査の結果。項目を縦、検査した日を横に並べる（UC-076 の手順 8） */
export function ResultsView({ patient, header }: { patient: Patient; header: React.ReactNode }) {
  const { data } = useFakeStore();
  const [opened, setOpened] = useState<LabTestOrderRecord | null>(null);
  const [isPrinting, setIsPrinting] = useState(false);
  const orders = labOrdersOf(data, patient, data.now.slice(0, 10)).slice(0, COLUMNS);
  const groups = groupByCategory(
    data,
    orders.flatMap((order) => resultItemsOf(data, order)),
  );

  return (
    <PatientLayout patient={patient} currentTab="データ">
      <div className="flex items-center">
        {header}
        {orders.length > 0 && (
          <Button variant="secondary" className="ml-auto" onClick={() => setIsPrinting(true)}>
            印刷
          </Button>
        )}
      </div>
      {orders.length === 0 ? (
        <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">検体検査はまだありません。</p>
      ) : (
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
                      onClick={() => setOpened(order)}
                    >
                      {formatShortDate(order.startDate!)}
                    </button>
                  </th>
                ))}
              </tr>
            </thead>
            {groups.map(({ category, items }) => (
              <tbody key={category}>
                <tr>
                  <th
                    scope="rowgroup"
                    colSpan={orders.length + 2}
                    className="border-b pt-4 pb-1 text-left text-[0.9375rem] font-bold"
                  >
                    {category}
                  </th>
                </tr>
                {items.map((item) => (
                  <tr key={item.name} className="[&>*]:border-b [&>*]:py-2">
                    <th scope="row" className="text-left font-medium">
                      {item.name}
                      <span className="ml-2 text-xs font-normal text-muted-foreground">{item.unit}</span>
                    </th>
                    <td className="text-muted-foreground">{rangeLabel(item, patient)}</td>
                    {orders.map((order) => {
                      const isOrdered = resultItemsOf(data, order).some((i) => i.name === item.name);
                      const result = data.labResults.find((r) => r.orderId === order.id && r.item === item.name);
                      return (
                        <td key={order.id} className="px-1 text-center" title={result?.comment}>
                          {result ? (
                            <span className={cn("inline-flex items-center gap-1.5", result.flag && "font-bold")}>
                              {result.value}
                              {result.flag && <Badge variant="problem">{result.flag}</Badge>}
                            </span>
                          ) : (
                            isOrdered && <span className="text-xs text-muted-foreground">結果待ち</span>
                          )}
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            ))}
          </table>
          <p className="mt-3 text-xs text-muted-foreground">
            日付を押すと、その日の結果を入れたり、直したりできます。基準値は見本です。
          </p>
        </div>
      )}
      {isPrinting && (
        <PrintValuesDialog
          patient={patient}
          group={LAB_RESULTS}
          until={orders[0].startDate!}
          onClose={() => setIsPrinting(false)}
        />
      )}
      <LabResultDialog order={opened} patient={patient} onClose={() => setOpened(null)} />
    </PatientLayout>
  );
}
