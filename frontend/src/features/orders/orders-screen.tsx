"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { FilterSelect } from "@/components/filter-select";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientLayout, withPatient } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { MoreButton } from "@/components/more-button";
import { Refusal } from "@/components/refusal";
import { Landing, useLanded } from "@/components/landing";
import { InPane } from "@/components/side-pane";
import { Button } from "@/components/ui/button";
import { MoreMenu } from "@/components/ui/menu";
import { LabResultDialog } from "@/features/lab-results/result-dialog";
import { useEncounters } from "@/features/patient/encounters";
import { StartVisit } from "@/features/reception/start-visit";
import { useAction } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { ALL } from "@/lib/use-url-filters";
import { useSubmit } from "@/lib/use-submit";
import { IssueDialog, issueLabel } from "./issue-dialog";
import { CONFIRM_CANCELLATION, type Encounter } from "./order-actions";
import { ORDER_ICONS } from "./order-icons";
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
  const [kind, setKind] = useState<OrderKind | typeof ALL>(ALL);
  const query = usePatientOrders(patient.id, kind === ALL ? undefined : kind);
  // 種類で絞り込むと番号の並びが変わるので、絞り込んでいる間は見ない
  const landed = useLanded(kind === ALL ? query.data?.active.map(({ order }) => order.id) : undefined);
  const [target, setTarget] = useState<OrderTarget | null>(null);
  const [isExpanding, setIsExpanding] = useState(false);
  const [operation, setOperation] = useState<{ type: Operation; view: OrderView } | null>(null);
  const close = () => setOperation(null);
  const changeView = (next: (typeof VIEWS)[number]) => {
    setView(next);
    setKind(ALL);
  };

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
  // 書きかけの伝票を、別の伝票で消さない
  const entering = target?.kind ?? (isExpanding ? "セット" : undefined);
  const entry = (name: string) => ({
    "aria-pressed": entering === name,
    disabled: !encounter || (entering !== undefined && entering !== name),
    title: entering && entering !== name ? `「${entering}」の入力を終えると押せます` : undefined,
  });

  return (
    <PatientLayout
      patientId={patient.id}
      now={now}
      currentTab="オーダー"
      panel={
        encounters && (
          <>
            {!encounter && (
              <StartVisit patient={patient} now={now}>
                入院していないので、受け付けるとオーダーを出せます。
              </StartVisit>
            )}
            <h2 className="pl-1 text-[0.8125rem] font-bold">{stay ? "入院" : "外来"}のオーダーを追加</h2>
            <ActionGroup>
              {KINDS.filter((k) => stay || !INPATIENT_ONLY.includes(k)).map((k) => (
                <ActionItem key={k} icon={ORDER_ICONS[k]} {...entry(k)} onClick={() => setTarget({ kind: k })}>
                  {k}
                </ActionItem>
              ))}
            </ActionGroup>
            <ActionGroup>
              <ActionItem {...entry("セット")} onClick={() => setIsExpanding(true)}>
                セットから入れる
              </ActionItem>
            </ActionGroup>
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
                <h2 className="font-heading text-[1.375rem] font-semibold">指示簿</h2>
                <div className="ml-auto flex items-center gap-2.5">
                  {isFinished && (
                    <FilterSelect
                      label="種類"
                      value={kind}
                      options={KINDS.map((name) => ({ value: name, label: name }))}
                      onChange={(value) => setKind((value as OrderKind | null) ?? ALL)}
                    />
                  )}
                  <Chips label="表示" options={VIEWS} value={view} onChange={changeView} />
                </div>
              </div>
              {shown.length === 0 ? (
                <p className="rounded-sm border border-rule px-4 py-10 text-center text-muted-foreground">
                  {view}はありません。
                </p>
              ) : (
                <div className="flex flex-col divide-y divide-rule rounded-sm border-2 border-primary/60">
                  {KINDS.map((name) => ({ name, own: shown.filter(({ order }) => order.kind === name) }))
                    .filter(({ own }) => own.length > 0)
                    .map(({ name, own }) => (
                      <KindRow key={name} kind={name}>
                        {own.map((item) => (
                          <Landing key={item.order.id} isNew={landed.includes(item.order.id)}>
                            <OrderCard
                              view={item}
                              isGrouped
                              showsPeriod
                              actions={
                                <>
                                  <OrderActions
                                    view={item}
                                    isFinished={isFinished}
                                    isDoctor={isDoctor}
                                    onEdit={() => setTarget({ kind: item.order.kind, previous: item })}
                                    onOperate={(type) => setOperation({ type, view: item })}
                                  />
                                  <MoreMenu
                                    label={`${item.order.kind}のほかの操作`}
                                    actions={[
                                      // 取り消したものと終わったものも、写して出し直せる（BR-115）
                                      {
                                        label: "複製",
                                        disabled: !encounter || (!stay && INPATIENT_ONLY.includes(item.order.kind)),
                                        onSelect: () => setTarget({ kind: item.order.kind, copyOf: item }),
                                      },
                                      { label: "履歴", onSelect: () => setOperation({ type: "履歴", view: item }) },
                                      ...(canCancel(item, isFinished)
                                        ? [
                                            {
                                              label: "取消",
                                              isQuiet: true,
                                              onSelect: () => setOperation({ type: "取消", view: item }),
                                            },
                                          ]
                                        : []),
                                    ]}
                                  />
                                </>
                              }
                            />
                          </Landing>
                        ))}
                      </KindRow>
                    ))}
                </div>
              )}
              {isFinished && <MoreButton query={query} />}
            </>
          );
        }}
      </Loaded>

      <InPane>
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
      </InPane>
      {operation?.type === "結果" && <LabResultDialog order={operation.view.order} onClose={close} />}
      {operation?.type === "処方箋" && (
        <IssueDialog view={operation.view} patientNumber={patient.patientNumber} today={today} onClose={close} />
      )}
      {operation?.type === "日付" && <DecideDateDialog view={operation.view} today={today} onClose={close} />}
      {operation?.type === "中止" && <DiscontinueDialog view={operation.view} today={today} onClose={close} />}
      {operation?.type === "取消" && <CancelOrderDialog view={operation.view} onClose={close} />}
      {operation?.type === "履歴" && <OrderHistoryDialog view={operation.view} onClose={close} />}
    </PatientLayout>
  );
});

