"use client";

import { useState } from "react";
import { CLOSE, FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Badge } from "@/components/ui/badge";
import { nextId, useFakeStore } from "@/fake/store";
import type { AdministrationEvent, AdministrationTask, Order, Patient } from "@/fake/types";
import { orderDetails, summarizeOrder } from "@/fake/screens/orders/order-forms";
import { formatDateTime } from "@/lib/format";
import { AdministrationDialog } from "./administration-dialog";

export const TASK_STATUS_VARIANT = {
  未投与: "secondary",
  予定日超過: "problem",
  実施済: "done",
  スキップ: "outline",
} as const;

/** 投与 1 回分の内容と、実施、スキップ、取消の操作（UC-049、UC-050）。S07 と S15 で同じものを使う */
export function AdministrationPanel({
  task,
  order,
  patient,
  heading,
}: {
  task: AdministrationTask;
  order: Order;
  patient: Patient;
  heading: React.ReactNode;
}) {
  const { data, update } = useFakeStore();
  const [dialog, setDialog] = useState<"実施" | "スキップ" | "取消" | "履歴" | null>(null);
  const canPerform = task.status === "未投与" || task.status === "予定日超過";

  function change(
    values: Partial<AdministrationTask>,
    event: Pick<AdministrationEvent, "action" | "by" | "at" | "note">,
  ) {
    update((d) => ({
      administrationEvents: [
        ...d.administrationEvents,
        { ...event, id: nextId(d.administrationEvents), orderId: task.orderId, scheduledAt: task.scheduledAt },
      ],
      tasks: d.tasks.map((t) => (t.id === task.id ? { ...t, ...values } : t)),
      // 1 件でも実施すると、オーダーは直せなくなる（BR-118）
      orders: d.orders.map((o) =>
        o.id === task.orderId
          ? {
              ...o,
              isPerformed:
                values.status === "実施済" ||
                d.tasks.some((t) => t.id !== task.id && t.orderId === o.id && t.status === "実施済"),
            }
          : o,
      ),
    }));
    setDialog(null);
  }

  return (
    <>
      <div className="px-1 pb-1.5">
        {heading}
        <p className="mt-2">{summarizeOrder(order)}</p>
        <p className="text-xs text-muted-foreground">{orderDetails(order).join("　")}</p>
      </div>
      {task.performedAt && (
        <p className="rounded-lg bg-background px-3.5 py-2.5 text-xs">
          {formatDateTime(task.performedAt)}　{task.by}
          {task.isVerified === false && <strong className="block text-pending">バーコードで確かめていません</strong>}
        </p>
      )}
      {task.note && <p className="px-1 text-xs text-muted-foreground">{task.note}</p>}
      <ActionGroup>
        <ActionItem disabled={!canPerform} onClick={() => setDialog("実施")}>
          実施する
        </ActionItem>
        <ActionItem disabled={!canPerform} onClick={() => setDialog("スキップ")}>
          スキップ
        </ActionItem>
        <ActionItem disabled={task.status !== "実施済" && task.status !== "スキップ"} onClick={() => setDialog("取消")}>
          記録を取り消す
        </ActionItem>
      </ActionGroup>
      <ActionGroup>
        <ActionItem onClick={() => setDialog("履歴")}>実施の履歴</ActionItem>
      </ActionGroup>

      {dialog === "実施" && (
        <AdministrationDialog
          task={task}
          order={order}
          patient={patient}
          onClose={() => setDialog(null)}
          onDone={(result) =>
            change(
              { ...result, status: "実施済" },
              { action: "実施", by: result.by, at: result.performedAt, note: result.note },
            )
          }
        />
      )}
      {(dialog === "スキップ" || dialog === "取消") && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title={dialog === "スキップ" ? "今回の投与をスキップ" : "実施の記録を取り消す"}
          description={`${patient.name}　${formatDateTime(task.scheduledAt)}　${summarizeOrder(order)}`}
          fields={[{ name: "reason", label: "理由", required: true }]}
          onSave={({ reason }) =>
            change(
              dialog === "スキップ"
                ? {
                    status: "スキップ",
                    by: data.currentStaff,
                    performedAt: data.now,
                    isVerified: undefined,
                    note: reason,
                  }
                : {
                    // 予定の時刻を過ぎていれば「予定日超過」に戻る（UC-050 の A1）
                    status: task.scheduledAt < data.now ? "予定日超過" : "未投与",
                    by: data.currentStaff,
                    performedAt: undefined,
                    isVerified: undefined,
                    note: `取り消し：${reason}`,
                  },
              { action: dialog, by: data.currentStaff, at: data.now, note: reason },
            )
          }
        />
      )}
      {dialog === "履歴" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="実施の履歴"
          description={`${patient.name}　${summarizeOrder(order)}`}
          fields={[]}
          action={CLOSE}
          note={() => <EventList orderId={order.id} />}
          onSave={() => setDialog(null)}
        />
      )}
    </>
  );
}

const EVENT_VARIANT = { 実施: "done", スキップ: "outline", 取消: "secondary" } as const;

/** そのオーダーの実施、スキップ、取消。取り消したものも残す（UC-050 の A2、BR-238） */
function EventList({ orderId }: { orderId: string }) {
  const { data } = useFakeStore();
  const events = data.administrationEvents.filter((e) => e.orderId === orderId).reverse();
  if (events.length === 0) return <p className="text-muted-foreground">まだ記録はありません。</p>;
  return (
    <ul className="divide-y rounded-lg bg-muted px-4 py-1">
      {events.map((event) => (
        <li key={event.id} className="flex flex-wrap items-center gap-x-3 py-2">
          <Badge variant={EVENT_VARIANT[event.action]}>{event.action}</Badge>
          <span className="font-medium">{formatDateTime(event.scheduledAt)} の分</span>
          <span className="text-muted-foreground">
            {event.by}　{formatDateTime(event.at)}
          </span>
          {event.note && <span className="basis-full text-muted-foreground">{event.note}</span>}
        </li>
      ))}
    </ul>
  );
}
