"use client";

import { FormDialog, type FormField } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { graphql } from "@/gql";
import { formatDateTime, toLocal } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { summarizeOrder } from "./order-summary";
import type { OrderView } from "./order-view";

// 出したオーダーへの操作（UC-047）。中止は、ある日から止めること。取消は、出さなかったことにすること（BR-117）

const CANCEL = graphql(`
  mutation CancelOrder($id: Long!, $reason: String!) {
    cancelOrder(id: $id, reason: $reason) {
      doctorName
    }
  }
`);

const DISCONTINUE = graphql(`
  mutation DiscontinueOrder($id: Long!, $from: Date!, $rpNumber: Int, $reason: String) {
    discontinueOrder(id: $id, from: $from, rpNumber: $rpNumber, reason: $reason) {
      doctorName
    }
  }
`);

const DECIDE_DATE = graphql(`
  mutation DecideOrderDate($id: Long!, $date: Date!) {
    decideOrderDate(id: $id, date: $date) {
      doctorName
    }
  }
`);

const HISTORY = graphql(`
  query OrderHistory($orderId: Long!) {
    orderHistory(orderId: $orderId) {
      changedAt
      changedBy
      status
      reason
      changes
    }
  }
`);

export const useOrderHistory = (orderId: number) => useData(HISTORY, { orderId });

type Props = { view: OrderView; onClose: () => void };

export function CancelOrderDialog({ view, onClose }: Props) {
  const act = useAction();
  const isDoctor = useMe()?.staff.role === "医師";
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${view.order.kind}を取り消す`}
      description={`${summarizeOrder(view)}　出さなかったことにします。元には戻せません。`}
      fields={[{ name: "reason", label: "理由", required: true, maxLength: 200 }]}
      note={() => !isDoctor && <Notice tone="info">担当医が承認すると、取消になります。</Notice>}
      action="取り消す"
      onSave={async ({ reason }) => {
        await act(CANCEL, { id: view.order.id, reason });
        onClose();
      }}
    />
  );
}

const ALL_RPS = "すべて";

export function DiscontinueDialog({ view, today, onClose }: Props & { today: string }) {
  const act = useAction();
  const { content } = view;
  const rps =
    content.__typename === "Prescription" || content.__typename === "Injection"
      ? content.rps.filter(({ rp }) => !rp.discontinuedFrom)
      : [];
  const rpField: FormField = {
    name: "rp",
    label: "止める薬",
    type: "select",
    options: [
      ALL_RPS,
      ...rps.map(({ rp, items }) => ({
        value: String(rp.rpNumber),
        label: `Rp ${rp.rpNumber}　${items.map(({ name }) => name).join("、")}`,
      })),
    ],
    required: true,
  };
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${view.order.kind}を中止`}
      description="選んだ日から、先の分を止めます。今回だけ行わないときは、実施の画面で「スキップ」を使ってください。"
      fields={[
        { name: "from", label: "この日から中止", type: "date", required: true },
        ...(rps.length > 1 ? [rpField] : []),
        { name: "reason", label: "理由", required: true, maxLength: 200 },
      ]}
      initial={{ from: today, rp: ALL_RPS }}
      action="中止する"
      onSave={async ({ from, rp = ALL_RPS, reason }) => {
        await act(DISCONTINUE, { id: view.order.id, from, rpNumber: rp === ALL_RPS ? null : Number(rp), reason });
        onClose();
      }}
    />
  );
}

export function DecideDateDialog({ view, today, onClose }: Props & { today: string }) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="実施日を決める"
      description={`${summarizeOrder(view)}　日付が決まると「有効」になります。`}
      fields={[{ name: "date", label: "実施日", type: "date", required: true }]}
      initial={{ date: today }}
      action="決める"
      onSave={async ({ date }) => {
        await act(DECIDE_DATE, { id: view.order.id, date });
        onClose();
      }}
    />
  );
}

export function OrderHistoryDialog({ view, onClose }: Props) {
  const query = useOrderHistory(view.order.id);
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>オーダーの履歴</DialogTitle>
          <DialogDescription>
            {view.order.kind}　{summarizeOrder(view)}
          </DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ orderHistory }) => (
            <ol className="min-h-0 divide-y overflow-y-auto rounded-lg bg-muted px-4 py-1">
              {orderHistory.map((entry, index) => (
                <li key={index} className="flex flex-col gap-1 py-2">
                  <p className="flex flex-wrap gap-x-3">
                    <span className="text-muted-foreground">{formatDateTime(toLocal(entry.changedAt))}</span>
                    <span className="font-medium">{entry.status}</span>
                    <span>{entry.changedBy}</span>
                    {entry.reason && <span className="text-muted-foreground">{entry.reason}</span>}
                  </p>
                  {entry.changes && (
                    <p className="text-[0.8125rem] whitespace-pre-wrap text-muted-foreground">{entry.changes}</p>
                  )}
                </li>
              ))}
            </ol>
          )}
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}
