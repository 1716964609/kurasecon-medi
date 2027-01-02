"use client";

import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { graphql } from "@/gql";
import type { ClaimWithdrawalsQuery } from "@/gql/graphql";
import { formatMonth, formatShortDate } from "@/lib/format";
import { useAction } from "@/lib/query";
import { RequestActions, RequestNotice } from "./reassessment-request";
import type { ReceiptRow } from "./receipts";

/** 請求の取下げの申出。month を省くと、結果を待っているものだけが届く（FR-128） */
export const WITHDRAWALS = graphql(`
  query ClaimWithdrawals($statuses: [ReassessmentRequestStatus!], $month: String) {
    claimWithdrawals(statuses: $statuses, treatmentMonth: $month) {
      claimMonth
      payer
      patient {
        id
        patientNumber
        name
      }
      receipt {
        id
        treatmentMonth
        scope
      }
      request {
        ...RequestFields
      }
    }
  }
`);

const CREATE = graphql(`
  mutation CreateClaimWithdrawal($receiptId: Long!, $reason: String!) {
    createClaimWithdrawal(receiptId: $receiptId, reason: $reason) {
      id
    }
  }
`);

export type Withdrawal = ClaimWithdrawalsQuery["claimWithdrawals"][number];
const STATUS_VARIANT = { 作成中: "pending", 申出中: "info", 結果済: "done" } as const;

export function WithdrawalTable({
  rows,
  selectedId,
  onSelect,
}: {
  rows: Withdrawal[];
  selectedId: string | undefined;
  onSelect: (id: string) => void;
}) {
  return (
    <DataTable
      rows={rows.map((row) => ({ ...row, id: String(row.request.id) }))}
      title={({ patient }) => patient.name}
      titleHeader="患者"
      number={({ patient }) => patient.patientNumber}
      detail={({ receipt }) => receipt.scope}
      selectedId={selectedId}
      onSelect={onSelect}
      empty="取下げの申出はありません。"
      columns={[
        { header: "診療月", width: "w-26", cell: ({ receipt }) => formatMonth(receipt.treatmentMonth) },
        { header: "請求月", width: "w-26", cell: ({ claimMonth }) => formatMonth(claimMonth) },
        { header: "理由", width: "w-44", wrap: true, cell: ({ request }) => request.reason },
        {
          header: "申出日",
          width: "w-24",
          cell: ({ request }) => (request.submittedOn ? formatShortDate(request.submittedOn) : "―"),
        },
        {
          header: "状態",
          width: "w-22",
          cell: ({ request }) => <Badge variant={STATUS_VARIANT[request.status]}>{request.status}</Badge>,
        },
      ]}
    />
  );
}

export function WithdrawalPanel({ row: { patient, receipt, payer, request } }: { row: Withdrawal }) {
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}　{formatMonth(receipt.treatmentMonth)}診療　{payer}
        </p>
      </div>
      <RequestNotice request={request} />
      <RequestActions request={request} />
    </>
  );
}

/** 通知とは別に、受理された請求を取り下げる */
export function WithdrawDialog({
  row: { receipt, patient },
  onDone,
  onClose,
}: {
  row: ReceiptRow;
  onDone: () => void;
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="請求を取り下げる"
      description={`${patient.name}　${formatMonth(receipt.treatmentMonth)}診療　${receipt.scope}。審査支払機関が受理した請求だけを取り下げられます。`}
      fields={[{ name: "reason", label: "取り下げる理由", type: "textarea", required: true }]}
      action="取下げを作る"
      onSave={async ({ reason }) => {
        await act(CREATE, { receiptId: receipt.id, reason });
        onDone();
      }}
    />
  );
}
