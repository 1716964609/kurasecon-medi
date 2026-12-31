"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { CLOSE, FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientLayout, withPatient } from "@/fake/screens/layout/patient-layout";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import { ORDER_KINDS, type Order, type Patient, type Prescription } from "@/fake/types";
import { addDays, formatDateTime, formatShortDate } from "@/lib/format";
import { LabResultDialog } from "@/fake/screens/lab-results/result-dialog";
import { IssueDialog } from "./issue-dialog";
import { OrderCard } from "./order-card";
import { OrderDialog, type OrderTarget } from "./order-dialog";
import { copyPrescription } from "./prescription";
import { SetDialog } from "./set-dialog";
import { useOrders } from "./use-orders";

const VIEWS = ["今のオーダー", "終わったオーダー"] as const;
const FINISHED = ["取消済", "取消確認済"];

type Dialog = { kind: "中止" | "取消" | "日付" | "履歴"; order: Order };

/** S09 オーダー（UC-034～045、UC-047） */
export const OrdersScreen = withPatient(function Orders({ patient }: { patient: Patient }) {
  const { data } = useFakeStore();
  const { add, change, replace, cancel, stop, setStatus } = useOrders();
  const [view, setView] = useState<(typeof VIEWS)[number]>("今のオーダー");
  const [kind, setKind] = useState("すべて");
  const [target, setTarget] = useState<OrderTarget | null>(null);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [isExpanding, setIsExpanding] = useState(false);
  const [issuing, setIssuing] = useState<(Order & Prescription) | null>(null);
  const [resultOrder, setResultOrder] = useState<Order | null>(null);

  const today = data.now.slice(0, 10);
  const stay = data.hospitalizations.find((h) => h.patientId === patient.id && h.status !== "退院済");
  const base = { patientId: patient.id, hospitalizationId: stay?.id };
  const scope = stay ? "入院" : "外来";

  const isFinished = (order: Order) =>
    FINISHED.includes(order.status) ||
    (order.endDate !== undefined && order.endDate < today) ||
    (order.sessionId !== undefined && order.startDate !== undefined && order.startDate < today);
  const orders = data.orders
    .filter((o) => o.patientId === patient.id)
    .filter((o) => isFinished(o) === (view === "終わったオーダー"))
    .sort((a, b) => (b.startDate ?? "9").localeCompare(a.startDate ?? "9"));
  const kinds = ["すべて", ...ORDER_KINDS.filter((k) => orders.some((o) => o.kind === k))];
  const shown = orders.filter((o) => kind === "すべて" || !kinds.includes(kind) || o.kind === kind);

  /** 最後に実施した日より後の、当日以降を選べる（BR-120） */
  function earliestStop(order: Order) {
    const last = data.tasks
      .filter((t) => t.orderId === order.id && t.status === "実施済")
      .map((t) => t.scheduledAt.slice(0, 10))
      .sort()
      .at(-1);
    const next = last ? addDays(last, 1) : today;
    return next > today ? next : today;
  }

  function actionsFor(order: Order) {
    if (order.status === "取消済")
      return (
        <Button variant="ghost" size="xs" onClick={() => setStatus([order.id], "取消確認済")}>
          取消を確認
        </Button>
      );
    if (view === "終わったオーダー")
      return order.kind === "検体検査" ? <ResultButton order={order} onOpen={setResultOrder} /> : null;
    if (order.status === "取消未承認") return null;
    const isLocked = order.isPerformed || data.labResults.some((r) => r.orderId === order.id);
    return (
      <>
        {order.kind === "検体検査" && order.status === "有効" && <ResultButton order={order} onOpen={setResultOrder} />}
        {order.kind === "処方" && order.dispensing === "院外" && (
          <Button variant="ghost" size="xs" className="text-info hover:text-info" onClick={() => setIssuing(order)}>
            処方箋
          </Button>
        )}
        {!order.startDate && (
          <Button
            variant="ghost"
            size="xs"
            className="text-info hover:text-info"
            onClick={() => setDialog({ kind: "日付", order })}
          >
            日付を決める
          </Button>
        )}
        {/* 実施の記録か結果があると、直すことも取り消すこともできない（BR-118、BR-119、BR-244） */}
        {!isLocked && (
          <Button
            variant="ghost"
            size="xs"
            className="text-info hover:text-info"
            onClick={() => setTarget({ kind: order.kind, order })}
          >
            直す
          </Button>
        )}
        {!order.stoppedFrom && order.startDate && (order.isPerformed || order.startDate < today) && (
          <Button variant="ghost" size="xs" onClick={() => setDialog({ kind: "中止", order })}>
            中止
          </Button>
        )}
        {!isLocked && (
          <Button
            variant="ghost"
            size="xs"
            className="text-muted-foreground"
            onClick={() => setDialog({ kind: "取消", order })}
          >
            取消
          </Button>
        )}
      </>
    );
  }

  return (
    <PatientLayout
      patient={patient}
      currentTab="オーダー"
      panel={
        <>
          <h2 className="pl-1 text-[0.8125rem] font-bold">{scope}のオーダーを追加</h2>
          <ActionGroup>
            {ORDER_KINDS.filter((k) => stay || (k !== "食事" && k !== "輸血")).map((k) => (
              <ActionItem key={k} onClick={() => setTarget({ kind: k })}>
                {k}
              </ActionItem>
            ))}
          </ActionGroup>
          <ActionGroup>
            <ActionItem onClick={() => setIsExpanding(true)}>セットから入れる</ActionItem>
          </ActionGroup>
        </>
      }
    >
      <div className="flex flex-wrap items-center gap-3">
        <Chips label="表示" options={VIEWS} value={view} onChange={setView} />
        <div className="ml-auto">
          <Chips label="種類" options={kinds} value={kinds.includes(kind) ? kind : "すべて"} onChange={setKind} />
        </div>
      </div>
      {shown.length === 0 && (
        <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">{view}はありません。</p>
      )}
      <div className="flex max-w-4xl flex-col gap-3">
        {shown.map((order) => (
          <div key={order.id} className="flex flex-col gap-1">
            <OrderCard order={order} on={order.startDate ?? today} showsPeriod actions={actionsFor(order)} />
            <p className="flex items-center px-3.5 text-xs text-muted-foreground">
              {order.enteredBy}が入力
              {order.stoppedFrom && `　${formatShortDate(order.stoppedFrom)} から中止`}
              {/* 取り消したものと終わったものも、写して出し直せる（BR-115） */}
              <Button
                variant="ghost"
                size="xs"
                className="ml-auto"
                onClick={() => setTarget({ kind: order.kind, copyOf: order })}
              >
                複製
              </Button>
              <Button variant="ghost" size="xs" onClick={() => setDialog({ kind: "履歴", order })}>
                履歴
              </Button>
            </p>
          </div>
        ))}
      </div>

      <OrderDialog
        target={target}
        patient={patient}
        scope={scope}
        today={today}
        onClose={() => setTarget(null)}
        onSave={(input) => {
          if (target?.order) change(target.order, input);
          else add([input], base);
          setTarget(null);
        }}
      />
      <SetDialog
        open={isExpanding}
        onOpenChange={setIsExpanding}
        uses={stay ? ["入院オーダー", "会計依頼"] : ["外来診療録", "会計依頼"]}
        today={today}
        onExpand={(set, startDate) => {
          add(
            set.orders.map((content) => ({
              content:
                content.kind === "処方"
                  ? copyPrescription(content, { patient, on: today, isInpatient: !!stay })
                  : content,
              startDate,
            })),
            base,
          );
          setIsExpanding(false);
        }}
      />
      <LabResultDialog order={resultOrder} patient={patient} onClose={() => setResultOrder(null)} />
      <IssueDialog order={issuing} patient={patient} onClose={() => setIssuing(null)} />

      {dialog && (
        <FormDialog
          key={`${dialog.kind}-${dialog.order.id}`}
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title={TITLES[dialog.kind]}
          description={DESCRIPTIONS[dialog.kind]}
          fields={
            dialog.kind === "履歴"
              ? []
              : [
                  ...(dialog.kind === "取消"
                    ? []
                    : [
                        {
                          name: "date",
                          label: dialog.kind === "中止" ? "この日から中止" : "実施日",
                          type: "date" as const,
                          required: true,
                        },
                      ]),
                  ...(dialog.kind === "中止" && rpNames(dialog.order).length > 1
                    ? [
                        {
                          name: "rp",
                          label: "止める薬",
                          type: "select" as const,
                          options: [ALL_RPS, ...rpNames(dialog.order)],
                          required: true,
                        },
                      ]
                    : []),
                  ...(dialog.kind === "日付" ? [] : [{ name: "reason", label: "理由", required: true }]),
                ]
          }
          initial={{ date: earliestStop(dialog.order), rp: ALL_RPS }}
          validate={({ date }) => ({
            date:
              dialog.kind === "中止" && date < earliestStop(dialog.order)
                ? `${formatShortDate(earliestStop(dialog.order))} 以降を選んでください。一日の途中からは止められません。`
                : undefined,
          })}
          note={() =>
            dialog.kind === "履歴" ? (
              <History order={dialog.order} />
            ) : dialog.kind === "取消" && dialog.order.sessionId ? (
              <Notice tone="info">会計に取り込んだあとなら、会計の画面に「取り込み後のオーダー変更」と出ます。</Notice>
            ) : null
          }
          action={dialog.kind === "履歴" ? CLOSE : "決定"}
          onSave={({ date, reason, rp }) => {
            if (dialog.kind === "中止") {
              stop(dialog.order, date, reason, !rp || rp === ALL_RPS ? undefined : Number(rp.split(/\s/)[1]) - 1);
            }
            if (dialog.kind === "取消") cancel(dialog.order, reason);
            if (dialog.kind === "日付")
              replace(dialog.order.id, (o) => {
                const values = "values" in o ? { ...o.values, undecided: "" } : undefined;
                return { ...o, ...(values && { values }), startDate: date, status: "有効" } as Order;
              });
            setDialog(null);
          }}
        />
      )}
    </PatientLayout>
  );
});

