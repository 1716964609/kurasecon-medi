"use client";

import { ChevronLeftIcon, ChevronRightIcon, PrinterIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { OptionSelect } from "@/components/form";
import { PatientLayout } from "@/fake/screens/layout/patient-layout";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import { ORDER_KINDS, type MeasurementRecord, type OrderKind, type Patient } from "@/fake/types";
import { isAdultOn, measurementsOf, visibleItems } from "@/fake/screens/measurements/judge";
import { addDays } from "@/lib/format";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { barsOf, entriesOf, resultLinesOf, SCALES, slotsAround, stayDayOf, undecidedOrders, type Scale } from "./build";
import { CalendarTable, type CalendarContent } from "./calendar-table";
import { DetailPanel } from "./detail-panel";
import { MarkLegend } from "./marks";
import { PrintValuesDialog } from "./print-values";
import type { Selection } from "./selection";

/** 見る種類の絞り込み（A3）。orders にない種類は出さない */
const SHOWN: Record<
  string,
  { measurements?: boolean; results?: boolean; orders?: readonly OrderKind[]; entries?: boolean }
> = {
  [ALL]: { measurements: true, results: true, orders: ORDER_KINDS, entries: true },
  数値と評価: { measurements: true },
  "処方と注射、輸血": { orders: ["処方", "注射", "輸血"] },
  検査: { results: true, orders: ["検体検査", "生体検査", "照射"] },
  食事とリハビリ: { orders: ["食事", "リハビリ"] },
  会計依頼: { orders: ["会計依頼"] },
  記録: { entries: true },
};

/** S07 データのうち、カレンダー（UC-075） */
export function CalendarView({
  patient,
  header,
  onInput,
  children,
}: {
  patient: Patient;
  /** 見方の切り替え */
  header: React.ReactNode;
  /** record を渡すと、その記録を直す */
  onInput: (category: string, record?: MeasurementRecord) => void;
  children?: React.ReactNode;
}) {
  const { data } = useFakeStore();
  const { params, setParam } = useUrlFilters();
  const today = data.now.slice(0, 10);
  const baseDate = params.get("date") ?? today;
  const scale = SCALES.find((s) => s === params.get("scale")) ?? SCALES[0];
  const shownName = params.get("show") ?? ALL;
  const shown = SHOWN[shownName] ?? SHOWN[ALL];
  const [selection, setSelection] = useState<Selection>({ kind: "日", date: today });
  const [printing, setPrinting] = useState<{ group?: string } | null>(null);

  const isAdult = isAdultOn(patient, data.now);
  const moveTo = (date: string) => setParam("date", date === today ? null : date);

  const bars = barsOf(data, patient);
  const records = measurementsOf(data, patient);
  const entries = entriesOf(data, patient);
  const undecided = undecidedOrders(data, patient);
  const content: CalendarContent = {
    measurements: shown.measurements
      ? [...new Set(visibleItems(data, patient).map((item) => item.category))].map((category) => ({
          category,
          items: visibleItems(data, patient, category),
          records: records.filter((record) => record.category === category),
        }))
      : [],
    results: shown.results ? resultLinesOf(data, patient) : [],
    orders: ORDER_KINDS.filter((kind) => shown.orders?.includes(kind))
      .map((kind) => ({ kind, bars: bars.filter((bar) => bar.order.kind === kind) }))
      .filter((group) => group.bars.length > 0),
    entries: shown.entries
      ? [...new Set(entries.map((entry) => entry.type))].map((type) => ({
          type,
          entries: entries.filter((entry) => entry.type === type),
        }))
      : [],
  };

  return (
    <PatientLayout
      patient={patient}
      currentTab="データ"
      panel={
        <DetailPanel
          patient={patient}
          selection={selection}
          isAdult={isAdult}
          onSelect={setSelection}
          onEdit={(record) => onInput(record.category, record)}
        />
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
              onChange={(value: Scale) => setParam("scale", value === SCALES[0] ? null : value)}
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
          {undecided.length > 0 && <Badge variant="pending">日付未定 {undecided.length}件</Badge>}
          <div className="ml-auto">
            <MarkLegend />
          </div>
          <Button variant="secondary" size="sm" onClick={() => setPrinting({})}>
            <PrinterIcon data-icon="inline-start" aria-hidden />
            印刷
          </Button>
        </div>
      </div>
      <CalendarTable
        content={content}
        slots={slotsAround(baseDate, scale)}
        scale={scale}
        now={data.now}
        isAdult={isAdult}
        stayDayOf={(date) => stayDayOf(data, patient, date)}
        selection={selection}
        onSelect={setSelection}
        onMove={moveTo}
        onInput={onInput}
        onPrint={(group) => setPrinting({ group })}
      />
      {printing && (
        <PrintValuesDialog patient={patient} until={baseDate} {...printing} onClose={() => setPrinting(null)} />
      )}
      {children}
    </PatientLayout>
  );
}
