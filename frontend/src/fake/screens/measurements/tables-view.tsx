"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog, SEPARATOR } from "@/components/form-dialog";
import { PatientLayout } from "@/fake/screens/layout/patient-layout";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import type { MeasurementItem, MeasurementRecord, Patient } from "@/fake/types";
import { PrintValuesDialog } from "@/fake/screens/calendar/print-values";
import { formatShortDate, formatTime } from "@/lib/format";
import { isAdultOn, judge, measurementsOf, totalScore, visibleItems } from "./judge";
import { VitalChart } from "./vital-chart";

const VITALS = "バイタルサイン";

/** S07 データのうち、グラフと表（UC-030） */
export function TablesView({
  patient,
  header,
  onInput,
  children,
}: {
  patient: Patient;
  /** 見方の切り替え */
  header: React.ReactNode;
  onInput: (category: string, record?: MeasurementRecord) => void;
  children?: React.ReactNode;
}) {
  const { data, update } = useFakeStore();
  const categories = [...new Set(data.measurementItems.map((item) => item.category))];
  const [category, setCategory] = useState(VITALS);
  const [isAdding, setIsAdding] = useState(false);
  const [isChoosing, setIsChoosing] = useState(false);
  const [isPrinting, setIsPrinting] = useState(false);

  const isAdult = isAdultOn(patient, data.now);
  const allItems = data.measurementItems.filter((item) => item.category === category);
  const items = visibleItems(data, patient, category);
  const records = measurementsOf(data, patient)
    .filter((r) => r.category === category)
    .reverse();
  const isLongTermCare = data.hospitalizations.some(
    (h) =>
      h.patientId === patient.id &&
      h.status === "入院中" &&
      data.wards.find((w) => w.id === data.rooms.find((r) => r.id === h.roomId)?.wardId)?.type === "療養",
  );
  const medicalCategories = data.profileEntries.filter((e) => e.patientId === patient.id && e.kind === "医療区分");

  function valueCell(item: MeasurementItem, { values, memos }: MeasurementRecord) {
    if (item.inputType === "合計") return <strong>{totalScore(items, values)}点</strong>;
    const judgement = judge(item, values[item.id], isAdult);
    return (
      <span className="inline-flex items-center gap-1.5">
        {values[item.id] || "―"}
        {judgement && <Badge variant="problem">{judgement}</Badge>}
        {memos?.[item.id] && (
          <Badge variant="pending" title={memos[item.id]}>
            メモ
          </Badge>
        )}
      </span>
    );
  }

  return (
    <PatientLayout patient={patient} currentTab="データ">
      {header}
      <div className="flex items-center">
        <Chips label="分類" options={categories} value={category} onChange={setCategory} />
        <Button variant="secondary" className="ml-auto" onClick={() => setIsChoosing(true)}>
          出す項目
        </Button>
        <Button variant="secondary" className="ml-2" onClick={() => setIsPrinting(true)}>
          印刷
        </Button>
        <Button className="ml-2 font-bold" onClick={() => onInput(category)}>
          入力する
        </Button>
      </div>

      {category === VITALS && records.length > 0 && (
        <div className="grid grid-cols-3 gap-3">
          {items.map((item) => (
            <VitalChart key={item.id} item={item} records={[...records].reverse()} isAdult={isAdult} />
          ))}
        </div>
      )}

      <Section title={category} note="日時を押すと、直したり、履歴を見たりできます。H は高い、L は低い値です">
        {records.length === 0 ? (
          <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">まだ入力がありません。</p>
        ) : (
          <div className="overflow-x-auto">
            <DataTable
              rows={items}
              title={(item) => item.name}
              titleHeader="項目"
              detail={(item) => item.unit}
              columns={records.slice(0, 8).map((record) => ({
                header: (
                  <Button
                    variant="ghost"
                    size="xs"
                    className="-ml-1.5 text-info hover:text-info"
                    title={`${record.by}が入力`}
                    onClick={() => onInput(category, record)}
                  >
                    {formatShortDate(record.at).slice(3)} {formatTime(record.at)}
                    {record.revisions?.length ? "＊" : ""}
                  </Button>
                ),
                key: record.id,
                width: "w-26",
                cell: (item: MeasurementItem) => valueCell(item, record),
              }))}
            />
          </div>
        )}
      </Section>

      {isLongTermCare && (
        <Section
          title="医療区分"
          actions={
            <Button variant="secondary" size="sm" onClick={() => setIsAdding(true)}>
              登録する
            </Button>
          }
        >
          <DataTable
            rows={medicalCategories}
            title={(e) => e.values.medicalCategory}
            titleHeader="区分"
            columns={[
              { header: "対象", width: "w-1/2", cell: (e) => e.values.target },
              {
                header: "期間",
                width: "w-44",
                cell: (e) =>
                  `${formatShortDate(e.values.startDate)}～${e.values.endDate ? formatShortDate(e.values.endDate) : ""}`,
              },
            ]}
            empty="医療区分は、まだ登録していません。"
          />
        </Section>
      )}

      <FormDialog
        open={isAdding}
        onOpenChange={setIsAdding}
        title="医療区分を登録"
        fields={[
          {
            name: "medicalCategory",
            label: "医療区分",
            type: "select",
            options: ["医療区分１", "医療区分２", "医療区分３"],
            required: true,
          },
          { name: "target", label: "対象になる状態", required: true },
          { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
          { name: "endDate", label: "終了日", type: "date", width: "half" },
        ]}
        initial={{ startDate: data.now.slice(0, 10) }}
        onSave={(values) => {
          update((d) => ({
            profileEntries: [
              ...d.profileEntries,
              { id: nextId(d.profileEntries), patientId: patient.id, kind: "医療区分", values },
            ],
          }));
          setIsAdding(false);
        }}
      />
      <FormDialog
        open={isChoosing}
        onOpenChange={setIsChoosing}
        title={`${category}に出す項目`}
        description="この患者の表、入力、カレンダーに効きます。前に入れた値は消えません。"
        fields={[{ name: "shown", label: "出す項目", type: "multi", options: allItems.map((item) => item.name) }]}
        initial={{ shown: items.map((item) => item.name).join(SEPARATOR) }}
        validate={(values) => ({ shown: values.shown ? undefined : "一つは残してください。" })}
        onSave={(values) => {
          const shown = values.shown.split(SEPARATOR);
          const others = (data.hiddenItems[patient.id] ?? []).filter((id) => !allItems.some((item) => item.id === id));
          const hidden = allItems.filter((item) => !shown.includes(item.name)).map((item) => item.id);
          update((d) => ({ hiddenItems: { ...d.hiddenItems, [patient.id]: [...others, ...hidden] } }));
          setIsChoosing(false);
        }}
      />
      {isPrinting && (
        <PrintValuesDialog
          patient={patient}
          group={category}
          until={data.now.slice(0, 10)}
          onClose={() => setIsPrinting(false)}
        />
      )}
      {children}
    </PatientLayout>
  );
}
