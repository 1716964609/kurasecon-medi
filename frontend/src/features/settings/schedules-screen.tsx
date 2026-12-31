"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FormDialog, SEPARATOR } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { RegularPrescriptionPlansQuery, RegularPrescriptionScheduleInput } from "@/gql/graphql";
import { formatDate, formatDateTime, formatShortDate, toLocal, toOffset } from "@/lib/format";
import { useAllWards, useWards } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useCan } from "./permissions";
import { SettingsLayout } from "./settings-layout";

const PLANS = graphql(`
  query RegularPrescriptionPlans {
    regularPrescriptionPlans {
      schedule {
        id
        name
        cycleDays
        prescriptionWeekday
        deadlineDaysBefore
        deadlineTime
        appliedFrom
      }
      wardIds
      dates {
        id
        prescriptionDate
        deadlineAt
        isModified
      }
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterRegularPrescriptionSchedule($input: RegularPrescriptionScheduleInput!) {
    registerRegularPrescriptionSchedule(input: $input) {
      schedule {
        id
      }
    }
  }
`);

const ADD_DATE = graphql(`
  mutation AddRegularPrescriptionDate($scheduleId: Long!, $date: Date!, $deadlineAt: DateTime) {
    addRegularPrescriptionDate(scheduleId: $scheduleId, date: $date, deadlineAt: $deadlineAt) {
      id
    }
  }
`);

const CHANGE_DATE = graphql(`
  mutation ChangeRegularPrescriptionDate($id: Long!, $date: Date!, $deadlineAt: DateTime) {
    changeRegularPrescriptionDate(id: $id, date: $date, deadlineAt: $deadlineAt) {
      id
    }
  }
`);

const REMOVE_DATE = graphql(`
  mutation RemoveRegularPrescriptionDate($id: Long!) {
    removeRegularPrescriptionDate(id: $id)
  }
`);

type Plan = RegularPrescriptionPlansQuery["regularPrescriptionPlans"][number];
type PlanDate = Plan["dates"][number];
type Dialog =
  { kind: "ルール"; from?: Plan } | { kind: "足す"; plan: Plan } | { kind: "直す" | "消す"; date: PlanDate };

const WEEKDAYS = ["月", "火", "水", "木", "金", "土", "日"];
/** 初めに見せる処方日の数。1 年分が展開されている */
const FIRST_DATES = 6;

