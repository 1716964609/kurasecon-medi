"use client";

import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import type { InsurerMailingsQuery } from "@/gql/graphql";
import { formatDate, formatMonth } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { CertificatePage } from "./certificate-dialog";
import { StatementSheet } from "./statement-sheet";
import { INSURER_MAILINGS, toStatementSheet } from "./statements";

type Mailing = InsurerMailingsQuery["insurerMailings"][number];

/** 保険会社ごとに、送付状、明細書、診断書を続けて印刷する（UC-084 の手順 6）。同意が一つでも欠けていれば断られる */
export function MailingPrint({ statementIds, onClose }: { statementIds: number[]; onClose: () => void }) {
  const { data, error } = useData(INSURER_MAILINGS, { ids: statementIds });
  const today = useNow()?.slice(0, 10) ?? "";
  return (
    <PrintDialog
      open={data !== undefined || error !== null}
      onOpenChange={onClose}
      title="保険会社に送る書類"
      fileName={["保険会社に送る書類", today]}
      pages={
        error
          ? [<Refusal key="error" reasons={error.reasons} />]
          : (data?.insurerMailings ?? []).flatMap((mailing, index) => [
              <CoverLetter key={`cover${index}`} mailing={mailing} today={today} />,
              ...mailing.statements.map((view) => (
                <StatementSheet key={`statement${view.statement.id}`} sheet={toStatementSheet(view)} />
              )),
              ...mailing.certificates.map((document) => (
                <CertificatePage key={`certificate${document.certificate.certificate.id}`} document={document} />
              )),
            ])
      }
    />
  );
}

function CoverLetter({ mailing: m, today }: { mailing: Mailing; today: string }) {
  return (
    <>
      <p className="text-right text-sm">{today && formatDate(today)}</p>
      <div className="text-sm">
        {m.recipientPostalCode && <p>〒{m.recipientPostalCode}</p>}
        <p>{m.recipientAddress}</p>
        <p className="text-base font-bold">{m.recipientName}</p>
        <p>{m.recipientDepartment} 御中</p>
      </div>
      <div className="text-right text-sm">
        <p>{m.institutionName}</p>
        <p>{m.institutionAddress}</p>
        <p>{m.institutionPhoneNumber}</p>
      </div>
      <p className="text-center text-xl font-bold">書類の送付について</p>
      <p className="text-sm">次の書類をお送りします。</p>
      <PrintRows
        rows={m.statements.map(({ statement, header }) => [
          `${header.patientName}　${formatMonth(statement.periodStart.slice(0, 7))}分　${statement.scope}`,
          `明細書${statement.accidentCertificateId ? "と診断書" : ""}　${formatYen(Number(statement.billedAmount))}`,
        ])}
      />
      <p className="text-right font-bold">合計　{formatYen(Number(m.totalAmount))}</p>
    </>
  );
}
