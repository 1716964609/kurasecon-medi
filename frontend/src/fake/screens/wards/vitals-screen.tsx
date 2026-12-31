"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { nextId, useFakeStore } from "@/fake/store";
import { isAdultOn, judge } from "@/fake/screens/measurements/judge";
import { cn } from "@/lib/utils";
import { bedLabel, inpatientsOf } from "./stay";
import { withWard } from "./with-ward";

const VITALS = "バイタルサイン";

/** S14 バイタルの一括入力（UC-030 の A1） */
export const VitalsScreen = withWard("vitals", function Vitals({ ward, layout }) {
  const { data, update } = useFakeStore();
  const [at, setAt] = useState(data.now);
  const [values, setValues] = useState<Record<string, Record<string, string>>>({});
  const [savedCount, setSavedCount] = useState<number | null>(null);

  const items = data.measurementItems.filter((item) => item.category === VITALS && !item.isRetired);
  const rows = inpatientsOf(data, ward.id).map(({ stay, patient }) => ({ id: patient.id, stay, patient }));
  const filled = rows.filter((row) => items.some((item) => values[row.id]?.[item.id]));

  function setValue(patientId: string, itemId: string, value: string) {
    setSavedCount(null);
    setValues({ ...values, [patientId]: { ...values[patientId], [itemId]: value } });
  }

  function save() {
    update((d) => ({
      measurements: [
        ...d.measurements,
        ...filled.map((row, index) => ({
          id: String(Number(nextId(d.measurements)) + index),
          patientId: row.id,
          category: VITALS,
          at,
          by: d.currentStaff,
          values: values[row.id],
        })),
      ],
    }));
    setSavedCount(filled.length);
    setValues({});
  }

  return layout(
    <>
      <ScreenTitle
        title="バイタルの一括入力"
        note={savedCount === null ? "H は高い、L は低い値です" : `${savedCount}人分を保存しました`}
      >
        <Input
          type="datetime-local"
          aria-label="記録日時"
          className="w-52"
          value={at}
          onChange={(event) => setAt(event.target.value)}
        />
        <Button className="font-bold" disabled={filled.length === 0 || !at} onClick={save}>
          {filled.length > 0 ? `${filled.length}人分を保存` : "保存"}
        </Button>
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(row) => row.patient.name}
        titleHeader="患者"
        detail={(row) => bedLabel(data, row.stay.roomId, row.stay.bed).replace(`${ward.name} `, "")}
        empty="この病棟に入院中の患者はいません。"
        columns={items.map((item) => ({
          header: (
            <>
              {item.name}
              <span className="block pb-1.5">{item.unit}</span>
            </>
          ),
          key: item.id,
          width: "w-26",
          cell: (row: (typeof rows)[number]) => {
            const value = values[row.id]?.[item.id] ?? "";
            const judgement = judge(item, value, isAdultOn(row.patient, data.now));
            return (
              <span className="flex items-center gap-1.5">
                <Input
                  type="number"
                  step={item.digits ? 0.1 : 1}
                  aria-label={`${row.patient.name}の${item.name}`}
                  className={cn("h-8.5 w-18", judgement && "font-bold text-problem")}
                  value={value}
                  onChange={(event) => setValue(row.id, item.id, event.target.value)}
                />
                {judgement && <Badge variant="problem">{judgement}</Badge>}
              </span>
            );
          },
        }))}
      />
    </>,
  );
});