/** S36 定期処方の締切（UC-013） */
export function SchedulesScreen() {
  const query = useData(PLANS, {});
  const act = useAction();
  const canEdit = useCan("定期処方締切の設定");
  const now = useNow() ?? "";
  const wards = useAllWards();
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);
  const wardName = (id: number) => wards.find(({ ward }) => ward.id === id)?.ward.name ?? "―";
  const plans = (query.data?.regularPrescriptionPlans ?? []).toSorted((a, b) =>
    b.schedule.appliedFrom.localeCompare(a.schedule.appliedFrom),
  );
  /** すべての病棟が、もっと新しいルールに替わる日。替わらなければ空 */
  const replacedFrom = ({ schedule, wardIds }: Plan) => {
    const starts = wardIds.map((id) =>
      plans
        .filter((other) => other.schedule.appliedFrom > schedule.appliedFrom)
        .filter((other) => other.wardIds.some((otherId) => wardName(otherId) === wardName(id)))
        .map((other) => other.schedule.appliedFrom)
        .toSorted()
        .at(0),
    );
    return starts.includes(undefined) ? undefined : starts.toSorted().at(-1);
  };

  return (
    <SettingsLayout current="定期処方の締切">
      <ScreenTitle title="定期処方の締切" note="入院中の内服薬が対象です。祝日でも自動では動かしません">
        <Button className="font-bold" disabled={!canEdit} onClick={() => setDialog({ kind: "ルール" })}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          ルールを追加
        </Button>
      </ScreenTitle>
      {!canEdit && (
        <Notice tone="info" className="mb-4">
          見るだけです。変えるには「定期処方締切の設定」の権限が要ります。この権限は、医師が付けます。
        </Notice>
      )}
      <Loaded query={query}>
        {() => (
          <div className="flex flex-col gap-8">
            {plans.length === 0 && (
              <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">
                ルールはまだありません。
              </p>
            )}
            {plans.map((plan) => (
              <PlanSection
                key={plan.schedule.id}
                plan={plan}
                wardNames={plan.wardIds.map(wardName).join(SEPARATOR)}
                replacedFrom={replacedFrom(plan)}
                canEdit={canEdit}
                now={now}
                onOpen={setDialog}
              />
            ))}
          </div>
        )}
      </Loaded>

      {dialog?.kind === "ルール" && <RuleDialog from={dialog.from} today={now.slice(0, 10)} onClose={close} />}
      {(dialog?.kind === "足す" || dialog?.kind === "直す") && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title={
            dialog.kind === "足す" ? "処方日を足す" : `${formatShortDate(dialog.date.prescriptionDate)} の処方日を直す`
          }
          fields={[
            { name: "date", label: "処方日", type: "date", required: true },
            { name: "deadline", label: "締切（空なら、ルールどおり）", type: "datetime-local" },
          ]}
          initial={
            dialog.kind === "直す"
              ? { date: dialog.date.prescriptionDate, deadline: toLocal(dialog.date.deadlineAt) }
              : undefined
          }
          onSave={async ({ date, deadline }) => {
            const variables = { date, deadlineAt: deadline ? toOffset(deadline) : null };
            if (dialog.kind === "足す") await act(ADD_DATE, { scheduleId: dialog.plan.schedule.id, ...variables });
            else await act(CHANGE_DATE, { id: dialog.date.id, ...variables });
            close();
          }}
        />
      )}
      <ConfirmDialog
        open={dialog?.kind === "消す"}
        onOpenChange={close}
        title="処方日を消しますか"
        description={
          dialog?.kind === "消す" && `${formatDate(dialog.date.prescriptionDate)} を、定期処方の日から外します。`
        }
        action="消す"
        onConfirm={() => dialog?.kind === "消す" && act(REMOVE_DATE, { id: dialog.date.id })}
      />
    </SettingsLayout>
  );
}

function PlanSection({
  plan,
  wardNames,
  replacedFrom,
  canEdit,
  now,
  onOpen,
}: {
  plan: Plan;
  wardNames: string;
  replacedFrom: string | undefined;
  canEdit: boolean;
  now: string;
  onOpen: (dialog: Dialog) => void;
}) {
  const [showsAll, setShowsAll] = useState(false);
  const { schedule } = plan;
  const isReplaced = replacedFrom !== undefined && replacedFrom <= now.slice(0, 10);
  const dates = plan.dates.filter(
    ({ prescriptionDate: date }) => date >= now.slice(0, 10) && (!replacedFrom || date < replacedFrom),
  );
  return (
    <Section
      title={schedule.name}
      note={`${wardNames}　${schedule.cycleDays}日ごと（${schedule.prescriptionWeekday}曜日）　締切は ${schedule.deadlineDaysBefore} 日前の ${schedule.deadlineTime.slice(0, 5)}　${formatShortDate(schedule.appliedFrom)} から`}
      actions={
        isReplaced ? (
          <Badge variant="outline">新しいルールに替わりました</Badge>
        ) : (
          <>
            {replacedFrom && (
              <Badge variant="outline" className="self-center">
                {formatShortDate(replacedFrom)} から新しいルールに替わります
              </Badge>
            )}
            <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => onOpen({ kind: "足す", plan })}>
              日を足す
            </Button>
            <Button
              variant="secondary"
              size="sm"
              disabled={!canEdit}
              onClick={() => onOpen({ kind: "ルール", from: plan })}
            >
              ルールを変える
            </Button>
          </>
        )
      }
    >
      {!isReplaced && (
        <DataTable
          rows={(showsAll ? dates : dates.slice(0, FIRST_DATES)).map((date) => ({
            ...date,
            id: String(date.id),
            date,
          }))}
          title={(row) => formatDate(row.prescriptionDate)}
          titleHeader="処方日"
          empty="これからの処方日はありません。"
          columns={[
            {
              header: "締切",
              width: "w-52",
              cell: (row) => (
                <span className="flex items-center gap-2">
                  {formatDateTime(row.deadlineAt)}
                  {row.deadlineAt.slice(0, 16) < now.slice(0, 16) && <Badge variant="outline">締切済み</Badge>}
                </span>
              ),
            },
            {
              header: "決め方",
              width: "w-32",
              cell: (row) => (row.isModified ? <Badge variant="info">手で変更</Badge> : "ルールどおり"),
            },
            {
              header: "操作",
              width: "w-32",
              cell: ({ date }) => (
                <span className="flex gap-1">
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-info hover:text-info"
                    disabled={!canEdit}
                    onClick={() => onOpen({ kind: "直す", date })}
                  >
                    直す
                  </Button>
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-muted-foreground"
                    disabled={!canEdit}
                    onClick={() => onOpen({ kind: "消す", date })}
                  >
                    消す
                  </Button>
                </span>
              ),
            },
          ]}
        />
      )}
      {!isReplaced && !showsAll && dates.length > FIRST_DATES && (
        <Button variant="secondary" className="self-center" onClick={() => setShowsAll(true)}>
          {dates.length} 日分をすべて見る
        </Button>
      )}
    </Section>
  );
}

