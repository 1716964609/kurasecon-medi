"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog, type FormField } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientLayout, withPatient } from "@/fake/screens/layout/patient-layout";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import type { FakeData } from "@/fake/data";
import { nextId, useFakeStore } from "@/fake/store";
import type { InpatientRecord, NursingPlan, Patient, RehabilitationRecord } from "@/fake/types";
import { addDays, formatDateTime, formatShortDate, formatTime, minutesBetween } from "@/lib/format";
import { RecordingDialog, type DraftKind } from "./recording-dialog";

/** 録音から作った記録の分類 */
const TYPE_OF_DRAFT: Record<DraftKind, string> = {
  診察SOAP: "入院",
  看護記録: "看護",
  リハビリ記録: "リハビリ",
  IC: "病状説明",
};
const MINUTES_PER_UNIT = 20;

type Dialog =
  | { kind: "記録"; record?: InpatientRecord }
  | { kind: "録音" }
  | { kind: "サマリー" }
  | { kind: "看護計画"; plan?: NursingPlan }
  | { kind: "計画の終了"; plan: NursingPlan }
  | { kind: "リハビリの実施" }
  | { kind: "削除"; record: InpatientRecord };

/** S06 記録（UC-028、UC-031、UC-032、UC-033、UC-052） */
export const RecordsScreen = withPatient(function Records({ patient }: { patient: Patient }) {
  const { data, update } = useFakeStore();
  const [filter, setFilter] = useState("すべて");
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = (open: boolean) => !open && setDialog(null);

  const records = data.records.filter((r) => r.patientId === patient.id);
  const plans = data.nursingPlans.filter((p) => p.patientId === patient.id);
  const rehabilitations = data.rehabilitationRecords.filter((r) => r.patientId === patient.id);
  const rehabilitationOrders = data.orders.filter(
    (o) => o.patientId === patient.id && o.kind === "リハビリ" && o.status === "有効",
  );
  const outpatient = data.sessions
    .filter((s) => s.patientId === patient.id)
    .flatMap((s) => {
      const content = data.documents.find((d) => d.sessionId === s.id)?.content;
      return content ? [{ session: s, content }] : [];
    });

  // どの職種の記録も、一つの時間の流れに並べる（UC-028 の手順 2）
  const entries = [
    ...records.map((r) => ({ type: r.type, at: r.at, node: <RecordCard record={r} onOpen={setDialog} /> })),
    ...outpatient.map(({ session, content }) => ({
      type: "外来",
      at: session.scheduledAt,
      node: (
        <Entry title="外来診療録" at={session.scheduledAt} by={`医師 ${session.doctor}`}>
          <Body>{content}</Body>
        </Entry>
      ),
    })),
    ...rehabilitations.map((r) => ({ type: "リハビリ", at: r.startedAt, node: <RehabilitationCard record={r} /> })),
    ...plans.map((p) => ({ type: "看護計画", at: p.startedAt, node: <PlanCard plan={p} onOpen={setDialog} /> })),
  ].sort((a, b) => b.at.localeCompare(a.at));
  const types = ["すべて", "外来", ...data.recordTypes, "看護計画"].filter(
    (type) => type === "すべて" || entries.some((e) => e.type === type),
  );
  const shown = entries.filter((e) => filter === "すべて" || e.type === filter);

  function saveRecord(type: string, content: string, at: string, record?: InpatientRecord) {
    // 職員が書いた診療録は、医師の承認を待つ（UC-046 の A1）
    const isDoctor = data.staffMembers.some((s) => s.name === data.currentStaff && s.role === "医師");
    const status = isDoctor || type !== "入院" ? "承認済" : "未承認";
    update((d) => ({
      records: record
        ? d.records.map((r) =>
            r.id === record.id
              ? {
                  ...r,
                  type,
                  content,
                  at,
                  status,
                  revisions: [...r.revisions, { by: d.currentStaff, at: d.now, content: r.content }],
                }
              : r,
          )
        : [
            ...d.records,
            {
              id: nextId(d.records),
              patientId: patient.id,
              type,
              author: d.currentStaff,
              at,
              content,
              status,
              revisions: [],
            },
          ],
    }));
    setDialog(null);
  }

  return (
    <PatientLayout
      patient={patient}
      currentTab="記録"
      panel={
        <>
          <h2 className="pl-1 text-[0.8125rem] font-bold">書く</h2>
          <ActionGroup>
            <ActionItem onClick={() => setDialog({ kind: "記録" })}>記録</ActionItem>
            <ActionItem onClick={() => setDialog({ kind: "録音" })}>録音して下書き</ActionItem>
            <ActionItem onClick={() => setDialog({ kind: "サマリー" })}>サマリーの下書き</ActionItem>
          </ActionGroup>
          <ActionGroup>
            <ActionItem onClick={() => setDialog({ kind: "看護計画" })}>看護計画</ActionItem>
            <ActionItem
              disabled={rehabilitationOrders.length === 0}
              title={rehabilitationOrders.length === 0 ? "有効なリハビリのオーダーがありません" : undefined}
              onClick={() => setDialog({ kind: "リハビリの実施" })}
            >
              リハビリの実施
            </ActionItem>
          </ActionGroup>
        </>
      }
    >
      <Chips label="記録の分類" options={types} value={filter} onChange={setFilter} />
      {shown.length === 0 && (
        <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">記録はまだありません。</p>
      )}
      <div className="flex max-w-4xl flex-col divide-y">
        {shown.map((entry, index) => (
          <div key={index} className="py-5 first:pt-0">
            {entry.node}
          </div>
        ))}
      </div>

      {dialog?.kind === "記録" && (
        <FormDialog
          open
          wide
          onOpenChange={close}
          title={dialog.record ? "記録を直す" : "記録を書く"}
          description={dialog.record && "直す前の内容は、履歴に残ります。"}
          fields={[
            { name: "type", label: "分類", type: "select", options: data.recordTypes, required: true, width: "half" },
            { name: "at", label: "実施日時", type: "datetime-local", required: true, width: "half" },
            ...data.recordTypes.map((type): FormField => ({
              name: "template",
              label: "ひな型",
              type: "select",
              options: templatesOf(data, type).map((t) => t.name),
              when: (v) => v.type === type && templatesOf(data, type).length > 0,
            })),
            { name: "content", label: "本文", type: "textarea", required: true },
          ]}
          initial={
            dialog.record
              ? { type: dialog.record.type, at: dialog.record.at, content: dialog.record.content }
              : { type: "入院", at: data.now }
          }
          onValuesChange={(values, changed) =>
            changed === "template"
              ? {
                  ...values,
                  content:
                    templatesOf(data, values.type).find((t) => t.name === values.template)?.content ?? values.content,
                }
              : values
          }
          onSave={({ type, at, content }) => saveRecord(type, content, at, dialog.record)}
        />
      )}
      <RecordingDialog
        open={dialog?.kind === "録音"}
        onOpenChange={close}
        onSave={({ kind, content, vitals }) => {
          if (vitals)
            update((d) => ({
              measurements: [
                ...d.measurements,
                {
                  id: nextId(d.measurements),
                  patientId: patient.id,
                  category: "バイタルサイン",
                  at: d.now,
                  by: d.currentStaff,
                  values: vitals,
                },
              ],
            }));
          saveRecord(TYPE_OF_DRAFT[kind], content, data.now);
        }}
      />
      {dialog?.kind === "サマリー" && (
        <SummaryDialog
          records={records}
          onClose={() => setDialog(null)}
          onSave={(c) => saveRecord("サマリー", c, data.now)}
        />
      )}
      {dialog?.kind === "看護計画" && (
        <PlanDialog patientId={patient.id} plan={dialog.plan} onClose={() => setDialog(null)} />
      )}
      {dialog?.kind === "計画の終了" && (
        <FormDialog
          open
          onOpenChange={close}
          title="看護計画を終える"
          description={dialog.plan.problem}
          fields={[
            { name: "endedAt", label: "終了日時", type: "datetime-local", required: true },
            { name: "endReason", label: "終了の理由", required: true },
          ]}
          initial={{ endedAt: data.now, endReason: "問題が解決した" }}
          action="終える"
          onSave={(values) => {
            update((d) => ({
              nursingPlans: d.nursingPlans.map((p) => (p.id === dialog.plan.id ? { ...p, ...values } : p)),
            }));
            setDialog(null);
          }}
        />
      )}
      {dialog?.kind === "リハビリの実施" && (
        <RehabilitationDialog patientId={patient.id} onClose={() => setDialog(null)} />
      )}
      {dialog?.kind === "削除" && (
        <ConfirmDialog
          open
          onOpenChange={close}
          title="記録を削除しますか"
          description="「削除済」になり、本文は見えなくなります。履歴は残ります。"
          action="削除する"
          onConfirm={() =>
            update((d) => ({
              records: d.records.map((r) => (r.id === dialog.record.id ? { ...r, status: "削除済" } : r)),
            }))
          }
        />
      )}
    </PatientLayout>
  );
});

