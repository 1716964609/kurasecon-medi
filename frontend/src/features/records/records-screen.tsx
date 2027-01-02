"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientLayout, withPatient } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { MoreButton } from "@/components/more-button";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { CorrectDialog, ExplainDialog, ExplanationPrintDialog } from "@/features/explanations/explain-dialog";
import { useExplanationRecords, type ExplanationRecord } from "@/features/explanations/explanation";
import { usePatientOrders } from "@/features/orders/patient-orders";
import { useEncounters } from "@/features/patient/encounters";
import { StartVisit } from "@/features/reception/start-visit";
import { VisitsDialog } from "@/features/patient/visits-dialog";
import { graphql } from "@/gql";
import type { RecordDocumentFragment } from "@/gql/graphql";
import { addDays, formatDateTime, formatTime, toLocal, toOffset } from "@/lib/format";
import { useAction, useDataList, usePages } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { InpatientRecordDialog, type InpatientRecord } from "./inpatient-record-dialog";
import { EndPlanDialog, NursingPlanDialog, problemName, useNursingPlans, type NursingPlanView } from "./nursing-plans";
import { parseRecord } from "./record-content";
import { RecordImages } from "./record-images";
import { RecordingDialog } from "./recording-dialog";
import { RehabilitationDialog, useRehabilitations, type RehabilitationProgress } from "./rehabilitation-dialog";
import { RevisionsDialog } from "./revisions-dialog";
import { SummaryDialog } from "./summary-dialog";

const INPATIENT_RECORDS = graphql(`
  query InpatientRecords($hospitalizationId: Long!) {
    inpatientRecords(hospitalizationId: $hospitalizationId, includesDeleted: true) {
      aiConfirmedBy
      author {
        name
      }
      type {
        id
        name
      }
      record {
        ...RecordDocument
        format
        hospitalizationId
      }
    }
  }
`);

const OUTPATIENT_RECORDS = graphql(`
  query OutpatientRecords($sessionId: Long!, $before: DateTime!, $isFirst: Boolean!) {
    outpatientRecord(sessionId: $sessionId) @include(if: $isFirst) {
      record {
        ...RecordDocument
      }
    }
    pastOutpatientRecords(sessionId: $sessionId, before: $before) {
      ...RecordDocument
    }
  }
`);
/** pastOutpatientRecords が一度に返す件数。これより少なければ、続きはない */
const PAST_RECORDS = 20;

const DELETE_RECORD = graphql(`
  mutation DeleteInpatientRecord($id: Long!) {
    deleteInpatientRecord(id: $id) {
      record {
        id
      }
    }
  }
`);

const REOPEN_PLAN = graphql(`
  mutation ReopenNursingPlan($id: Long!) {
    reopenNursingPlan(id: $id) {
      plan {
        id
      }
    }
  }
`);

const DELETE_REHABILITATION = graphql(`
  mutation DeleteRehabilitationRecord($id: Long!) {
    deleteRehabilitationRecord(id: $id) {
      record {
        id
      }
    }
  }
`);

type RehabilitationRecord = RehabilitationProgress["records"][number];

type Dialog =
  | { kind: "記録"; view?: InpatientRecord }
  | { kind: "録音" | "サマリー" | "リハビリの実施" | "外来の受付" }
  | { kind: "看護計画"; view?: NursingPlanView }
  | { kind: "計画の終了"; view: NursingPlanView }
  | { kind: "説明"; recordId?: number }
  | { kind: "説明の印刷" | "説明を直す"; view: ExplanationRecord }
  | { kind: "履歴"; documentId: number }
  | { kind: "記録の削除"; id: number }
  | { kind: "リハビリの削除"; id: number };