/** ルールは上書きせず、適用開始日から新しいルールに替える */
function RuleDialog({ from, today, onClose }: { from?: Plan; today: string; onClose: () => void }) {
  const act = useAction();
  const wards = useWards(today);
  const usable = (id: number) => wards.some(({ value }) => value === String(id));
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={from ? "ルールを変える" : "ルールを追加"}
      description={from && "適用開始日から、選んだ病棟では新しいルールを使います。手で変えた処方日は、引き継ぎません。"}
      fields={[
        { name: "name", label: "ルール名", required: true },
        { name: "wardIds", label: "病棟", type: "multi", options: wards, required: true },
        {
          name: "cycleDays",
          label: "周期",
          type: "select",
          options: [
            { value: "7", label: "7日" },
            { value: "14", label: "14日" },
          ],
          required: true,
          width: "half",
        },
        { name: "weekday", label: "処方の曜日", type: "select", options: WEEKDAYS, required: true, width: "half" },
        {
          name: "deadlineDaysBefore",
          label: "締切（1～7 日前）",
          type: "number",
          unit: "日前",
          required: true,
          width: "half",
        },
        { name: "deadlineTime", label: "締切の時刻", type: "time", required: true, width: "half" },
        { name: "appliedFrom", label: "適用開始日", type: "date", required: true },
      ]}
      initial={
        from
          ? {
              name: from.schedule.name,
              wardIds: from.wardIds.filter(usable).join(SEPARATOR),
              cycleDays: String(from.schedule.cycleDays),
              weekday: from.schedule.prescriptionWeekday,
              deadlineDaysBefore: String(from.schedule.deadlineDaysBefore),
              deadlineTime: from.schedule.deadlineTime.slice(0, 5),
              appliedFrom: "",
            }
          : { appliedFrom: today }
      }
      onSave={async (values) => {
        await act(REGISTER, {
          input: {
            name: values.name,
            wardIds: values.wardIds.split(SEPARATOR).map(Number),
            cycleDays: Number(values.cycleDays),
            prescriptionWeekday: values.weekday as RegularPrescriptionScheduleInput["prescriptionWeekday"],
            deadlineDaysBefore: Number(values.deadlineDaysBefore),
            deadlineTime: values.deadlineTime,
            appliedFrom: values.appliedFrom,
          },
        });
        onClose();
      }}
    />
  );
}