function templatesOf(data: FakeData, type: string) {
  return data.recordTemplates.filter((t) => t.type === type);
}

function Entry({
  title,
  at,
  by,
  badge,
  actions,
  children,
}: {
  title: string;
  at: string;
  by: string;
  badge?: React.ReactNode;
  actions?: React.ReactNode;
  children: React.ReactNode;
}) {
  return (
    <article className="flex flex-col gap-2">
      <header className="flex items-center gap-2.5">
        <h2 className="text-[1.0625rem] font-bold">{title}</h2>
        <span className="font-medium">{formatDateTime(at)}</span>
        <span className="text-xs text-muted-foreground">{by}</span>
        {badge}
        <div className="ml-auto flex gap-1">{actions}</div>
      </header>
      {children}
    </article>
  );
}

function Body({ children }: { children: string }) {
  return <p className="rounded-lg bg-paper px-3.5 py-2.5 leading-relaxed whitespace-pre-wrap">{children}</p>;
}

function RecordCard({ record, onOpen }: { record: InpatientRecord; onOpen: (dialog: Dialog) => void }) {
  const [showsHistory, setShowsHistory] = useState(false);

  if (record.status === "削除済") {
    return (
      <Entry title={`${record.type}の記録`} at={record.at} by={record.author}>
        <p className="text-muted-foreground">この記録は削除されました。</p>
      </Entry>
    );
  }
  return (
    <Entry
      title={`${record.type}の記録`}
      at={record.at}
      by={record.author}
      badge={record.status === "未承認" && <Badge variant="pending">未承認</Badge>}
      actions={
        <>
          {record.revisions.length > 0 && (
            <Button variant="ghost" size="xs" onClick={() => setShowsHistory(!showsHistory)}>
              {showsHistory ? "履歴を閉じる" : "履歴"}
            </Button>
          )}
          <Button
            variant="ghost"
            size="xs"
            className="text-info hover:text-info"
            onClick={() => onOpen({ kind: "記録", record })}
          >
            直す
          </Button>
          <Button
            variant="ghost"
            size="xs"
            className="text-muted-foreground"
            onClick={() => onOpen({ kind: "削除", record })}
          >
            削除
          </Button>
        </>
      }
    >
      <Body>{record.content}</Body>
      {showsHistory && (
        <ul className="flex flex-col gap-2 border-l-2 pl-3.5">
          {record.revisions.map((revision, index) => (
            <li key={index} className="text-muted-foreground">
              <p className="text-xs">
                {formatDateTime(revision.at)}　{revision.by}が直す前
              </p>
              <p className="whitespace-pre-wrap">{revision.content}</p>
            </li>
          ))}
        </ul>
      )}
    </Entry>
  );
}

