"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog, SEPARATOR } from "@/components/form-dialog";
import { PatientLayout } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { PrintValuesDialog } from "@/features/calendar/print-values";
import { graphql } from "@/gql";
import { addDays, formatShortDate, formatTime, toLocal } from "@/lib/format";
import { useAction } from "@/lib/query";
import type { DataViewProps } from "./data-screen";
import { useMeasurements, useMeasurementSheet, type Measurement, type SheetItem } from "./measurement-sheet";
import { formatValue } from "./measurement-value";
import { MedicalCategoriesSection } from "./medical-categories-section";
import { groupForCharts, VitalChart } from "./vital-chart";

const SET_VISIBILITY = graphql(`
  mutation SetItemVisibility($patientId: Long!, $itemId: Long!, $isVisible: Boolean!) {
    setMeasurementItemVisibility(patientId: $patientId, measurementItemId: $itemId, isVisible: $isVisible) {
      isVisible
    }
  }
`);

/** 一度に読めるのは 1 年分まで */
const DAYS_TO_SHOW = 364;
/** 表に並べる記録の数 */
const COLUMNS = 8;

/** S07 データのうち、グラフと表（UC-030） */
export function TablesView({ patient, now, categories, header, onInput, children }: DataViewProps) {
  const today = now.slice(0, 10);
  const [name, setName] = useState<string | null>(null);
  const [dialog, setDialog] = useState<"項目" | "印刷" | null>(null);
  const category = categories.find((c) => c.name === name) ?? categories[0];
  const sheet = useMeasurementSheet(patient.id, category?.id);
  const query = useMeasurements(patient.id, category?.id, addDays(today, -DAYS_TO_SHOW), today);
  const items = sheet.data?.filter(({ isVisible }) => isVisible);

  return (
    <PatientLayout patientId={patient.id} now={now} currentTab="データ">
      {header}
      <div className="flex items-center">
        <Chips label="分類" options={categories.map((c) => c.name)} value={category?.name ?? ""} onChange={setName} />
        <Button variant="secondary" className="ml-auto" disabled={!sheet.data} onClick={() => setDialog("項目")}>
          出す項目
        </Button>
        <Button variant="secondary" className="ml-2" onClick={() => setDialog("印刷")}>
          印刷
        </Button>
        <Button className="ml-2 font-bold" disabled={!category} onClick={() => onInput(category)}>
          入力する
        </Button>
      </div>

      <Loaded query={sheet.error ? { ...sheet, data: undefined } : { ...query, data: items && query.data }}>
        {(measurements) => (
          <>
            {measurements.length > 0 && (
              <div className="grid grid-cols-3 gap-3 empty:hidden">
                {groupForCharts(
                  items!.filter(({ item }) => item.inputType === "数字" || item.inputType === "合計"),
                ).map((group) => (
                  <VitalChart key={group.title} group={group} measurements={measurements} />
                ))}
              </div>
            )}
            <Section
              title={category.name}
              note="日時を押すと、直したり、履歴を見たりできます。H は高い、L は低い値です"
            >
              {measurements.length === 0 ? (
                <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">
                  まだ入力がありません。
                </p>
              ) : (
                <ValuesTable
                  items={items!}
                  measurements={measurements}
                  onOpen={({ record }) => onInput(category, { id: record.id, at: toLocal(record.recordedAt) })}
                />
              )}
            </Section>
          </>
        )}
      </Loaded>
      <MedicalCategoriesSection patientId={patient.id} today={today} />

      {dialog === "項目" && sheet.data && (
        <VisibleItemsDialog
          patientId={patient.id}
          categoryName={category.name}
          items={sheet.data}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog === "印刷" && (
        <PrintValuesDialog
          patient={patient}
          now={now}
          group={category?.name}
          until={today}
          onClose={() => setDialog(null)}
        />
      )}
      {children}
    </PatientLayout>
  );
}

/** 項目を縦、記録を横に、新しいものから並べる */
function ValuesTable({
  items,
  measurements,
  onOpen,
}: {
  items: SheetItem[];
  measurements: Measurement[];
  onOpen: (measurement: Measurement) => void;
}) {
  return (
    <div className="overflow-x-auto">
      <DataTable
        rows={items.map(({ item }) => ({ ...item, id: String(item.id) }))}
        title={(item) => item.name}
        titleHeader="項目"
        detail={(item) => item.unit}
        columns={measurements
          .slice(-COLUMNS)
          .reverse()
          .map((measurement) => {
            const at = toLocal(measurement.record.recordedAt);
            return {
              header: (
                <Button
                  variant="ghost"
                  size="xs"
                  className="-ml-1.5 text-info hover:text-info"
                  title={`${measurement.recordedBy}が入力`}
                  onClick={() => onOpen(measurement)}
                >
                  {formatShortDate(at).slice(3)} {formatTime(at)}
                  {measurement.updatedBy && "＊"}
                </Button>
              ),
              key: String(measurement.record.id),
              width: "w-26",
              cell: (item: Omit<SheetItem["item"], "id"> & { id: string }) => {
                const found = measurement.values.find((v) => String(v.measurementItemId) === item.id);
                if (!found) return "―";
                return (
                  <span className="inline-flex items-center gap-1.5">
                    {formatValue(item, found.value)}
                    {found.abnormalFlag && <Badge variant="problem">{found.abnormalFlag}</Badge>}
                    {found.memo && (
                      <Badge variant="pending" title={found.memo}>
                        メモ
                      </Badge>
                    )}
                  </span>
                );
              },
            };
          })}
      />
    </div>
  );
}

/** 患者ごとに、出す項目を選ぶ（A2 の 3） */
function VisibleItemsDialog({
  patientId,
  categoryName,
  items,
  onClose,
}: {
  patientId: number;
  categoryName: string;
  items: SheetItem[];
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${categoryName}に出す項目`}
      description="この患者の表、入力、カレンダーに効きます。前に入れた値は消えません。"
      fields={[
        {
          name: "shown",
          label: "出す項目",
          type: "multi",
          options: items.map(({ item }) => ({ value: String(item.id), label: item.name })),
        },
      ]}
      initial={{
        shown: items
          .filter(({ isVisible }) => isVisible)
          .map(({ item }) => item.id)
          .join(SEPARATOR),
      }}
      validate={(values) => ({ shown: values.shown ? undefined : "一つは残してください。" })}
      onSave={async (values) => {
        const shown = values.shown.split(SEPARATOR).map(Number);
        for (const { item, isVisible } of items) {
          if (shown.includes(item.id) === isVisible) continue;
          await act(SET_VISIBILITY, { patientId, itemId: item.id, isVisible: !isVisible });
        }
        onClose();
      }}
    />
  );
}
