"use client";

import { ChevronLeftIcon, ChevronRightIcon, PrinterIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { OptionSelect } from "@/components/form";
import { PatientLayout } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import type { DataViewProps } from "@/features/measurements/data-screen";
import type { OrderKind } from "@/features/orders/order-view";
import { addDays } from "@/lib/format";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { barsOf, SCALES, slotsAround, type Scale } from "./build";
import { CalendarTable, type CalendarContent } from "./calendar-table";
import { DetailPanel } from "./detail-panel";
import { MarkLegend } from "./marks";
import { usePatientCalendar, type PatientCalendar } from "./patient-calendar";
import { PrintValuesDialog } from "./print-values";
import type { Selection } from "./selection";

const KINDS: OrderKind[] = ["処方", "注射", "検体検査", "生体検査", "照射", "リハビリ", "食事", "会計依頼", "輸血"];

type Shown = { measurements?: boolean; results?: boolean; orders?: OrderKind[]; documents?: boolean };

/** 見る種類の絞り込み（A3） */
const SHOWN: Record<string, Shown> = {
  [ALL]: { measurements: true, results: true, orders: KINDS, documents: true },
  数値と評価: { measurements: true },
  "処方と注射、輸血": { orders: ["処方", "注射", "輸血"] },
  検査: { results: true, orders: ["検体検査", "生体検査", "照射"] },
  食事とリハビリ: { orders: ["食事", "リハビリ"] },
  会計依頼: { orders: ["会計依頼"] },
  記録: { documents: true },
};

/** S07 データのうち、カレンダー（UC-075） */
export function CalendarView({ patient, now, categories, header, onInput, children }: DataViewProps) {
  const { params, setParam } = useUrlFilters();
  const today = now.slice(0, 10);
  const baseDate = params.get("date") ?? today;
  const scale = SCALES.find((s) => s === params.get("scale")) ?? SCALES[0];
  const shownName = params.get("show") ?? ALL;
  const shown = SHOWN[shownName] ?? SHOWN[ALL];
  const [selection, setSelection] = useState<Selection>({ kind: "日", date: baseDate });
  const [printing, setPrinting] = useState<{ group?: string } | null>(null);

  const slots = slotsAround(baseDate, scale);
  const query = usePatientCalendar(patient.id, slots[0].from.slice(0, 10), slots[slots.length - 1].from.slice(0, 10));
  const calendar = query.data;

  // 期間を変えたら、前に選んだものは見えなくなるので、基準日に戻す
  function moveTo(date: string) {
    setParam("date", date === today ? null : date);
    setSelection({ kind: "日", date });
  }

  const startInput = (name: string, record?: { id: number; at: string }) => {
    const category = categories.find((c) => c.name === name);
    if (category) onInput(category, record);
  };

  return (
    <PatientLayout
      patientId={patient.id}
      now={now}
      currentTab="データ"
      panel={
        calendar && (
          <DetailPanel
            patient={patient}
            calendar={calendar}
            selection={selection}
            onSelect={setSelection}
            onEdit={(record) => startInput(record.category, record)}
          />
        )
      }
    >
      <div className="flex flex-col gap-3">
        <div className="flex items-center gap-3">
          {header}
          <div className="ml-auto">
            <Chips
              label="列の幅"
              options={SCALES}
              value={scale}
              onChange={(value: Scale) => {
                setParam("scale", value === SCALES[0] ? null : value);
                setSelection({ kind: "日", date: baseDate });
              }}
            />
          </div>
          <div className="w-44">
            <OptionSelect
              id="calendar-show"
              label="見る種類"
              value={shownName in SHOWN ? shownName : ALL}
              options={Object.keys(SHOWN)}
              onChange={(value) => setParam("show", value)}
            />
          </div>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="ghost" size="icon-sm" aria-label="前の日" onClick={() => moveTo(addDays(baseDate, -1))}>
            <ChevronLeftIcon />
          </Button>
          <Input
            type="date"
            aria-label="基準日"
            className="w-38"
            value={baseDate}
            onChange={(event) => event.target.value && moveTo(event.target.value)}
          />
          <Button variant="ghost" size="icon-sm" aria-label="次の日" onClick={() => moveTo(addDays(baseDate, 1))}>
            <ChevronRightIcon />
          </Button>
          <Button variant="secondary" size="sm" disabled={baseDate === today} onClick={() => moveTo(today)}>
            今日
          </Button>
          {!!calendar?.undatedOrderCount && <Badge variant="pending">日付未定 {calendar.undatedOrderCount}件</Badge>}
          <div className="ml-auto">
            <MarkLegend />
          </div>
          <Button variant="secondary" size="sm" onClick={() => setPrinting({})}>
            <PrinterIcon data-icon="inline-start" aria-hidden />
            印刷
          </Button>
        </div>
      </div>
      <Loaded query={query}>
        {(data) => (
          <CalendarTable
            content={contentOf(
              data,
              shown,
              categories.map(({ name }) => name),
            )}
            days={data.days}
            slots={slots}
            scale={scale}
            now={now}
            selection={selection}
            onSelect={setSelection}
            onMove={moveTo}
            onInput={startInput}
            onPrint={(group) => setPrinting({ group })}
          />
        )}
      </Loaded>
      {printing && (
        <PrintValuesDialog
          patient={patient}
          now={now}
          until={baseDate}
          {...printing}
          onClose={() => setPrinting(null)}
        />
      )}
      {children}
    </PatientLayout>
  );
}

function contentOf(calendar: PatientCalendar, shown: Shown, categories: string[]): CalendarContent {
  const latestOf = (subject: PatientCalendar["latestBefore"][number]["subject"], name: string) =>
    calendar.latestBefore.find((latest) => latest.subject === subject && latest.name === name)?.date;
  const bars = barsOf(calendar);
  const documentTypes = new Set([
    ...calendar.documents.map(({ typeName }) => typeName),
    ...calendar.latestBefore.filter(({ subject }) => subject === "文書記録").map(({ name }) => name),
  ]);
  return {
    measurements: shown.measurements
      ? categories.map((category) => ({
          category,
          measurements: calendar.measurements.filter(({ categoryName }) => categoryName === category),
          latest: latestOf("数値と評価", category),
        }))
      : [],
    results: shown.results
      ? {
          rows: calendar.labTestResults.flatMap(({ rows }) => rows),
          latest: calendar.latestBefore.find(({ subject }) => subject === "検体検査の結果")?.date,
        }
      : { rows: [] },
    orders: (shown.orders ?? [])
      .map((kind) => ({
        kind,
        bars: bars.filter(({ row }) => row.order.kind === kind),
        latest: latestOf("オーダー", kind),
      }))
      .filter((group) => group.bars.length > 0 || group.latest),
    documents: shown.documents
      ? [...documentTypes].map((type) => ({
          type,
          documents: calendar.documents.filter(({ typeName }) => typeName === type),
          latest: latestOf("文書記録", type),
        }))
      : [],
  };
}
