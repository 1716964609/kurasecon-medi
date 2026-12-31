"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog, SEPARATOR, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import type { PrescriptionSchedule } from "@/fake/types";
import { addDays, formatDate, formatDateTime, formatShortDate } from "@/lib/format";
import { SettingsLayout } from "./settings-layout";

const WEEKDAYS = ["日", "月", "火", "水", "木", "金", "土"];
/** 先の何週間分を展開するか */
const WEEKS_AHEAD = 8;

type Rule = Omit<PrescriptionSchedule, "id" | "dates">;

/** ルールから、これからの処方日と締切を展開する（UC-013 の手順 4） */
function expand(rule: Rule, today: string): PrescriptionSchedule["dates"] {
  let on = rule.startDate;
  while (WEEKDAYS[new Date(`${on}T00:00:00Z`).getUTCDay()] !== rule.weekday) on = addDays(on, 1);
  const dates: PrescriptionSchedule["dates"] = [];
  for (; on <= addDays(today, WEEKS_AHEAD * 7); on = addDays(on, rule.cycle)) {
    if (on >= today)
      dates.push({ on, deadline: `${addDays(on, -rule.deadlineDays)}T${rule.deadlineTime}`, isManual: false });
  }
  return dates;
}

/** S36 定期処方の締切（UC-013） */
export function SchedulesScreen() {
  const { data, update } = useFakeStore();
  const [editing, setEditing] = useState<PrescriptionSchedule | "追加" | null>(null);
  const [dateTarget, setDateTarget] = useState<{ schedule: PrescriptionSchedule; on?: string } | null>(null);

  const today = data.now.slice(0, 10);
  const canEdit = data.staffMembers.some(
    (s) => s.name === data.currentStaff && s.permissions.includes("定期処方締切の設定"),
  );
  const wardNames = (ids: string[]) =>
    data.wards
      .filter((w) => ids.includes(w.id))
      .map((w) => w.name)
      .join("、");
  const current = editing === "追加" ? null : editing;

  function save(values: FormValues) {
    const rule: Rule = {
      name: values.name,
      wardIds: data.wards.filter((w) => values.wards.split(SEPARATOR).includes(w.name)).map((w) => w.id),
      cycle: Number(values.cycle.replace("日", "")) as Rule["cycle"],
      weekday: values.weekday,
      deadlineDays: Number(values.deadlineDays),
      deadlineTime: values.deadlineTime,
      startDate: values.startDate,
    };
    update((d) => ({
      prescriptionSchedules: current
        ? d.prescriptionSchedules.map((s) => (s.id === current.id ? { ...s, ...rule, dates: expand(rule, today) } : s))
        : [...d.prescriptionSchedules, { ...rule, id: nextId(d.prescriptionSchedules), dates: expand(rule, today) }],
    }));
    setEditing(null);
  }

  function changeDates(id: string, next: (dates: PrescriptionSchedule["dates"]) => PrescriptionSchedule["dates"]) {
    update((d) => ({
      prescriptionSchedules: d.prescriptionSchedules.map((s) =>
        s.id === id ? { ...s, dates: next(s.dates).toSorted((a, b) => a.on.localeCompare(b.on)) } : s,
      ),
    }));
  }

  return (
    <SettingsLayout current="定期処方の締切">
      <ScreenTitle title="定期処方の締切" note="入院中の内服薬が対象です。祝日でも自動では動かしません">
        <Button className="font-bold" disabled={!canEdit} onClick={() => setEditing("追加")}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          ルールを追加
        </Button>
      </ScreenTitle>
      {!canEdit && (
        <Notice tone="info" className="mb-4">
          見るだけです。変えるには「定期処方締切の設定」の権限が要ります。
        </Notice>
      )}
      <div className="flex flex-col gap-8">
        {data.prescriptionSchedules.map((schedule) => (
          <Section
            key={schedule.id}
            title={schedule.name}
            note={`${wardNames(schedule.wardIds)}　${schedule.cycle}日ごと（${schedule.weekday}曜日）　締切は ${schedule.deadlineDays} 日前の ${schedule.deadlineTime}`}
            actions={
              <>
                <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => setDateTarget({ schedule })}>
                  日を足す
                </Button>
                <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => setEditing(schedule)}>
                  ルールを直す
                </Button>
              </>
            }
          >
            <DataTable
              rows={schedule.dates.map((date) => ({ ...date, id: date.on }))}
              title={(d) => formatDate(d.on)}
              titleHeader="処方日"
              empty="これからの処方日はありません。"
              columns={[
                {
                  header: "締切",
                  width: "w-52",
                  cell: (d) => (
                    <span className="flex items-center gap-2">
                      {formatDateTime(d.deadline)}
                      {d.deadline < data.now && <Badge variant="outline">締切済み</Badge>}
                    </span>
                  ),
                },
                {
                  header: "決め方",
                  width: "w-32",
                  cell: (d) => (d.isManual ? <Badge variant="info">手で変更</Badge> : "ルールどおり"),
                },
                {
                  header: "操作",
                  width: "w-32",
                  cell: (d) => (
                    <span className="flex gap-1">
                      <Button
                        variant="ghost"
                        size="xs"
                        className="text-info hover:text-info"
                        disabled={!canEdit}
                        onClick={() => setDateTarget({ schedule, on: d.on })}
                      >
                        直す
                      </Button>
                      <Button
                        variant="ghost"
                        size="xs"
                        className="text-muted-foreground"
                        disabled={!canEdit}
                        onClick={() => changeDates(schedule.id, (dates) => dates.filter((x) => x.on !== d.on))}
                      >
                        消す
                      </Button>
                    </span>
                  ),
                },
              ]}
            />
          </Section>
        ))}
      </div>

      {editing && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setEditing(null)}
          title={current ? "ルールを直す" : "ルールを追加"}
          description={current ? "保存すると、手で変えた日も作り直します。" : undefined}
          fields={[
            { name: "name", label: "ルール名", required: true },
            { name: "wards", label: "病棟", type: "multi", options: data.wards.map((w) => w.name), required: true },
            { name: "cycle", label: "周期", type: "select", options: ["7日", "14日"], required: true, width: "half" },
            { name: "weekday", label: "処方の曜日", type: "select", options: WEEKDAYS, required: true, width: "half" },
            {
              name: "deadlineDays",
              label: "締切（何日前か）",
              type: "number",
              unit: "日前",
              required: true,
              width: "half",
            },
            { name: "deadlineTime", label: "締切の時刻", type: "time", required: true, width: "half" },
            { name: "startDate", label: "適用開始日", type: "date", required: true },
          ]}
          initial={
            current
              ? {
                  name: current.name,
                  wards: wardNames(current.wardIds),
                  cycle: `${current.cycle}日`,
                  weekday: current.weekday,
                  deadlineDays: String(current.deadlineDays),
                  deadlineTime: current.deadlineTime,
                  startDate: current.startDate,
                }
              : { cycle: "7日", deadlineDays: "2", deadlineTime: "15:00", startDate: today }
          }
          validate={({ deadlineDays, wards }) => ({
            // BR-082
            deadlineDays:
              Number(deadlineDays) < 1 || Number(deadlineDays) > 7 ? "1～7 日前にしてください。" : undefined,
            wards: data.prescriptionSchedules.some(
              (s) =>
                s.id !== current?.id && wards?.split(SEPARATOR).some((name) => wardNames(s.wardIds).includes(name)),
            )
              ? "この病棟には、もうルールがあります。"
              : undefined,
          })}
          onSave={save}
        />
      )}
      {dateTarget && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDateTarget(null)}
          title={dateTarget.on ? `${formatShortDate(dateTarget.on)} の処方日を直す` : "処方日を足す"}
          fields={[
            { name: "on", label: "処方日", type: "date", required: true },
            { name: "deadline", label: "締切", type: "datetime-local", required: true },
          ]}
          initial={{
            on: dateTarget.on ?? "",
            deadline: dateTarget.schedule.dates.find((d) => d.on === dateTarget.on)?.deadline ?? "",
          }}
          validate={({ on, deadline }) => ({
            deadline: deadline.slice(0, 10) >= on ? "処方日より前にしてください。" : undefined,
          })}
          onSave={({ on, deadline }) => {
            changeDates(dateTarget.schedule.id, (dates) => [
              ...dates.filter((d) => d.on !== dateTarget.on && d.on !== on),
              { on, deadline, isManual: true },
            ]);
            setDateTarget(null);
          }}
        />
      )}
    </SettingsLayout>
  );
}