function PlanCard({ plan, onOpen }: { plan: NursingPlan; onOpen: (dialog: Dialog) => void }) {
  const { update } = useFakeStore();
  const isEnded = plan.endedAt !== undefined;

  return (
    <Entry
      title="看護計画"
      at={plan.startedAt}
      by={plan.problem}
      badge={isEnded && <Badge variant="outline">終了</Badge>}
      actions={
        isEnded ? (
          <Button
            variant="ghost"
            size="xs"
            onClick={() =>
              update((d) => ({
                nursingPlans: d.nursingPlans.map((p) =>
                  p.id === plan.id ? { ...p, endedAt: undefined, endReason: undefined } : p,
                ),
              }))
            }
          >
            再開する
          </Button>
        ) : (
          <>
            <Button
              variant="ghost"
              size="xs"
              className="text-info hover:text-info"
              onClick={() => onOpen({ kind: "看護計画", plan })}
            >
              直す
            </Button>
            <Button variant="ghost" size="xs" onClick={() => onOpen({ kind: "計画の終了", plan })}>
              終える
            </Button>
          </>
        )
      }
    >
      <Body>{plan.content}</Body>
      {isEnded && (
        <p className="text-xs text-muted-foreground">
          {formatDateTime(plan.endedAt!)} に終了　{plan.endReason}
        </p>
      )}
    </Entry>
  );
}