const encounterOf = ({ order }: OrderView): Encounter =>
  order.hospitalizationId !== null ? { hospitalizationId: order.hospitalizationId } : { sessionId: order.sessionId! };

/** 取り消せるもの。ふだんは使わないので、「…」の中に置く */
const canCancel = (view: OrderView, isFinished: boolean) =>
  !isCancelled(view) && !isFinished && view.order.status !== "取消未承認";

/** 指示簿の、種類ごとの段。左のますに、絵と種類を書く */
function KindRow({ kind, children }: { kind: OrderKind; children: React.ReactNode }) {
  const Icon = ORDER_ICONS[kind];
  return (
    <section aria-label={kind} className="grid grid-cols-[6.5rem_minmax(0,1fr)]">
      <h3 className="flex flex-col items-center gap-1.5 border-r border-rule bg-muted px-2 py-3.5 text-[0.8125rem] font-bold">
        <span className="flex size-9 items-center justify-center rounded-md bg-accent text-primary">
          <Icon className="size-5" aria-hidden />
        </span>
        {kind}
      </h3>
      <div className="divide-y divide-rule">{children}</div>
    </section>
  );
}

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
      {isOutside && order.status !== "未承認" && action(issueLabel(order), () => onOperate("処方箋"))}
      {!isFinished && order.status !== "取消未承認" && (
        <>
          {order.status === "準備中" && isDoctor && action("日付を決める", () => onOperate("日付"))}
          {action("直す", onEdit)}
          {LASTING.includes(order.kind) && order.startDate && action("中止", () => onOperate("中止"), "")}
        </>
      )}
    </>
  );
}
