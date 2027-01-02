"use client";

import { useState } from "react";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import type { PatientScreenProps } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { formatValue } from "@/features/measurements/measurement-value";
import { addDays, formatDate, formatDateTime, formatShortDate, formatTime, toLocal } from "@/lib/format";
import { useMe } from "@/lib/use-me";
import { usePatientCalendar, type PatientCalendar } from "./patient-calendar";

export const LAB_RESULTS = "検体検査の結果";

/** 一度に印刷できる日数。7 日からは横向きにする（BR-250） */
const DAY_OPTIONS = Array.from({ length: 14 }, (_, index) => `${index + 1}日間`);
const LANDSCAPE_FROM = 7;

/** time は、検体検査の結果にはない */
type Value = { date: string; time?: string; text: string; flag: string | null };
type Group = { name: string; rows: { name: string; unit: string | null; values: Value[] }[] };

type Props = PatientScreenProps & {
  /** 一つの分類だけを印刷するとき */
  group?: string;
};

/** 数値と評価、検体検査の結果を、表にして印刷する（UC-075 の A7）。オーダーと記録は印刷しない */
export function PrintValuesDialog({
  until,
  onClose,
  ...props
}: Props & {
  /** 最後の日の初期値 */
  until: string;
  onClose: () => void;
}) {
  const [settings, setSettings] = useState<FormValues | null>(null);
  const { group } = props;

  if (settings) {
    const days = parseInt(settings.days);
    return (
      <PrintDialog
        open
        onOpenChange={(open) => !open && onClose()}
        title="印刷のプレビュー"
        fileName={[group ?? "数値と評価", props.patient.patientNumber, settings.until]}
        isLandscape={days >= LANDSCAPE_FROM}
      >
        <Page {...props} settings={settings} days={days} />
      </PrintDialog>
    );
  }
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={group ? `${group}を印刷` : "数値と評価を印刷"}
      description="オーダーと文書記録は印刷しません。"
      fields={[
        { name: "title", label: "表題", maxLength: 50 },
        { name: "until", label: "最後の日", type: "date", required: true, width: "half" },
        { name: "days", label: "期間", type: "select", options: DAY_OPTIONS, required: true, width: "half" },
        { name: "note", label: "備考", maxLength: 200 },
      ]}
      initial={{ title: group ?? "", until, days: "3日間" }}
      note={({ days }) =>
        parseInt(days) >= LANDSCAPE_FROM && <Notice tone="info">7 日以上なので、横向きの紙に印刷します。</Notice>
      }
      action="プレビュー"
      onSave={setSettings}
    />
  );
}

/** 期間の中に値のある行だけが届く。患者ごとに出さないと決めた項目も届かない（BR-250） */
function groupsOf({ measurements, labTestResults }: PatientCalendar, only?: string): Group[] {
  const categories = [...new Set(measurements.map(({ categoryName }) => categoryName))];
  const measured = categories.map((name): Group => ({
    name,
    rows: measurements
      .filter(({ categoryName }) => categoryName === name)
      .map(({ item, values }) => ({
        name: item.name,
        unit: item.unit,
        values: values.map(({ recordedAt, value, abnormalFlag }) => ({
          date: toLocal(recordedAt).slice(0, 10),
          time: formatTime(toLocal(recordedAt)),
          text: formatValue(item, value),
          flag: abnormalFlag,
        })),
      })),
  }));
  const tested = labTestResults
    .flatMap(({ rows }) => rows)
    .map(({ labTest, cells }) => ({
      name: labTest.name,
      unit: labTest.unit,
      values: cells.flatMap(({ testedOn, result }) =>
        result ? [{ date: testedOn, text: result.value, flag: result.abnormalFlag }] : [],
      ),
    }));
  return [...measured, ...(tested.length > 0 ? [{ name: LAB_RESULTS, rows: tested }] : [])].filter(
    ({ name }) => only === undefined || name === only,
  );
}

function Page({
  patient,
  now,
  group,
  settings: { title, until, note },
  days,
}: Props & { settings: FormValues; days: number }) {
  const dates = Array.from({ length: days }, (_, index) => addDays(until, index - days + 1));
  const query = usePatientCalendar(patient.id, dates[0], until);
  const institution = useMe()?.medicalInstitution.name;

  return (
    <Loaded query={query}>
      {(calendar) => {
        const groups = groupsOf(calendar, group);
        return (
          <>
            {title && <p className="text-center text-2xl font-bold">{title}</p>}
            <div className="flex justify-between text-sm">
              <div>
                <p className="text-lg font-bold">{patient.name} 様</p>
                <p>
                  患者番号 {patient.patientNumber}　{patient.birthDate && `${formatDate(patient.birthDate)}生`}　
                  {patient.sex}
                </p>
              </div>
              <div className="text-right">
                <p>
                  {formatDate(dates[0])} ～ {formatDate(until)}
                </p>
                <p>
                  {institution}　印刷 {formatDateTime(now)}
                </p>
              </div>
            </div>
            {groups.length === 0 && <p>この期間に、印刷する値はありません。</p>}
            {groups.map(({ name, rows }) => (
              <table key={name} className="w-full table-fixed border-collapse break-inside-avoid text-xs">
                <thead>
                  <tr>
                    <th scope="col" className="w-34 border border-neutral-400 px-2 py-1 text-left">
                      {name}
                    </th>
                    {dates.map((date) => (
                      <th key={date} scope="col" className="border border-neutral-400 py-1 font-normal">
                        {formatShortDate(date).slice(3)}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {rows.map((row) => (
                    <tr key={row.name}>
                      <th scope="row" className="border border-neutral-400 px-2 py-1 text-left font-normal">
                        {row.name}
                        {row.unit && <span className="ml-1 text-[0.625rem]">{row.unit}</span>}
                      </th>
                      {dates.map((date) => (
                        <td key={date} className="border border-neutral-400 px-0.5 py-1 text-center align-top">
                          <DayValues values={row.values.filter((value) => value.date === date)} />
                        </td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            ))}
            {note && (
              <div className="border-t border-black pt-3 text-sm">
                <p className="font-bold">備考</p>
                <p className="whitespace-pre-wrap">{note}</p>
              </div>
            )}
            <p className="mt-auto text-xs">H は高い、L は低い値です。</p>
          </>
        );
      }}
    </Loaded>
  );
}

/** 同じ日に二つ以上あるときは、時刻を添えてすべて出す（BR-250） */
function DayValues({ values }: { values: Value[] }) {
  return values.map(({ time, text, flag }, index) => (
    <span key={index} className="flex flex-wrap items-baseline justify-center gap-x-1.5">
      {values.length > 1 && time && <span className="text-[0.625rem]">{time}</span>}
      <span className={flag ? "font-bold" : undefined}>
        {text}
        {flag && ` ${flag}`}
      </span>
    </span>
  ));
}