/** S06 記録（UC-028、UC-031、UC-032、UC-033、UC-052） */
export const RecordsScreen = withPatient(function Records({ patient, now }) {
  const act = useAction();
  const today = now.slice(0, 10);
  const [filter, setFilter] = useState("すべて");
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);

  const encounters = useEncounters(patient.id, today);
  const stays = encounters?.stays ?? [];
  const inpatient = useDataList(
    INPATIENT_RECORDS,
    stays.map(({ hospitalization }) => ({ hospitalizationId: hospitalization.id })),
    { enabled: !!encounters },
  );
  // 新しい受付の診療録と、それより前のもの。どれか一つの受付から、その患者の外来診療録を順に読める
  const sessionId = encounters?.latestSessionId;
  const outpatient = usePages(
    OUTPATIENT_RECORDS,
    { sessionId: sessionId ?? 0, before: toOffset(`${addDays(today, 1)}T00:00`), isFirst: true },
    ({ pastOutpatientRecords: past }) =>
      past.length === PAST_RECORDS ? { before: past[past.length - 1].performedAt, isFirst: false } : undefined,
    { enabled: sessionId !== undefined },
  );
  const plans = useNursingPlans(patient.id).data?.nursingPlans ?? [];
  const explanations = useExplanationRecords(patient.id).data?.explanationRecords ?? [];
  const orders = usePatientOrders(patient.id, "リハビリ").data;
  const rehabilitations = useRehabilitations(orders && [...orders.active, ...orders.ended]);
  const rehabilitationOrders = (orders?.active ?? []).filter(({ order }) => order.status === "有効");

  // 書く先は、いまの入院。退院した後も、サマリーなどを直前の入院に書ける
  const stay = encounters?.activeStay ?? stays.toSorted((a, b) => b.hospitalization.id - a.hospitalization.id)[0];
  const hospitalizationId = stay?.hospitalization.id;
  // 説明は、いまの入院か、いちばん新しい受付に残す
  const activeId = encounters?.activeStay?.hospitalization.id;
  const encounter = activeId ? { hospitalizationId: activeId } : sessionId ? { sessionId } : undefined;

  // どの職種の記録も、一つの時間の流れに並べる（UC-028 の手順 2）
  const outpatientRecords = (outpatient.data ?? [])
    .flatMap((page) => [page.outpatientRecord?.record, ...page.pastOutpatientRecords])
    .filter((record) => !!record);
  const entries = [
    ...(inpatient.data ?? [])
      .flatMap(({ inpatientRecords }) => inpatientRecords)
      .map((view) => ({
        key: `record-${view.record.id}`,
        type: view.type.name,
        at: view.record.performedAt,
        node: <InpatientEntry view={view} onOpen={setDialog} />,
      })),
    ...outpatientRecords.map((record) => ({
      key: `record-${record.id}`,
      type: "外来",
      at: record.performedAt,
      node: <OutpatientEntry record={record} onOpen={setDialog} />,
    })),
    ...rehabilitations
      .flatMap(({ records }) => records)
      .map((view) => ({
        key: `rehabilitation-${view.record.id}`,
        type: "リハビリ",
        at: view.record.startedAt,
        node: <RehabilitationEntry view={view} onOpen={setDialog} />,
      })),
    ...explanations.map((view) => ({
      key: `explanation-${view.record.id}`,
      type: "説明",
      at: view.record.startedAt,
      node: <ExplanationEntry view={view} onOpen={setDialog} />,
    })),
    ...plans.map((view) => ({
      key: `plan-${view.plan.id}`,
      type: "看護計画",
      at: view.plan.startedAt,
      node: <PlanEntry view={view} onOpen={setDialog} />,
    })),
  ].sort((a, b) => b.at.localeCompare(a.at));
  const types = ["すべて", ...new Set(entries.map(({ type }) => type))];
  const currentFilter = types.includes(filter) ? filter : "すべて";

  return (
    <PatientLayout
      patientId={patient.id}
      now={now}
      currentTab="記録"
      panel={
        encounters && (
          <>
            {!encounters.activeStay && encounters.sessions.length === 0 && (
              <StartVisit patient={patient} now={now}>
                受け付けると、「外来」のタブで診療録を書けます。
              </StartVisit>
            )}
            <h2 className="pl-1 text-[0.8125rem] font-bold">入院の記録を書く</h2>
            <ActionGroup>
              <ActionItem disabled={!stay} onClick={() => setDialog({ kind: "記録" })}>
                記録
              </ActionItem>
              <ActionItem disabled={!stay} onClick={() => setDialog({ kind: "録音" })}>
                録音して下書き
              </ActionItem>
              <ActionItem disabled={!stay} onClick={() => setDialog({ kind: "サマリー" })}>
                サマリーの下書き
              </ActionItem>
            </ActionGroup>
            {!stay && <p className="px-1 text-xs text-muted-foreground">入院したことがありません。</p>}
            <ActionGroup>
              <ActionItem onClick={() => setDialog({ kind: "看護計画" })}>看護計画</ActionItem>
              <ActionItem
                disabled={rehabilitationOrders.length === 0}
                title={rehabilitationOrders.length === 0 ? "有効なリハビリのオーダーがありません" : undefined}
                onClick={() => setDialog({ kind: "リハビリの実施" })}
              >
                リハビリの実施
              </ActionItem>
              <ActionItem disabled={!encounter} onClick={() => setDialog({ kind: "説明" })}>
                説明する
              </ActionItem>
            </ActionGroup>
            <ActionGroup>
              <ActionItem disabled={!sessionId} onClick={() => setDialog({ kind: "外来の受付" })}>
                外来の受付を見る
              </ActionItem>
            </ActionGroup>
          </>
        )
      }
    >
      <Loaded query={{ ...inpatient, data: encounters && inpatient.data }}>
        {() => (
          <>
            <Chips label="記録の分類" options={types} value={currentFilter} onChange={setFilter} />
            {entries.length === 0 && (
              <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">記録はまだありません。</p>
            )}
            <div className="flex max-w-4xl flex-col divide-y">
              {entries
                .filter(({ type }) => currentFilter === "すべて" || type === currentFilter)
                .map(({ key, node }) => (
                  <div key={key} className="py-5 first:pt-0">
                    {node}
                  </div>
                ))}
            </div>
            <MoreButton query={outpatient}>もっと前の外来診療録を見る</MoreButton>
          </>
        )}
      </Loaded>

      {dialog?.kind === "記録" && hospitalizationId && (
        <InpatientRecordDialog hospitalizationId={hospitalizationId} view={dialog.view} now={now} onClose={close} />
      )}
      {dialog?.kind === "録音" && hospitalizationId && (
        <RecordingDialog
          patientId={patient.id}
          kinds={["診察SOAP", "看護記録", "リハビリ記録", "IC"]}
          target={{ hospitalizationId }}
          onClose={close}
        />
      )}
      {dialog?.kind === "サマリー" && hospitalizationId && (
        <SummaryDialog
          patientId={patient.id}
          hospitalizationId={hospitalizationId}
          from={stay.hospitalization.admittedOn ?? addDays(today, -13)}
          to={stay.hospitalization.dischargedOn ?? today}
          onClose={close}
        />
      )}
      {dialog?.kind === "看護計画" && (
        <NursingPlanDialog patientId={patient.id} view={dialog.view} now={now} onClose={close} />
      )}
      {dialog?.kind === "説明" && (
        <ExplainDialog
          key={dialog.recordId}
          patientId={patient.id}
          patientName={patient.name}
          encounter={encounter}
          recordId={dialog.recordId}
          onClose={close}
        />
      )}
      {dialog?.kind === "説明の印刷" && (
        <ExplanationPrintDialog view={dialog.view} records={explanations} patient={patient} onClose={close} />
      )}
      {dialog?.kind === "説明を直す" && (
        <CorrectDialog
          view={dialog.view}
          onCorrected={(recordId) => setDialog({ kind: "説明", recordId })}
          onClose={close}
        />
      )}
      {dialog?.kind === "計画の終了" && <EndPlanDialog view={dialog.view} now={now} onClose={close} />}
      {dialog?.kind === "リハビリの実施" && (
        <RehabilitationDialog orders={rehabilitationOrders} progress={rehabilitations} now={now} onClose={close} />
      )}
      {dialog?.kind === "外来の受付" && <VisitsDialog patientId={patient.id} onClose={close} />}
      {dialog?.kind === "履歴" && <RevisionsDialog documentId={dialog.documentId} onClose={close} />}
      <ConfirmDialog
        open={dialog?.kind === "記録の削除" || dialog?.kind === "リハビリの削除"}
        onOpenChange={(open) => !open && close()}
        title="記録を削除しますか"
        description="本文は見えなくなります。履歴は残ります。"
        action="削除する"
        onConfirm={() => {
          if (dialog?.kind === "記録の削除") return act(DELETE_RECORD, { id: dialog.id });
          if (dialog?.kind === "リハビリの削除") return act(DELETE_REHABILITATION, { id: dialog.id });
        }}
      />
    </PatientLayout>
  );
});

