"use client";

import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { SettlementReceiptPrint } from "./documents";
import { usePaymentMethods } from "./payment-methods";

const SETTLEMENTS = graphql(`
  query BatchSettlements($patientId: Long!) {
    batchSettlements(patientId: $patientId) {
      id
      periodFrom
      periodTo
      settledAt
      canceledAt
      totalAmount
    }
  }
`);

const CANDIDATES = graphql(`
  query SettlementCandidates($patientId: Long!, $from: Date!, $to: Date!) {
    settlementCandidates(patientId: $patientId, from: $from, to: $to) {
      totalAmount
      lines {
        sessionId
        visitedOn
        invoice {
          balance
        }
      }
    }
  }
`);

const SETTLE = graphql(`
  mutation SettleInvoices($patientId: Long!, $from: Date!, $to: Date!, $methodId: Long!, $total: Decimal!) {
    settleInvoices(patientId: $patientId, from: $from, to: $to, paymentMethodId: $methodId, confirmedTotal: $total) {
      settlement {
        id
      }
    }
  }
`);

const CANCEL = graphql(`
  mutation CancelBatchSettlement($id: Long!) {
    cancelBatchSettlement(id: $id) {
      id
    }
  }
`);

/** 複数回の外来をまとめて精算する（UC-062） */
export function SettlementsSection({ patientId, today }: { patientId: number; today: string }) {
  const act = useAction();
  const settlements = useData(SETTLEMENTS, { patientId }).data?.batchSettlements ?? [];
  const [isSettling, setIsSettling] = useState(false);
  const [printingId, setPrintingId] = useState<number | null>(null);
  const [cancelingId, setCancelingId] = useState<number | null>(null);

  return (
    <Section
      title="一括精算"
      note="訪問診療や透析など、何回かの外来をまとめて領収します"
      actions={
        <Button variant="secondary" size="sm" onClick={() => setIsSettling(true)}>
          まとめて精算
        </Button>
      }
    >
      <DataTable
        rows={settlements.map((settlement) => ({ ...settlement, id: String(settlement.id) }))}
        title={(row) => `${formatShortDate(row.periodFrom)}～${formatShortDate(row.periodTo)}`}
        titleHeader="期間"
        columns={[
          { header: "精算した日時", width: "w-44", cell: (row) => formatDateTime(toLocal(row.settledAt)) },
          { header: "合計", width: "w-28", align: "right", cell: (row) => formatYen(Number(row.totalAmount)) },
          {
            header: "操作",
            width: "w-52",
            cell: (row) =>
              row.canceledAt ? (
                <Badge variant="outline">取り消し済み</Badge>
              ) : (
                <span className="flex gap-1.5">
                  <Button variant="secondary" size="xs" onClick={() => setPrintingId(Number(row.id))}>
                    領収書を印刷
                  </Button>
                  <Button variant="ghost" size="xs" onClick={() => setCancelingId(Number(row.id))}>
                    取り消す
                  </Button>
                </span>
              ),
          },
        ]}
        empty="一括精算はまだありません。"
      />
      {isSettling && (
        <SettleDialog
          patientId={patientId}
          today={today}
          onClose={() => setIsSettling(false)}
          onSettled={(id) => {
            setIsSettling(false);
            setPrintingId(id);
          }}
        />
      )}
      {printingId !== null && <SettlementReceiptPrint id={printingId} onClose={() => setPrintingId(null)} />}
      <ConfirmDialog
        open={cancelingId !== null}
        onOpenChange={(open) => !open && setCancelingId(null)}
        title="一括精算を取り消しますか"
        description="まとめて領収した請求を、すべて未収に戻します。"
        action="取り消す"
        onConfirm={() => act(CANCEL, { id: cancelingId! })}
      />
    </Section>
  );
}

function SettleDialog({
  patientId,
  today,
  onClose,
  onSettled,
}: {
  patientId: number;
  today: string;
  onClose: () => void;
  onSettled: (id: number) => void;
}) {
  const act = useAction();
  const methods = usePaymentMethods();
  const [period, setPeriod] = useState({ from: `${today.slice(0, 7)}-01`, to: today });
  const { data, error } = useData(
    CANDIDATES,
    { patientId, ...period },
    { enabled: period.from !== "" && period.to !== "" },
  );
  const candidates = error ? undefined : data?.settlementCandidates;

  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title="まとめて精算"
      description="期間の中の、確定していて、まだ一度も領収していない外来の請求を、すべて領収済みにします。"
      fields={[
        { name: "from", label: "この日から", type: "date", required: true, width: "half" },
        { name: "to", label: "この日まで", type: "date", required: true, width: "half" },
        { name: "method", label: "支払方法", type: "select", options: methods, required: true },
      ]}
      initial={period}
      onValuesChange={(values) => {
        setPeriod({ from: values.from ?? "", to: values.to ?? "" });
        return values;
      }}
      validate={() => ({
        to: candidates?.lines.length === 0 ? "この期間に、まとめて精算できる請求はありません。" : undefined,
      })}
      note={() =>
        error ? (
          <p className="text-problem">{error.message}</p>
        ) : (
          !!candidates?.lines.length && (
            <div className="rounded-lg bg-muted px-4 py-1">
              <ul className="divide-y">
                {candidates.lines.map(({ sessionId, visitedOn, invoice }) => (
                  <li key={sessionId} className="flex justify-between py-2">
                    {formatShortDate(visitedOn)} の外来
                    <span>{formatYen(Number(invoice.balance))}</span>
                  </li>
                ))}
              </ul>
              <p className="flex justify-between border-t py-2 font-bold">
                合計
                <span>{formatYen(Number(candidates.totalAmount))}</span>
              </p>
            </div>
          )
        )
      }
      action="精算する"
      onSave={async ({ from, to, method }) => {
        // 画面で見た合計を渡す。ほかの人が会計を変えていたら、断られる
        const { settleInvoices } = await act(SETTLE, {
          patientId,
          from,
          to,
          methodId: Number(method),
          total: candidates!.totalAmount,
        });
        onSettled(settleInvoices.settlement.id);
      }}
    />
  );
}