const ALL_RPS = "すべて";

/** まだ止めていない Rp の名前。処方でなければ空 */
function rpNames(order: Order) {
  if (order.kind !== "処方") return [];
  return order.rps.flatMap((rp, index) =>
    rp.stoppedFrom ? [] : [`Rp ${index + 1}　${rp.items.map((item) => item.medicine.name).join("、")}`],
  );
}

/** 結果が出ていれば見る、まだなら入れる（UC-076） */
function ResultButton({ order, onOpen }: { order: Order; onOpen: (order: Order) => void }) {
  const { data } = useFakeStore();
  return (
    <Button variant="ghost" size="xs" className="text-info hover:text-info" onClick={() => onOpen(order)}>
      {data.labResults.some((r) => r.orderId === order.id) ? "結果" : "結果を入力"}
    </Button>
  );
}

const TITLES = { 中止: "オーダーを中止", 取消: "オーダーを取り消す", 日付: "実施日を決める", 履歴: "オーダーの履歴" };
const DESCRIPTIONS = {
  中止: "選んだ日から、先の分を止めます。今回だけ行わないときは、実施の画面で「スキップ」を使ってください。",
  取消: "出さなかったことにします。元には戻せません。",
  日付: "日付が決まると「有効」になります。",
  履歴: undefined,
};

/** 変更、承認、受諾の記録 */
function History({ order }: { order: Order }) {
  return (
    <ul className="divide-y rounded-lg bg-muted px-4 py-1">
      {order.history.map((entry, index) => (
        <li key={index} className="flex flex-wrap gap-x-3 py-2">
          <span className="text-muted-foreground">{formatDateTime(entry.at)}</span>
          <span className="font-medium">{entry.status}</span>
          <span>{entry.by}</span>
          {entry.reason && <span className="text-muted-foreground">{entry.reason}</span>}
        </li>
      ))}
    </ul>
  );
}