type EntryProps = { onOpen: (dialog: Dialog) => void };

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
        <span className="font-medium">{formatDateTime(toLocal(at))}</span>
        <span className="text-xs text-muted-foreground">{by}</span>
        {badge}
        <div className="ml-auto flex gap-1">{actions}</div>
      </header>
      {children}
    </article>
  );
}

function EntryAction({ children, onClick }: { children: string; onClick: () => void }) {
  return (
    <Button
      variant="ghost"
      size="xs"
      className={children === "直す" ? "text-info hover:text-info" : "text-muted-foreground"}
      onClick={onClick}
    >
      {children}
    </Button>
  );
}

function Body({ record }: { record: RecordDocumentFragment }) {
  const { text, fileIds } = parseRecord(record.content);
  return (
    <>
      {text && <p className="rounded-lg bg-paper px-3.5 py-2.5 leading-relaxed whitespace-pre-wrap">{text}</p>}
      <RecordImages patientId={record.patientId} fileIds={fileIds} />
    </>
  );
}

function InpatientEntry({ view, onOpen }: EntryProps & { view: InpatientRecord }) {
  const { record, type, author, aiConfirmedBy } = view;
  const isDeleted = record.status === "削除済";
  return (
    <Entry
      title={`${type.name}の記録`}
      at={record.performedAt}
      by={author.name}
      badge={record.status === "未承認" && <Badge variant="pending">未承認</Badge>}
      actions={
        <>
          <EntryAction onClick={() => onOpen({ kind: "履歴", documentId: record.id })}>履歴</EntryAction>
          {!isDeleted && (
            <>
              <EntryAction onClick={() => onOpen({ kind: "記録", view })}>直す</EntryAction>
              <EntryAction onClick={() => onOpen({ kind: "記録の削除", id: record.id })}>削除</EntryAction>
            </>
          )}
        </>
      }
    >
      {isDeleted ? <p className="text-muted-foreground">この記録は削除されました。</p> : <Body record={record} />}
      {aiConfirmedBy && !isDeleted && (
        <p className="text-xs text-muted-foreground">AI の下書きを、{aiConfirmedBy} さんが確かめました。</p>
      )}
    </Entry>
  );
}

