"use client";

import { ChevronRightIcon } from "lucide-react";
import Link from "next/link";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { scheduledTimeOf, TASK_STATUS_VARIANT } from "@/features/administration/administration";
import { usePatientCalendar } from "@/features/calendar/patient-calendar";
import { latestOrdersOf, useLabResults } from "@/features/lab-results/lab-results";
import { groupForCharts } from "@/features/measurements/vital-chart";
import { useMeasurementSheet } from "@/features/measurements/measurement-sheet";
import { describeMedicines } from "@/features/orders/order-summary";
import { usePatientRecords } from "@/features/records/patient-records";
import { parseRecord } from "@/features/records/record-content";
import { useRequestRows } from "@/features/requests/request-rows";
import { useVitalsCategory } from "@/features/wards/ward-vitals";
import { formatTime, toLocal } from "@/lib/format";
import { useMe } from "@/lib/use-me";
import { cn } from "@/lib/utils";
import { describeAt, monthDay } from "./describe-stay";
import { Card } from "./phone-page";
import type { ChartPartProps } from "./patient-screen";
import { latestOf, useRecentVitals } from "./vitals";

/** 要点に出す、異常のあった検査の数。残りは「検査」で見る */
const LABS_TO_SHOW = 5;

/** 病室の前で、まず知りたいこと。入院の日数、いちばん新しい値、今日の注射、異常のあった検査、新しい記録 */
export function PatientOverview({ patient, now, stay, onOpen }: ChartPartProps) {
  const today = now.slice(0, 10);
  const isDoctor = useMe()?.staff.role === "医師";
  return (
    <>
      {stay && (
        <Card label="入院">
          <p className="text-base">
            <strong>{stay.dayNumber} 日目</strong>
            {stay.plannedDischargeOn && <span className="ml-3">{monthDay(stay.plannedDischargeOn)} 退院予定</span>}
          </p>
          <p className="text-[0.8125rem] text-muted-foreground">
            {[`${stay.ward.name} ${stay.place}`, stay.department?.name, stay.doctor?.name].filter(Boolean).join("　")}
          </p>
        </Card>
      )}
      {isDoctor && <WaitingForMe patientId={patient.id} today={today} />}
      <LatestVitals patientId={patient.id} today={today} onOpen={() => onOpen("検温")} />
      <TodayInjections patientId={patient.id} today={today} />
      <AbnormalLabs patientId={patient.id} today={today} onOpen={() => onOpen("検査")} />
      <LatestRecord patientId={patient.id} today={today} onOpen={() => onOpen("記録")} />
    </>
  );
}

/** この患者の、自分が承認するもの */
function WaitingForMe({ patientId, today }: { patientId: number; today: string }) {
  const staffId = useMe()?.staff.id;
  const { data } = useRequestRows(today, { usesHints: false, isDoctor: true });
  const count = data?.filter(
    (row) => row.view === "承認待ち" && row.patient.id === patientId && row.doctorId === staffId,
  ).length;
  if (!count) return null;
  return (
    <Link
      href="/m/orders"
      className="flex h-12 items-center gap-2 rounded-xl bg-pending-soft px-4 font-bold text-pending outline-none focus-visible:ring-2 focus-visible:ring-ring"
    >
      承認待ち
      <span className="ml-auto">{count}件</span>
      <ChevronRightIcon className="size-5" aria-hidden />
    </Link>
  );
}

function LatestVitals({ patientId, today, onOpen }: { patientId: number; today: string; onOpen: () => void }) {
  const sheet = useMeasurementSheet(patientId, useVitalsCategory()).data;
  const records = useRecentVitals([patientId], today).recordsOf(patientId);
  if (!sheet || records.length === 0) return null;
  return (
    <OpenCard label={`検温　${describeAt(records[0].record.recordedAt, today)}`} onOpen={onOpen} more="動きを見る">
      <dl className="grid grid-cols-3 gap-x-3 gap-y-2">
        {groupForCharts(sheet.filter(({ item, isVisible }) => isVisible && item.inputType === "数字")).map(
          ({ title, items }) => {
            const values = items.map(({ item }) => latestOf(records, item.id));
            if (!values[0]) return null;
            return (
              <div key={title}>
                <dt className="truncate text-xs text-muted-foreground">{title}</dt>
                <dd
                  className={cn(
                    "text-lg font-bold whitespace-nowrap",
                    values.some((value) => value?.abnormalFlag) && "text-problem",
                  )}
                >
                  {values.map((value) => value?.value ?? "―").join("/")}
                  <span className="ml-0.5 text-xs font-normal text-muted-foreground">{items[0].item.unit}</span>
                </dd>
                {/* ほかより前に測った値は、いつのものかを添える */}
                {values[0].at !== records[0].record.recordedAt && (
                  <dd className="text-xs text-muted-foreground">{describeAt(values[0].at, today)}</dd>
                )}
              </div>
            );
          },
        )}
      </dl>
    </OpenCard>
  );
}

