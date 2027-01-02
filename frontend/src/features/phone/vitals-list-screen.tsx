"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { groupForCharts } from "@/features/measurements/vital-chart";
import { useVitalsCategory, useVitalSheets, type VitalSheet } from "@/features/wards/ward-vitals";
import { useWardStatus } from "@/features/wards/ward-status";
import { formatTime, toLocal } from "@/lib/format";
import { describeStay, monthDay } from "./describe-stay";
import { PatientCard } from "./patient-card";
import { EmptyCard, PhonePage } from "./phone-page";
import { inpatientsOf, usePhoneWard, WardSelect } from "./phone-ward";
import { latestOf, useRecentVitals, type VitalRecord } from "./vitals";
import { withNow } from "./with-now";

/** 検温する順に並べた、病棟の患者（UC-030 の A1） */
export const VitalsListScreen = withNow(function VitalsList({ today }) {
  const { ward } = usePhoneWard(today);
  const query = useWardStatus(today, ward?.id ?? null);
  const inpatients = ward ? inpatientsOf(query.data).filter((one) => one.ward.id === ward.id) : [];
  const sheets = useVitalSheets(ward?.id, useVitalsCategory()).data;
  const vitals = useRecentVitals(
    inpatients.map(({ patient }) => patient.id),
    today,
  );
  const [showsAll, setShowsAll] = useState(false);
  const remaining = inpatients.filter(({ patient }) => !vitals.isDoneToday(patient.id));
  const names = [`まだ ${vitals.isLoaded ? remaining.length : ""}`, `すべて ${inpatients.length}`];

  return (
    <PhonePage title={<WardSelect today={today} />}>
      <h1 className="text-lg font-bold">今日の検温</h1>
      <Chips
        label="出す患者"
        options={names}
        value={names[showsAll ? 1 : 0]}
        onChange={(name) => setShowsAll(name === names[1])}
      />
      <Loaded query={{ ...query, data: vitals.isLoaded ? query.data : undefined }}>
        {() => (
          <>
            {(showsAll ? inpatients : remaining).map((stay) => {
              const records = vitals.recordsOf(stay.patient.id);
              const sheet = sheets?.find(({ patient }) => patient.id === stay.patient.id);
              return (
                <PatientCard
                  key={stay.hospitalizationId}
                  href={`/m/vitals/${stay.patient.id}`}
                  patient={stay.patient}
                  alerts={stay.alerts}
                  detail={describeStay(stay, today)}
                >
                  {records[0] && sheet && <LastVitals record={records[0]} sheet={sheet} today={today} />}
                </PatientCard>
              );
            })}
            {inpatients.length === 0 ? (
              <EmptyCard>この病棟に入院中の患者はいません。</EmptyCard>
            ) : (
              !showsAll && remaining.length === 0 && <EmptyCard>今日の検温は、全員終わりました。</EmptyCard>
            )}
          </>
        )}
      </Loaded>
    </PhonePage>
  );
});

/** 前に測った値。氏名の下に一行で出す */
function LastVitals({ record, sheet, today }: { record: VitalRecord; sheet: VitalSheet; today: string }) {
  const at = toLocal(record.record.recordedAt);
  const isToday = at.startsWith(today);
  const shown = groupForCharts(sheet.items.filter(({ item }) => item.inputType === "数字"))
    .map(({ items }) => {
      const values = items.map(({ item }) => latestOf([record], item.id));
      return {
        id: items[0].item.id,
        text: values.every((value) => value)
          ? `${values.map((value) => value!.value).join("/")}${items[0].item.unit ?? ""}`
          : null,
        isAbnormal: values.some((value) => value?.abnormalFlag),
      };
    })
    .filter(({ text }) => text);
  return (
    <p className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-[0.8125rem]">
      <Badge variant={isToday ? "done" : "secondary"}>
        {isToday ? formatTime(at) : `前回 ${monthDay(at)} ${formatTime(at)}`}
      </Badge>
      {shown.slice(0, 4).map(({ id, text, isAbnormal }) => (
        <span key={id} className={isAbnormal ? "font-bold text-problem" : undefined}>
          {text}
        </span>
      ))}
    </p>
  );
}