function OutpatientEntry({ record, onOpen }: EntryProps & { record: RecordDocumentFragment }) {
  const staffName = useStaffName();
  return (
    <Entry
      title="外来診療録"
      at={record.performedAt}
      by={staffName(record.authorId)}
      badge={record.status === "未承認" && <Badge variant="pending">未承認</Badge>}
      actions={<EntryAction onClick={() => onOpen({ kind: "履歴", documentId: record.id })}>履歴</EntryAction>}
    >
      <Body record={record} />
    </Entry>
  );
}

function PlanEntry({ view, onOpen }: EntryProps & { view: NursingPlanView }) {
  const act = useAction();
  const { reasons, submit } = useSubmit();
  const { plan, problem } = view;
  return (
    <Entry
      title="看護計画"
      at={plan.startedAt}
      by={problemName(problem)}
      badge={plan.endedAt && <Badge variant="outline">終了</Badge>}
      actions={
        plan.endedAt ? (
          <EntryAction onClick={() => submit(() => act(REOPEN_PLAN, { id: plan.id }))}>再開する</EntryAction>
        ) : (
          <>
            <EntryAction onClick={() => onOpen({ kind: "看護計画", view })}>直す</EntryAction>
            <EntryAction onClick={() => onOpen({ kind: "計画の終了", view })}>終える</EntryAction>
          </>
        )
      }
    >
      <p className="rounded-lg bg-paper px-3.5 py-2.5 leading-relaxed whitespace-pre-wrap">{plan.plan}</p>
      {plan.endedAt && (
        <p className="text-xs text-muted-foreground">
          {formatDateTime(toLocal(plan.endedAt))} に終了　{plan.endReason}
        </p>
      )}
      <Refusal reasons={reasons} />
    </Entry>
  );
}

