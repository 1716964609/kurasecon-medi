"use client";

import { useState } from "react";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import type { Patient } from "@/fake/types";
import { isAdultOn, judge, measurementsOf, totalScore, visibleItems } from "@/fake/screens/measurements/judge";
import { addDays, formatDate, formatDateTime, formatShortDate, formatTime } from "@/lib/format";
import { resultLinesOf } from "./build";

export const LAB_RESULTS = "検体検査の結果";

/** 一度に印刷できる日数。7 日からは横向きにする（BR-250） */
const DAY_OPTIONS = Array.from({ length: 14 }, (_, index) => `${index + 1}日間`);
const LANDSCAPE_FROM = 7;

type Value = { at: string; text: string; flag?: string | null };
type Group = { name: string; rows: { name: string; unit?: string; values: Value[] }[] };

/** 数値と評価、検体検査の結果を、表にして印刷する（UC-075 の A7）。オーダーと記録は印刷しない */
export function PrintValuesDialog({
  patient,
  group,
  until,
  onClose,
}: {
  patient: Patient;
  /** 一つの分類だけを印刷するとき */
  group?: string;
  /** 最後の日の初期値 */
  until: string;
  onClose: () => void;
}) {
  const [settings, setSettings] = useState<FormValues | null>(null);

  if (settings) {
    const days = parseInt(settings.days);
    return (
      <PrintDialog
        open
        onOpenChange={(open) => !open && onClose()}
        title="印刷のプレビュー"
        fileName={[group ?? "数値と評価", patient.patientNumber, settings.until]}
        isLandscape={days >= LANDSCAPE_FROM}
      >
        <Page patient={patient} group={group} settings={settings} days={days} />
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

/** 期間の中に値のある行だけを残す */
function groupsOf(data: FakeData, patient: Patient, from: string, to: string, only?: string): Group[] {
  const isAdult = isAdultOn(patient, data.now);
  const records = measurementsOf(data, patient);
  const categories = [...new Set(visibleItems(data, patient).map((item) => item.category))];
  const measured = categories.map((category): Group => {
    const items = visibleItems(data, patient, category);
    const own = records.filter((record) => record.category === category);
    return {
      name: category,
      rows: items.map((item) => ({
        name: item.name,
        unit: item.unit,
        values: own.flatMap(({ at, values }): Value[] => {
          if (item.inputType === "合計") return [{ at, text: `${totalScore(items, values)}点` }];
          const text = values[item.id];
          return text ? [{ at, text, flag: judge(item, text, isAdult) }] : [];
        }),
      })),
    };
  });
  const tested: Group = {
    name: LAB_RESULTS,
    rows: resultLinesOf(data, patient).map(({ item, cells }) => ({
      name: item.name,
      unit: item.unit,
      values: cells.map(({ at, result }) => ({ at, text: result.value, flag: result.flag })),
    })),
  };
  return [...measured, tested]
    .filter((group) => only === undefined || group.name === only)
    .map((group) => ({
      ...group,
      rows: group.rows
        .map((row) => ({ ...row, values: row.values.filter(({ at }) => at >= from && at < to) }))
        .filter((row) => row.values.length > 0),
    }))
    .filter((group) => group.rows.length > 0);
}

function Page({
  patient,
  group,
  settings: { title, until, note },
  days,
}: {
  patient: Patient;
  group?: string;
  settings: FormValues;
  days: number;
}) {
  const { data } = useFakeStore();
  const dates = Array.from({ length: days }, (_, index) => addDays(until, index - days + 1));
  const groups = groupsOf(data, patient, dates[0], addDays(until, 1), group);

  return (
    <>
      {title && <p className="text-center text-2xl font-bold">{title}</p>}
      <div className="flex justify-between text-sm">
        <div>
          <p className="text-lg font-bold">{patient.name} 様</p>
          <p>
            患者番号 {patient.patientNumber}　{patient.birthDate && `${formatDate(patient.birthDate)}生`}　{patient.sex}
          </p>
        </div>
        <div className="text-right">
          <p>
            {formatDate(dates[0])} ～ {formatDate(until)}
          </p>
          <p>
            {data.institution.name}　印刷 {formatDateTime(data.now)}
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
                {dates.map((date) => {
                  const values = row.values.filter(({ at }) => at.startsWith(date));
                  return (
                    <td key={date} className="border border-neutral-400 px-0.5 py-1 text-center align-top">
                      {values.map(({ at, text, flag }) => (
                        <span key={at} className="flex flex-wrap items-baseline justify-center gap-x-1.5">
                          {/* 同じ日に二つ以上あるときは、時刻を添えてすべて出す */}
                          {values.length > 1 && <span className="text-[0.625rem]">{formatTime(at)}</span>}
                          <span className={flag ? "font-bold" : undefined}>
                            {text}
                            {flag && ` ${flag}`}
                          </span>
                        </span>
                      ))}
                    </td>
                  );
                })}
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
}
