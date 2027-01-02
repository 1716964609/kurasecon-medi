"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { latestOrdersOf, useLabResults } from "@/features/lab-results/lab-results";
import { formatRange } from "@/features/lab-results/range";
import { cn } from "@/lib/utils";
import { monthDay } from "./describe-stay";
import { Card, EmptyCard } from "./phone-page";
import type { ChartPartProps } from "./patient-screen";

/** 選べる検査の日の数 */
const DAYS = 4;
const SCOPES = ["すべて", "異常だけ"] as const;

/** 検体検査の結果。一回分を縦に並べ、その前の回の値を横に添える（UC-076 の手順 8） */
export function PatientLabs({ patient, now }: ChartPartProps) {
  const query = useLabResults(patient.id, now.slice(0, 10));
  const [selectedId, setSelectedId] = useState<number>();
  const [scope, setScope] = useState<(typeof SCOPES)[number]>("すべて");
  return (
    <Loaded query={query}>
      {({ labTestResults }) => {
        // 一番古い日にも、前の回を添えられるように、一つ多く読む
        const orders = latestOrdersOf(labTestResults, DAYS + 1);
        if (orders.length === 0) return <EmptyCard>この 1 年の検体検査はありません。</EmptyCard>;
        const index = Math.max(
          orders.findIndex(({ id }) => id === selectedId),
          0,
        );
        const current = orders[index];
        const previous = orders[index + 1];
        const labelOf = ({ id, testedOn }: typeof current) =>
          orders.filter((one) => one.testedOn === testedOn).length > 1
            ? `${monthDay(testedOn)}（${
                orders
                  .filter((one) => one.testedOn === testedOn)
                  .toReversed()
                  .findIndex((one) => one.id === id) + 1
              }）`
            : monthDay(testedOn);
        const days = orders.slice(0, DAYS);
        const sections = labTestResults
          .map(({ name, rows }) => ({
            name,
            rows: rows.flatMap(({ labTest, range, cells }) => {
              const cell = cells.find(({ orderId }) => orderId === current.id);
              if (!cell || (scope === "異常だけ" && !cell.result?.abnormalFlag)) return [];
              const before = cells.find(({ orderId }) => orderId === previous?.id)?.result;
              return [{ labTest, range, cell, before }];
            }),
          }))
          .filter(({ rows }) => rows.length > 0);
        return (
          <>
            <Chips
              label="検査した日"
              options={days.map(labelOf)}
              value={labelOf(current)}
              onChange={(label) => setSelectedId(days.find((day) => labelOf(day) === label)?.id)}
            />
            <Chips label="出す結果" options={SCOPES} value={scope} onChange={setScope} />
            {sections.length === 0 && <EmptyCard>基準値を外れたものはありません。</EmptyCard>}
            {sections.map(({ name, rows }) => (
              <Card key={name} label={name}>
                <ul className="divide-y">
                  {rows.map(({ labTest, range, cell, before }) => (
                    <li key={labTest.id} className="flex items-center gap-2 py-2">
                      <div className="min-w-0 flex-1">
                        <p className="text-base">{labTest.name}</p>
                        <p className="text-xs text-muted-foreground">
                          {formatRange(range)} {labTest.unit}
                          {before && `　前回 ${before.value}`}
                        </p>
                      </div>
                      {cell.result ? (
                        <>
                          <strong className={cn("text-lg", cell.result.abnormalFlag && "text-problem")}>
                            {cell.result.value}
                          </strong>
                          <span className="w-8">
                            {cell.result.abnormalFlag && <Badge variant="problem">{cell.result.abnormalFlag}</Badge>}
                          </span>
                        </>
                      ) : (
                        <span className="text-xs text-muted-foreground">結果待ち</span>
                      )}
                    </li>
                  ))}
                </ul>
              </Card>
            ))}
          </>
        );
      }}
    </Loaded>
  );
}