function RehabilitationCard({ record }: { record: RehabilitationRecord }) {
  const { update } = useFakeStore();
  return (
    <Entry
      title="リハビリの実施"
      at={record.startedAt}
      by={record.therapist}
      actions={
        !record.isDeleted && (
          <Button
            variant="ghost"
            size="xs"
            className="text-muted-foreground"
            onClick={() =>
              update((d) => ({
                rehabilitationRecords: d.rehabilitationRecords.map((r) =>
                  r.id === record.id ? { ...r, isDeleted: true } : r,
                ),
              }))
            }
          >
            削除
          </Button>
        )
      }
    >
      {record.isDeleted ? (
        <p className="text-muted-foreground">記録は削除されました。</p>
      ) : (
        <>
          <Body>{record.content}</Body>
          <p className="text-xs text-muted-foreground">
            {formatTime(record.startedAt)}～{formatTime(record.endedAt)}　{record.units}単位
          </p>
        </>
      )}
    </Entry>
  );
}

/** サマリーの下書き（UC-033）。見本では、期間の中の記録をつなげて作る */
function SummaryDialog({
  records,
  onClose,
  onSave,
}: {
  records: InpatientRecord[];
  onClose: () => void;
  onSave: (content: string) => void;
}) {
  const { data } = useFakeStore();
  const today = data.now.slice(0, 10);
  const [draft, setDraft] = useState<string | null>(null);
  const recordsBetween = (from: string, to: string) =>
    records
      .filter((r) => r.status !== "削除済" && r.at.slice(0, 10) >= from && r.at.slice(0, 10) <= to)
      .sort((a, b) => a.at.localeCompare(b.at));

  if (draft !== null) {
    return (
      <FormDialog
        key="draft"
        open
        wide
        onOpenChange={(open) => !open && onClose()}
        title="サマリーの下書き"
        fields={[
          { name: "content", label: "本文", type: "textarea", required: true },
          { name: "isChecked", label: "内容を確かめた", type: "check" },
        ]}
        initial={{ content: draft }}
        validate={({ isChecked }) => ({ content: isChecked ? undefined : "内容を確かめてから保存してください。" })}
        note={() => <Notice tone="pending">これは下書きです。確かめるまで、正式な記録になりません。</Notice>}
        onSave={({ content }) => onSave(content)}
      />
    );
  }
  return (
    <FormDialog
      key="period"
      open
      onOpenChange={(open) => !open && onClose()}
      title="サマリーを作る"
      fields={[
        {
          name: "type",
          label: "種類",
          type: "select",
          options: ["退院サマリー", "看護サマリー", "リハビリサマリー"],
          required: true,
        },
        { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
        { name: "endDate", label: "終了日", type: "date", required: true, width: "half" },
      ]}
      initial={{ type: "退院サマリー", startDate: addDays(today, -13), endDate: today }}
      validate={({ startDate, endDate }) => ({
        endDate:
          recordsBetween(startDate, endDate).length < 2
            ? "記録が少なすぎて、下書きを作れません。自分で書いてください。"
            : undefined,
      })}
      action="下書きを作る"
      onSave={({ type, startDate, endDate }) =>
        setDraft(
          `【${type}】${formatShortDate(startDate)}～${formatShortDate(endDate)}\n` +
            recordsBetween(startDate, endDate)
              .map((r) => `${formatShortDate(r.at)} ${r.type}：${r.content.replaceAll("\n", " ")}`)
              .join("\n"),
        )
      }
    />
  );
}

function PlanDialog({ patientId, plan, onClose }: { patientId: string; plan?: NursingPlan; onClose: () => void }) {
  const { data, update } = useFakeStore();
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={plan ? "看護計画を直す" : "看護計画を立てる"}
      fields={[
        {
          name: "problem",
          label: "看護問題（大／中／小）",
          type: "search",
          options: data.nursingProblems.map((p) => p.name),
          required: true,
          disabled: plan !== undefined,
        },
        { name: "content", label: "計画の内容", type: "textarea", required: true },
        { name: "startedAt", label: "開始日時", type: "datetime-local", required: true },
      ]}
      initial={
        plan ? { problem: plan.problem, content: plan.content, startedAt: plan.startedAt } : { startedAt: data.now }
      }
      onValuesChange={(values, changed) =>
        changed === "problem"
          ? { ...values, content: data.nursingProblems.find((p) => p.name === values.problem)?.template ?? "" }
          : values
      }
      onSave={(values) => {
        const fields = { problem: values.problem, content: values.content, startedAt: values.startedAt };
        update((d) => ({
          nursingPlans: plan
            ? d.nursingPlans.map((p) => (p.id === plan.id ? { ...p, ...fields } : p))
            : [...d.nursingPlans, { id: nextId(d.nursingPlans), patientId, ...fields }],
        }));
        onClose();
      }}
    />
  );
}