function RehabilitationEntry({
  view: { record, therapistName, procedure, notice },
  onOpen,
}: EntryProps & { view: RehabilitationRecord }) {
  return (
    <Entry
      title="リハビリの実施"
      at={record.startedAt}
      by={therapistName}
      actions={
        !record.isDeleted && (
          <EntryAction onClick={() => onOpen({ kind: "リハビリの削除", id: record.id })}>削除</EntryAction>
        )
      }
    >
      {record.isDeleted ? (
        <p className="text-muted-foreground">{notice}</p>
      ) : (
        <>
          <p className="rounded-lg bg-paper px-3.5 py-2.5 leading-relaxed whitespace-pre-wrap">{record.content}</p>
          <p className="text-xs text-muted-foreground">
            {[
              `${formatTime(record.startedAt)}～${formatTime(record.endedAt)}`,
              procedure?.name,
              record.units > 0 && `${record.units}単位`,
            ]
              .filter(Boolean)
              .join("　")}
          </p>
        </>
      )}
    </Entry>
  );
}

const EXPLANATION_VARIANT = { 下書き: "pending", 確定: "done", 訂正済: "outline" } as const;

/** 患者への説明と、その答え（UC-101） */
function ExplanationEntry({ view, onOpen }: EntryProps & { view: ExplanationRecord }) {
  const staffName = useStaffName();
  const { record, formName } = view;
  return (
    <Entry
      title={`説明：${formName}`}
      at={record.startedAt}
      by={staffName(record.explainedBy)}
      badge={
        <>
          <Badge variant={EXPLANATION_VARIANT[record.status]}>{record.status}</Badge>
          {record.isLateEntry && <Badge variant="pending">後から記録</Badge>}
        </>
      }
      actions={
        record.status === "下書き" ? (
          <EntryAction onClick={() => onOpen({ kind: "説明", recordId: record.id })}>続きを書く</EntryAction>
        ) : (
          <>
            <EntryAction onClick={() => onOpen({ kind: "説明の印刷", view })}>印刷</EntryAction>
            {record.status === "確定" && (
              <EntryAction onClick={() => onOpen({ kind: "説明を直す", view })}>直す</EntryAction>
            )}
          </>
        )
      }
    >
      <dl className="grid grid-cols-[8rem_1fr] gap-y-1 rounded-lg bg-paper px-4 py-3">
        <dt className="text-muted-foreground">相手と言語</dt>
        <dd>
          {record.listener}　{record.language}　{record.interpretation}
          {record.interpreterName && `（${record.interpreterName}）`}
        </dd>
        <dt className="text-muted-foreground">患者の答え</dt>
        <dd className="whitespace-pre-wrap">{record.patientWords ?? "まだ書いていません"}</dd>
        <dt className="text-muted-foreground">患者の決めたこと</dt>
        <dd className="font-bold">{record.decision ?? record.understanding ?? "まだ"}</dd>
      </dl>
    </Entry>
  );
}