function TodayInjections({ patientId, today }: { patientId: number; today: string }) {
  const rows = usePatientCalendar(patientId, today, today).data?.rows ?? [];
  const doses = rows
    .flatMap(({ rp, doses }) => (rp ? doses.map((dose) => ({ ...dose, rp })) : []))
    .sort((a, b) => (a.task.scheduledTime ?? "").localeCompare(b.task.scheduledTime ?? ""));
  if (doses.length === 0) return null;
  return (
    <Card label="今日の注射">
      <ul className="divide-y">
        {doses.map(({ task, rp, status }) => (
          <li key={task.id} className="flex items-center gap-3 py-2">
            <strong className="w-11 flex-none text-base">{scheduledTimeOf(task)}</strong>
            <span className="min-w-0 flex-1">{describeMedicines(rp)}</span>
            <Badge variant={TASK_STATUS_VARIANT[status]}>{status}</Badge>
          </li>
        ))}
      </ul>
    </Card>
  );
}

function AbnormalLabs({ patientId, today, onOpen }: { patientId: number; today: string; onOpen: () => void }) {
  const categories = useLabResults(patientId, today).data?.labTestResults ?? [];
  const [latest, previous] = latestOrdersOf(categories, 2);
  if (!latest) return null;
  const resultOf = (row: (typeof rows)[number], orderId: number | undefined) =>
    row.cells.find((cell) => cell.orderId === orderId)?.result;
  const rows = categories.flatMap((category) => category.rows);
  const abnormal = rows.filter((row) => resultOf(row, latest.id)?.abnormalFlag);
  return (
    <OpenCard label={`検査の異常　${monthDay(latest.testedOn)}`} onOpen={onOpen} more="すべて見る">
      {abnormal.length === 0 ? (
        <p>基準値を外れたものはありません。</p>
      ) : (
        <ul className="divide-y">
          {abnormal.slice(0, LABS_TO_SHOW).map((row) => {
            const result = resultOf(row, latest.id)!;
            const before = resultOf(row, previous?.id);
            return (
              <li key={row.labTest.id} className="flex items-center gap-2 py-1.5">
                <span className="min-w-0 flex-1 truncate">{row.labTest.name}</span>
                {before && <span className="text-xs text-muted-foreground">前回 {before.value}</span>}
                <strong className="text-base">{result.value}</strong>
                <Badge variant="problem">{result.abnormalFlag}</Badge>
              </li>
            );
          })}
        </ul>
      )}
      {abnormal.length > LABS_TO_SHOW && (
        <p className="mt-1 text-xs text-muted-foreground">ほかに {abnormal.length - LABS_TO_SHOW} 件</p>
      )}
    </OpenCard>
  );
}

function LatestRecord({ patientId, today, onOpen }: { patientId: number; today: string; onOpen: () => void }) {
  const { inpatient, outpatientRecords } = usePatientRecords(patientId, today);
  const latest = [
    ...(inpatient.data ?? [])
      .flatMap(({ inpatientRecords }) => inpatientRecords)
      .filter(({ record }) => record.status !== "削除済")
      .map(({ type, author, record }) => ({ title: `${type.name}の記録`, by: author.name, record })),
    ...outpatientRecords.map((record) => ({ title: "外来診療録", by: "", record })),
  ].sort((a, b) => b.record.performedAt.localeCompare(a.record.performedAt))[0];
  if (!latest) return null;
  const at = toLocal(latest.record.performedAt);
  return (
    <OpenCard label="新しい記録" onOpen={onOpen} more="すべて見る">
      <p className="text-[0.8125rem] text-muted-foreground">
        <strong className="text-foreground">{latest.title}</strong>　{monthDay(at)} {formatTime(at)}　{latest.by}
      </p>
      <p className="mt-1 line-clamp-4 leading-relaxed whitespace-pre-wrap">{parseRecord(latest.record.content).text}</p>
    </OpenCard>
  );
}

/** 右上の文字を押すと、くわしい見出しに移る紙 */
function OpenCard({
  label,
  more,
  onOpen,
  children,
}: {
  label: string;
  more: string;
  onOpen: () => void;
  children: React.ReactNode;
}) {
  return (
    <section aria-label={label} className="paper flex flex-col rounded-xl px-4 pt-1.5 pb-3 shadow-raised">
      <div className="flex items-center justify-between">
        <h2 className="text-xs text-muted-foreground">{label}</h2>
        <Button variant="ghost" size="sm" className="-mr-3 px-3 text-primary" onClick={onOpen}>
          {more}
        </Button>
      </div>
      {children}
    </section>
  );
}
