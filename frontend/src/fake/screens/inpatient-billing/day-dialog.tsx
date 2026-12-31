"use client";

import { useState } from "react";
import { SearchList } from "@/components/search-list";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { SAMPLE_PROCEDURES } from "@/fake/calculate";
import type { CalculationUnit, CostCalendar, CostRow } from "@/fake/types";
import { UnitTable } from "@/fake/screens/billing/unit-table";
import { formatDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";

/** D13 日別会計（UC-065 の A2）。外来会計と同じ表を使う */
export function DayDialog({
  calendar,
  insurances,
  day,
  onClose,
  onSave,
}: {
  calendar: CostCalendar;
  insurances: string[];
  day: number;
  onClose: () => void;
  onSave: (rows: CostRow[]) => void;
}) {
  const [units, setUnits] = useState<CalculationUnit[]>(() =>
    calendar.rows
      .filter((row) => row.counts[day] > 0)
      .map((row) => ({
        id: row.id,
        code: row.code,
        name: row.name,
        note: row.unit === "円" ? "円" : row.note,
        points: row.unitPrice,
        count: row.counts[day],
        isAuto: row.isAuto,
        insurance: row.insurance,
        column: row.column,
        site: row.site,
      })),
  );

  function save() {
    const known = calendar.rows.map((row) => {
      const unit = units.find((u) => u.id === row.id);
      return {
        ...row,
        counts: withCount(row.counts, day, unit?.count ?? 0),
        ...(unit && { insurance: unit.insurance, column: unit.column, site: unit.site }),
      };
    });
    const added = units
      .filter((unit) => !calendar.rows.some((row) => row.id === unit.id))
      .map((unit): CostRow => ({
        id: unit.id,
        code: unit.code,
        name: unit.name,
        unitPrice: unit.points,
        unit: "点",
        counts: { [day]: unit.count },
        bundling: "自動",
        isAuto: false,
        insurance: unit.insurance,
        column: unit.column,
        site: unit.site,
      }));
    onSave([...known, ...added].filter((row) => Object.keys(row.counts).length > 0));
  }

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>{formatDate(`${calendar.month}-${String(day).padStart(2, "0")}`)} の会計</DialogTitle>
          <DialogDescription>この日の項目を、まとめて直します。保険は、その項目の月全体に効きます。</DialogDescription>
        </DialogHeader>
        <div className="flex min-h-0 flex-col gap-3 overflow-y-auto p-1">
          <UnitTable
            units={units}
            insurances={insurances}
            on={`${calendar.month}-${String(day).padStart(2, "0")}`}
            onChange={setUnits}
          />
          <SearchList
            label="項目を足す"
            items={SAMPLE_PROCEDURES}
            fields={(procedure) => [procedure.name, procedure.code]}
            itemKey={(procedure) => procedure.name}
            placeholder="項目を足す。診療行為の名前で探す"
            onSelect={(procedure) =>
              setUnits([
                ...units,
                { ...procedure, id: `manual-${day}-${procedure.name}-${units.length}`, count: 1, isAuto: false },
              ])
            }
          >
            {(procedure) => (
              <>
                <span className="w-8 text-xs text-muted-foreground">{procedure.code}</span>
                <span className="font-bold">{procedure.name}</span>
                <span className="ml-auto text-xs text-muted-foreground">{formatNumber(procedure.points)}点</span>
              </>
            )}
          </SearchList>
        </div>
        <DialogFooter>
          <Button variant="secondary" onClick={onClose}>
            やめる
          </Button>
          <Button onClick={save}>保存</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

/** 0 回の日は持たない */
export function withCount(counts: CostRow["counts"], day: number, count: number) {
  const next = { ...counts, [day]: count };
  if (count <= 0) delete next[day];
  return next;
}
