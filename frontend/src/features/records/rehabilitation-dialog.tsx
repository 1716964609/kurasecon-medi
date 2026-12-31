"use client";

import { FormDialog } from "@/components/form-dialog";
import { AccountingItemSearch } from "@/features/orders/item-search";
import { orderPeriod, summarizeOrder } from "@/features/orders/order-summary";
import type { OrderView } from "@/features/orders/order-view";
import { idIn, parsePicked, PickedItems } from "@/features/orders/picked-items";
import { graphql } from "@/gql";
import type { RehabilitationProgressQuery } from "@/gql/graphql";
import { toOffset } from "@/lib/format";
import { useAction, useDataList } from "@/lib/query";

const PROGRESS = graphql(`
  query RehabilitationProgress($orderId: Long!) {
    rehabilitationProgress(orderId: $orderId) {
      order {
        order {
          id
        }
      }
      remainingDays
      earlyAdditionRemainingDays
      records {
        notice
        therapistName
        procedure {
          name
        }
        record {
          id
          startedAt
          endedAt
          units
          content
          isDeleted
        }
      }
    }
  }
`);

const RECORD = graphql(`
  mutation RecordRehabilitation($orderId: Long!, $input: RehabilitationRecordInput!) {
    recordRehabilitation(orderId: $orderId, input: $input) {
      record {
        id
      }
    }
  }
`);

export type RehabilitationProgress = RehabilitationProgressQuery["rehabilitationProgress"];

/** リハビリのオーダーごとの、残りの期限と実施の記録 */
export const useRehabilitations = (orders: OrderView[] | undefined) => {
  const ids = (orders ?? [])
    .filter(({ order }) => order.kind === "リハビリ")
    .map(({ order }) => ({ orderId: order.id }));
  return useDataList(PROGRESS, ids, { enabled: !!orders }).data?.map((data) => data.rehabilitationProgress) ?? [];
};

/** リハビリの実施（UC-052）。療法士は、記録する本人になる */
export function RehabilitationDialog({
  orders,
  progress,
  now,
  onClose,
}: {
  /** 有効なリハビリのオーダー */
  orders: OrderView[];
  progress: RehabilitationProgress[];
  now: string;
  onClose: () => void;
}) {
  const act = useAction();
  const today = now.slice(0, 10);
  const orderOf = (id: string) => orders.find(({ order }) => String(order.id) === id);
  // 外来の費用と単位数は、会計依頼で入力する（BR-133）
  const isInpatient = ({ order }: Record<string, string>) => orderOf(order)?.order.scope === "入院";

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="リハビリの実施"
      fields={[
        {
          name: "order",
          label: "オーダー",
          type: "select",
          options: orders.map((view) => ({
            value: String(view.order.id),
            label: `${summarizeOrder(view)}　${orderPeriod(view)}`,
          })),
          required: true,
        },
        { name: "date", label: "実施日", type: "date", required: true, width: "third" },
        { name: "startTime", label: "開始時刻", type: "time", required: true, width: "third" },
        { name: "endTime", label: "終了時刻", type: "time", required: true, width: "third" },
        {
          name: "procedure",
          label: "費用と単位数",
          type: "custom",
          required: true,
          when: isInpatient,
          render: ({ id, value, invalid, onChange }) => (
            <PickedItems
              value={value}
              quantityLabel="単位数"
              search={(add) =>
                !value && (
                  <AccountingItemSearch
                    id={id}
                    on={today}
                    only="procedure"
                    invalid={invalid}
                    onSelect={({ key, name }) => add({ key, name, unit: "単位", quantity: "1" })}
                  />
                )
              }
              onChange={onChange}
            />
          ),
        },
        { name: "content", label: "内容", type: "textarea", required: true },
      ]}
      initial={{ order: orders.length === 1 ? String(orders[0].order.id) : "", date: today }}
      note={({ order }) => {
        const found = progress.find((p) => String(p.order.order.id) === order);
        if (!found) return null;
        const { remainingDays, earlyAdditionRemainingDays: early } = found;
        const limits = [
          remainingDays !== null && `オーダーの期間は、あと ${remainingDays} 日`,
          early !== null && `早期加算は、あと ${early} 日`,
        ].filter(Boolean);
        return limits.length > 0 && <p className="text-xs text-muted-foreground">{limits.join("　")}</p>;
      }}
      onSave={async ({ order, date, startTime, endTime, procedure, content }) => {
        const [picked] = parsePicked(procedure);
        await act(RECORD, {
          orderId: Number(order),
          input: {
            startedAt: toOffset(`${date}T${startTime}`),
            endedAt: toOffset(`${date}T${endTime}`),
            content,
            procedureCode: picked ? idIn(picked.key, "procedure") : null,
            units: picked ? Number(picked.quantity) : null,
          },
        });
        onClose();
      }}
    />
  );
}
