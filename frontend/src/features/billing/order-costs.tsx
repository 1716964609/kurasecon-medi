"use client";

import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { summarizeOrder } from "@/features/orders/order-summary";
import type { OrderView } from "@/features/orders/order-view";
import { graphql } from "@/gql";
import type { HandleOrderCostMutationVariables, SessionAccountingQuery } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const HANDLE = graphql(`
  mutation HandleOrderCost($accountingId: Long!, $orderId: Long!, $resolution: CostSyncConflictResolution!) {
    handleOrderCost(sessionAccountingId: $accountingId, orderId: $orderId, resolution: $resolution) {
      canConfirm
    }
  }
`);

type Accounting = NonNullable<SessionAccountingQuery["sessionAccounting"]>;
type Resolution = HandleOrderCostMutationVariables["resolution"];
type Pending = { orderId: number; kind: string; title: string; reason: string | null; choices: Resolution[] };

/** まだ決めていないオーダー。決めるまで確定できない（UC-058 の手順 3、UC-059 の A2） */
export function PendingOrders({ accounting, orders }: { accounting: Accounting; orders: OrderView[] }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const pending: Pending[] = [
    ...accounting.unimportedOrders.map(({ orderId, kind, reason, isOtherDepartment }) => ({
      orderId,
      kind,
      title: isOtherDepartment ? "ほかの診療科のオーダーです" : "まだ取り込んでいないオーダーです",
      reason,
      choices: (isOtherDepartment ? ["取り込まない"] : ["会計に取り込む", "取り込まない"]) as Resolution[],
    })),
    ...accounting.conflicts.map(({ orderId, kind, isCanceled, conflict }) => ({
      orderId,
      kind,
      title: isCanceled ? "取り消されたオーダーです" : conflict.reason,
      reason: isCanceled ? "下の表から、会計の項目を消してください。" : null,
      choices: choicesOf(conflict.reason, isCanceled),
    })),
  ];

  return (
    <>
      <Refusal reasons={reasons} />
      {pending.map(({ orderId, kind, title, reason, choices }) => {
        const order = orders.find((view) => view.order.id === orderId);
        return (
          <Notice key={orderId} tone="pending" title={title}>
            <p>{[kind, order && summarizeOrder(order)].filter(Boolean).join("　")}</p>
            {reason && <p>{reason}</p>}
            <div className="mt-2 flex flex-wrap gap-2">
              {choices.map((resolution) => (
                <Button
                  key={resolution}
                  variant="ghost"
                  size="sm"
                  className="bg-background font-bold hover:bg-background/70 hover:text-current"
                  disabled={isSending}
                  onClick={() =>
                    submit(() => act(HANDLE, { accountingId: accounting.accounting.id, orderId, resolution }))
                  }
                >
                  {resolution}
                </Button>
              ))}
            </div>
          </Notice>
        );
      })}
    </>
  );
}

/** 選べる対応は、理由によって違う（BR-148、BR-150） */
function choicesOf(reason: Accounting["conflicts"][number]["conflict"]["reason"], isCanceled: boolean): Resolution[] {
  if (isCanceled) return ["変更を確認済み"];
  if (reason === "取り込み後のオーダー変更") return ["初期化して取り込み直す", "変更を確認済み"];
  return ["会計に取り込む", "取り込まない"];
}
