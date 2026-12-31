"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientLayout, withPatient } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { MoreButton } from "@/components/more-button";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { LabResultDialog } from "@/features/lab-results/result-dialog";
import { useEncounters } from "@/features/patient/encounters";
import { useAction } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { IssueDialog } from "./issue-dialog";
import { CONFIRM_CANCELLATION, type Encounter } from "./order-actions";
import { OrderCard } from "./order-card";
import { OrderDialog, type OrderTarget } from "./order-dialog";
import { CancelOrderDialog, DecideDateDialog, DiscontinueDialog, OrderHistoryDialog } from "./order-operation-dialogs";
import { isCancelled } from "./order-summary";
import type { OrderKind, OrderView } from "./order-view";
import { usePatientOrders } from "./patient-orders";
import { SetDialog } from "./set-dialog";

const VIEWS = ["今のオーダー", "終わったオーダー"] as const;
const KINDS: OrderKind[] = ["処方", "注射", "検体検査", "生体検査", "照射", "リハビリ", "食事", "会計依頼", "輸血"];
const INPATIENT_ONLY: OrderKind[] = ["食事", "輸血"];
/** 何日も続くので、ある日から止められるもの */
const LASTING: OrderKind[] = ["処方", "注射", "リハビリ", "食事"];

type Operation = "処方箋" | "結果" | "日付" | "中止" | "取消" | "履歴";

/** S09 オーダー（UC-034～045、UC-047） */
export const OrdersScreen = withPatient(function Orders({ patient, now }) {
  const today = now.slice(0, 10);
  const encounters = useEncounters(patient.id, today);
  const isDoctor = useMe()?.staff.role === "医師";
  const [view, setView] = useState<(typeof VIEWS)[number]>("今のオーダー");
  const [kind, setKind] = useState<OrderKind | "すべて">("すべて");
  const query = usePatientOrders(patient.id, kind === "すべて" ? undefined : kind);
  const [target, setTarget] = useState<OrderTarget | null>(null);
  const [isExpanding, setIsExpanding] = useState(false);
  const [operation, setOperation] = useState<{ type: Operation; view: OrderView } | null>(null);
  const close = () => setOperation(null);

  // 入院中なら入院に、そうでなければ今日の受付に出す
  const stay = encounters?.activeStay;
  const session = encounters?.sessions[0];
  const encounter: Encounter | undefined = stay
    ? { hospitalizationId: stay.hospitalization.id }
    : session && { sessionId: session.id };
  // 直すときは、元のオーダーを出した受付か入院のままにする
  const targetEncounter = target?.previous ? encounterOf(target.previous) : encounter;
  const doctorId = stay?.doctor?.id ?? session?.doctorId ?? null;

  const isFinished = view === "終わったオーダー";

  return (
    <PatientLayout
      patientId={patient.id}
      now={now}
      currentTab="オーダー"
      panel={
        encounters && (
          <>
            <h2 className="pl-1 text-[0.8125rem] font-bold">{stay ? "入院" : "外来"}のオーダーを追加</h2>
            <ActionGroup>
              {KINDS.filter((k) => stay || !INPATIENT_ONLY.includes(k)).map((k) => (
                <ActionItem key={k} disabled={!encounter} onClick={() => setTarget({ kind: k })}>
                  {k}
                </ActionItem>
              ))}
            </ActionGroup>
            <ActionGroup>
              <ActionItem disabled={!encounter} onClick={() => setIsExpanding(true)}>
                セットから入れる
              </ActionItem>
            </ActionGroup>
            {!encounter && (
              <p className="px-1 text-xs text-muted-foreground">
                入院していないので、外来受付で受け付けると、オーダーを出せます。
              </p>
            )}
          </>
        )
      }
    >
      <Loaded query={query}>
        {({ active, ended }) => {
          const shown = isFinished ? ended : active;
          return (
            <>
              <div className="flex flex-wrap items-center gap-3">
                <Chips label="表示" options={VIEWS} value={view} onChange={setView} />
                <Chips label="種類" options={["すべて", ...KINDS]} value={kind} onChange={setKind} />
              </div>
              {shown.length === 0 && (
                <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">{view}はありません。</p>
              )}
              <div className="flex max-w-4xl flex-col gap-3">
                {shown.map((item) => (
                  <div key={item.order.id} className="flex flex-col gap-1">
                    <OrderCard
                      view={item}
                      showsPeriod
                      actions={
                        <OrderActions
                          view={item}
                          isFinished={isFinished}
                          isDoctor={isDoctor}
                          onEdit={() => setTarget({ kind: item.order.kind, previous: item })}
                          onOperate={(type) => setOperation({ type, view: item })}
                        />
                      }
                    />
                    <p className="flex items-center px-3.5 text-xs text-muted-foreground">
                      {item.order.scope}　{item.createdByName}が入力
                      {/* 取り消したものと終わったものも、写して出し直せる（BR-115） */}
                      <Button
                        variant="ghost"
                        size="xs"
                        className="ml-auto"
                        disabled={!encounter || (!stay && INPATIENT_ONLY.includes(item.order.kind))}
                        onClick={() => setTarget({ kind: item.order.kind, copyOf: item })}
                      >
                        複製
                      </Button>
                      <Button variant="ghost" size="xs" onClick={() => setOperation({ type: "履歴", view: item })}>
                        履歴
                      </Button>
                    </p>
                  </div>
                ))}
                {isFinished && <MoreButton query={query} />}
              </div>
            </>
          );
        }}
      </Loaded>

      {target && targetEncounter && (
        <OrderDialog
          target={target}
          patientId={patient.id}
          encounter={targetEncounter}
          doctorId={doctorId}
          now={now}
          onClose={() => setTarget(null)}
        />
      )}
      {isExpanding && encounter && (
        <SetDialog
          kinds={[stay ? "入院オーダー" : "外来診療録", "会計依頼"]}
          patientId={patient.id}
          encounter={encounter}
          doctorId={isDoctor ? null : doctorId}
          today={today}
          onClose={() => setIsExpanding(false)}
        />
      )}
      {operation?.type === "結果" && <LabResultDialog order={operation.view.order} onClose={close} />}
      {operation?.type === "処方箋" && <IssueDialog view={operation.view} today={today} onClose={close} />}
      {operation?.type === "日付" && <DecideDateDialog view={operation.view} today={today} onClose={close} />}
      {operation?.type === "中止" && <DiscontinueDialog view={operation.view} today={today} onClose={close} />}
      {operation?.type === "取消" && <CancelOrderDialog view={operation.view} onClose={close} />}
      {operation?.type === "履歴" && <OrderHistoryDialog view={operation.view} onClose={close} />}
    </PatientLayout>
  );
});