/** リハビリの実施（UC-052） */
function RehabilitationDialog({ patientId, onClose }: { patientId: string; onClose: () => void }) {
  const { data, update } = useFakeStore();
  const today = data.now.slice(0, 10);
  const orders = data.orders.flatMap((o) =>
    o.patientId === patientId && o.kind === "リハビリ" && o.status === "有効" ? [o] : [],
  );
  const labelOf = (order: (typeof orders)[number]) => `${order.values.category}　${order.values.diagnosis}`;
  const orderOf = (label: string) => orders.find((o) => labelOf(o) === label);

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="リハビリの実施"
      fields={[
        { name: "order", label: "オーダー", type: "select", options: orders.map(labelOf), required: true },
        { name: "date", label: "実施日", type: "date", required: true },
        { name: "startTime", label: "開始時刻", type: "time", required: true, width: "half" },
        { name: "endTime", label: "終了時刻", type: "time", required: true, width: "half" },
        { name: "units", label: "単位数", type: "number", unit: "単位", required: true, width: "half" },
        { name: "content", label: "内容", type: "textarea", required: true },
      ]}
      initial={{ order: orders[0] ? labelOf(orders[0]) : "", date: today, units: "1" }}
      validate={({ order: label, date, startTime, endTime, units }) => {
        const order = orderOf(label);
        const isOutside =
          !order?.startDate || date < order.startDate || (order.endDate !== undefined && date > order.endDate);
        const minutes = minutesBetween(`${date}T${startTime}`, `${date}T${endTime}`);
        return {
          date: isOutside ? "オーダーの期間の外です。" : undefined,
          endTime: startTime && endTime && minutes <= 0 ? "開始時刻より後にしてください。" : undefined,
          units:
            minutes > 0 && Number(units) > Math.floor(minutes / MINUTES_PER_UNIT)
              ? `${minutes} 分では ${Math.floor(minutes / MINUTES_PER_UNIT)} 単位までです。`
              : undefined,
        };
      }}
      note={({ order: label }) => {
        const order = orderOf(label);
        return (
          order && (
            <p className="text-xs text-muted-foreground">
              期間　{formatShortDate(order.startDate!)}～{order.endDate && formatShortDate(order.endDate)}　
              {order.values.therapies}
            </p>
          )
        );
      }}
      onSave={(v) => {
        const order = orderOf(v.order)!;
        update((d) => ({
          rehabilitationRecords: [
            ...d.rehabilitationRecords,
            {
              id: nextId(d.rehabilitationRecords),
              orderId: order.id,
              patientId,
              therapist: d.currentStaff,
              startedAt: `${v.date}T${v.startTime}`,
              endedAt: `${v.date}T${v.endTime}`,
              units: Number(v.units),
              content: v.content,
              isDeleted: false,
            },
          ],
          orders: d.orders.map((o) => (o.id === order.id ? { ...o, isPerformed: true } : o)),
        }));
        onClose();
      }}
    />
  );
}