const encounterOf = ({ order }: OrderView): Encounter =>
  order.hospitalizationId !== null ? { hospitalizationId: order.hospitalizationId } : { sessionId: order.sessionId! };

/** 状態に合う操作だけを出す。実施の記録があるかどうかは、操作したときにバックエンドが確かめる（BR-118、BR-119） */
function OrderActions({
  view,
  isFinished,
  isDoctor,
  onEdit,
  onOperate,
}: {
  view: OrderView;
  isFinished: boolean;
  isDoctor: boolean;
  onEdit: () => void;
  onOperate: (type: Operation) => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const { order, content } = view;
  const action = (label: string, onClick: () => void, className = "text-info hover:text-info") => (
    <Button variant="ghost" size="xs" className={className} disabled={isSending} onClick={onClick}>
      {label}
    </Button>
  );

  if (order.status === "取消済" && !isDoctor) {
    return (
      <>
        <Refusal reasons={reasons} />
        {action("取消を確認", () => submit(() => act(CONFIRM_CANCELLATION, { id: order.id })))}
      </>
    );
  }
  if (isCancelled(view)) return null;
  const hasResult = order.kind === "検体検査" && order.status === "有効";
  const isOutside = content.__typename === "Prescription" && content.rps[0]?.rp.dispensing === "院外";
  return (
    <>
      {hasResult && action("結果", () => onOperate("結果"))}
      {isOutside && order.status !== "未承認" && action("処方箋", () => onOperate("処方箋"))}
      {!isFinished && order.status !== "取消未承認" && (
        <>
          {order.status === "準備中" && isDoctor && action("日付を決める", () => onOperate("日付"))}
          {action("直す", onEdit)}
          {LASTING.includes(order.kind) && order.startDate && action("中止", () => onOperate("中止"), "")}
          {action("取消", () => onOperate("取消"), "text-muted-foreground")}
        </>
      )}
    </>
  );
}
