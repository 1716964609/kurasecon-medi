"use client";

import { Fragment, useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { graphql } from "@/gql";
import type { AccidentStatementInput } from "@/gql/graphql";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { useFileField } from "./accident-dialogs";
import { usePatientAccidents, type AccidentMonth } from "./accidents";
import { CertificatePage } from "./certificate-dialog";
import { DELAY_TONE, STATEMENT_VARIANT } from "./labels";
import { StatementSheet } from "./statement-sheet";
import { statementInput, toStatementSheet, type StatementView } from "./statements";

const PREVIEW = graphql(`
  query PreviewAccidentStatement($input: AccidentStatementInput!) {
    previewAccidentStatement(input: $input) {
      ...AccidentStatementViewFields
    }
  }
`);

const STATEMENT = graphql(`
  query AccidentStatement($id: Long!) {
    accidentStatement(id: $id) {
      ...AccidentStatementViewFields
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmAccidentStatement($input: AccidentStatementInput!) {
    confirmAccidentStatement(input: $input) {
      statement {
        id
      }
    }
  }
`);

const CANCEL = graphql(`
  mutation CancelAccidentStatement($id: Long!) {
    cancelAccidentStatement(id: $id) {
      id
    }
  }
`);

export const RECORD_SENT = graphql(`
  mutation RecordStatementSent($id: Long!, $on: Date!) {
    recordStatementSent(id: $id, on: $on) {
      id
    }
  }
`);

const CHANGE_DUE = graphql(`
  mutation ChangeStatementDueDate($id: Long!, $on: Date!) {
    changeStatementDueDate(id: $id, on: $on) {
      id
    }
  }
`);

const CERTIFICATE = graphql(`
  query StatementCertificate($id: Long!, $accidentInsurerId: Long) {
    accidentCertificate(id: $id, accidentInsurerId: $accidentInsurerId) {
      ...CertificateDocumentFields
    }
  }
`);

/** 委任は、患者が受け取りを病院に任せたとき（UC-086 の A3）。写しは、保険会社が明細書を求めたとき（UC-087 の手順 7） */
type Recipient = { kind: "委任" | "写し"; insurerId: number; fileId?: number };

/** D32 診療報酬明細書。作る前の確認、送付、作り直し（UC-084、UC-086、UC-087） */
export function StatementDialog({
  month,
  patientId,
  today,
  onConfirm,
  onClose,
}: {
  /** 開いたときの行。明細書がまだなければ、これから作る */
  month: AccidentMonth;
  patientId: number;
  today: string;
  /** 確定して、新しい明細書ができたとき */
  onConfirm?: (id: number) => void;
  onClose: () => void;
}) {
  const [statementId, setStatementId] = useState(month.statement?.id);
  const [isRevising, setIsRevising] = useState(false);
  const [recipient, setRecipient] = useState<Recipient>();
  const isNew = statementId === undefined;
  const input: AccidentStatementInput = {
    ...statementInput(month),
    mandatedInsurerId:
      isRevising && month.statement?.purpose === "委任による請求"
        ? month.statement.trafficAccidentInsurerId
        : recipient?.kind === "委任"
          ? recipient.insurerId
          : null,
    mandateFileId: recipient?.fileId ?? null,
    recipientInsurerId: recipient?.kind === "写し" ? recipient.insurerId : null,
  };
  const preview = useData(PREVIEW, { input }, { enabled: isNew || isRevising });
  const saved = useData(STATEMENT, { id: statementId ?? 0 }, { enabled: !isNew && !isRevising });
  const query =
    isNew || isRevising
      ? { ...preview, data: preview.data?.previewAccidentStatement }
      : { ...saved, data: saved.data?.accidentStatement };

  return (
    <Dialog open onOpenChange={onClose}>
      <DialogContent className="flex max-h-[calc(100dvh-3rem)] flex-col sm:max-w-5xl">
        <DialogHeader>
          <DialogTitle>{isRevising ? "明細書を作り直す" : isNew ? "明細書を作る" : "診療報酬明細書"}</DialogTitle>
          <DialogDescription>
            {query.data?.header.patientName}　{formatMonth(month.treatmentMonth)}分　{month.scope}　
            {query.data?.statement.purpose}
          </DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {(view) => (
            <StatementBody
              month={month}
              view={view}
              patientId={patientId}
              today={today}
              isRevising={isRevising}
              isDraft={isNew || isRevising}
              // 作り直した後の新しい版には、前の版の入金などは当てはまらない
              isOriginal={statementId === month.statement?.id}
              recipient={recipient}
              input={input}
              onRecipient={setRecipient}
              onRevise={setIsRevising}
              onConfirm={(id) => {
                setStatementId(id);
                setIsRevising(false);
                onConfirm?.(id);
              }}
              onClose={onClose}
            />
          )}
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}

function StatementBody({
  month,
  view,
  patientId,
  today,
  input,
  isRevising,
  isDraft,
  isOriginal,
  recipient,
  onRecipient,
  onRevise,
  onConfirm,
  onClose,
}: {
  month: AccidentMonth;
  view: StatementView;
  patientId: number;
  today: string;
  input: AccidentStatementInput;
  isRevising: boolean;
  isDraft: boolean;
  isOriginal: boolean;
  recipient: Recipient | undefined;
  onRecipient: (recipient: Recipient | undefined) => void;
  onRevise: (isRevising: boolean) => void;
  onConfirm: (id: number) => void;
  onClose: () => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [isPrinting, setIsPrinting] = useState(false);
  const [dialog, setDialog] = useState<"送付" | "予定日" | "送り先" | "取り消す" | null>(null);
  const fileField = useFileField(patientId);
  const { statement, missing, patientPayment, feeInvoice } = view;
  const insurers =
    usePatientAccidents(patientId).data?.patientTrafficAccidents.find(
      ({ accident }) => accident.id === month.route.patientTrafficAccidentId,
    )?.insurers ?? [];

  const isForPatient = statement.purpose === "患者に交付";
  const sheet = toStatementSheet(view);
  const collection = isOriginal ? month.collection : null;
  // 患者は、受け取りを病院に任せられる。保険会社は、健康保険で診療した分の明細書も求められる
  const choosing: Recipient["kind"] | null =
    !isDraft || isRevising
      ? null
      : month.route.method === "窓口で全額"
        ? "委任"
        : month.route.method === "健康保険" && month.route.copaymentPayer === "患者"
          ? "写し"
          : null;
  const recipients = insurers
    .filter(({ accidentInsurer }) => choosing !== "委任" || accidentInsurer.role === "相手の自賠責")
    .map(({ accidentInsurer, autoInsurer }) => ({ value: String(accidentInsurer.id), label: autoInsurer.name }));
  const needsRecipient = choosing === "写し" && !recipient;
  const needsRevision = !isDraft && statement.needsRevision && statement.status !== "取消済";

  return (
    <>
      <div className="grid min-h-0 grid-cols-[1fr_16rem] gap-5 overflow-y-auto">
        <div className="bg-white p-6 ring-1 ring-border">
          <StatementSheet sheet={sheet} />
        </div>
        <div className="flex flex-col gap-3">
          {!isDraft && (
            <Facts
              rows={[
                [
                  "状態",
                  <Badge key="status" variant={STATEMENT_VARIANT[statement.status]}>
                    {statement.status}
                  </Badge>,
                ],
                ["版", `第 ${statement.version} 版`],
                statement.sentOn && [isForPatient ? "渡した日" : "送付日", formatShortDate(statement.sentOn)],
                statement.dueOn && ["入金予定日", formatShortDate(statement.dueOn)],
                collection && statement.dueOn && ["入金額", formatYen(Number(collection.paidAmount))],
                feeInvoice && [
                  "文書料",
                  `${formatYen(Number(feeInvoice.amount))}　${feeInvoice.balanceKind === "なし" ? "領収済み" : "未収"}`,
                ],
              ]}
            />
          )}
          {missing.map(({ kind, message, assignee }) => (
            <Notice key={kind} tone="problem" title={kind}>
              {message}。担当は{assignee}です。
            </Notice>
          ))}
          {isDraft && patientPayment && (
            <Facts
              title="この期間の、患者の会計"
              rows={[
                ["請求", formatYen(Number(patientPayment.billedAmount))],
                ["領収", formatYen(Number(patientPayment.paidAmount))],
                Number(patientPayment.balance) !== 0 && [
                  Number(patientPayment.balance) > 0 ? "未収" : "過入",
                  <strong key="balance" className="text-problem">
                    {formatYen(Math.abs(Number(patientPayment.balance)))}
                  </strong>,
                ],
              ]}
            />
          )}
          {choosing &&
            (recipient ? (
              <Notice
                tone="info"
                title={choosing === "委任" ? "受け取りを病院に任されています" : "保険会社に渡します"}
                action={choosing === "委任" ? "患者に渡す形に戻す" : "選び直す"}
                onAction={() => onRecipient(undefined)}
              >
                {sheet.insurer} に送ります。
                {choosing === "委任" && "支払方法は「窓口で全額」のまま変わりません。"}
              </Notice>
            ) : (
              <Button
                variant="secondary"
                size="sm"
                disabled={recipients.length === 0}
                title={
                  recipients.length > 0
                    ? undefined
                    : `先に、${choosing === "委任" ? "相手の自賠責の会社" : "保険会社"}を登録してください`
                }
                onClick={() => setDialog("送り先")}
              >
                {choosing === "委任" ? "受け取りを病院に任せるとき" : "明細書を求めた保険会社を選ぶ"}
              </Button>
            ))}
          {needsRevision && (
            <Notice tone="problem" title="請求後変更" action="新しい版を作る" onAction={() => onRevise(true)}>
              確定した後に会計か支払方法が変わりました。
              {isOriginal && month.revisedAmount !== null && Number(month.revisedAmount) > 0 && (
                <>今の会計では {formatYen(Number(month.revisedAmount))} です。</>
              )}
              残る日がないときは、下の「この明細書を取り消す」を使ってください。
            </Notice>
          )}
          {needsRevision && (
            <Button variant="ghost" size="sm" className="text-muted-foreground" onClick={() => setDialog("取り消す")}>
              この明細書を取り消す
            </Button>
          )}
          {isRevising && (
            <Notice tone="info">
              確定すると、第 {month.statement?.version} 版は「取消済」になります。文書料は、もう一度は加えません。
            </Notice>
          )}
          {collection?.delay && (
            <Notice tone={DELAY_TONE[collection.delay]}>入金予定日を {collection.lateDays} 日過ぎています。</Notice>
          )}
          {!sheet.isHealthInsurance && (
            <p className="text-xs text-muted-foreground">
              技術と診察には {statement.technicalRatePercent}% を加えています。薬剤等、その他、文書料には加えません。
            </p>
          )}
          <Refusal reasons={reasons} />
        </div>
      </div>
      <DialogFooter>
        {!isDraft && (
          <>
            {statement.status === "確定" && (
              <Button className="mr-auto" variant="secondary" onClick={() => setDialog("送付")}>
                {isForPatient ? "渡した日を登録" : "送付日を登録"}
              </Button>
            )}
            {(statement.status === "送付済" || statement.status === "一部入金") && (
              <Button className="mr-auto" variant="ghost" onClick={() => setDialog("予定日")}>
                入金予定日を直す
              </Button>
            )}
            <Button variant="secondary" disabled={statement.status === "取消済"} onClick={() => setIsPrinting(true)}>
              {statement.accidentCertificateId ? "明細書と診断書を印刷" : "明細書を印刷"}
            </Button>
          </>
        )}
        <Button variant={isDraft ? "secondary" : "default"} onClick={isRevising ? () => onRevise(false) : onClose}>
          {isDraft ? "やめる" : "閉じる"}
        </Button>
        {isDraft && (
          <Button
            disabled={missing.length > 0 || needsRecipient || isSending}
            title={needsRecipient ? "先に、明細書を渡す保険会社を選んでください" : undefined}
            onClick={() =>
              submit(async () => {
                const { confirmAccidentStatement } = await act(CONFIRM, { input });
                onConfirm(confirmAccidentStatement.statement.id);
              })
            }
          >
            確定する
          </Button>
        )}
      </DialogFooter>

      {isPrinting && (
        <StatementPrint
          view={view}
          title={isForPatient ? "患者に渡す書類" : "保険会社に送る書類"}
          onClose={() => setIsPrinting(false)}
        />
      )}
      {dialog === "送り先" && choosing && (
        <FormDialog
          open
          onOpenChange={() => setDialog(null)}
          title={choosing === "委任" ? "受け取りを病院に任せる" : "明細書を求めた保険会社"}
          description={
            choosing === "委任"
              ? "患者の代わりに、病院が相手の自賠責の会社に請求します。限度額を超えた分は、患者の未収として残ります。"
              : "健康保険で診療した事故の分の明細書を、求められたときに渡します。"
          }
          fields={[
            { name: "insurer", label: "送り先", type: "select", options: recipients, required: true },
            ...(choosing === "委任" ? [fileField("患者の委任状")] : []),
          ]}
          initial={{ insurer: recipients[0]?.value ?? "" }}
          action="決める"
          onSave={({ insurer, fileId }) => {
            onRecipient({
              kind: choosing,
              insurerId: Number(insurer),
              fileId: choosing === "委任" ? Number(fileId) : undefined,
            });
            setDialog(null);
          }}
        />
      )}
      {(dialog === "送付" || dialog === "予定日") && (
        <FormDialog
          open
          onOpenChange={() => setDialog(null)}
          title={dialog === "予定日" ? "入金予定日を直す" : isForPatient ? "患者に渡した日" : "保険会社に送った日"}
          description={dialog === "送付" && !isForPatient ? "入金予定日は、送付日の翌月末日になります。" : undefined}
          fields={[{ name: "date", label: "日付", type: "date", required: true }]}
          initial={{ date: dialog === "予定日" ? (statement.dueOn ?? "") : today }}
          onSave={async ({ date }) => {
            const variables = { id: statement.id, on: date };
            await (dialog === "送付" ? act(RECORD_SENT, variables) : act(CHANGE_DUE, variables));
            setDialog(null);
          }}
        />
      )}
      <ConfirmDialog
        open={dialog === "取り消す"}
        onOpenChange={() => setDialog(null)}
        title="明細書を取り消しますか"
        description="支払方法を切り替えて、この明細書の分がなくなったときに使います。文書料の請求も取り消します。"
        action="取り消す"
        onConfirm={async () => {
          await act(CANCEL, { id: statement.id });
          onClose();
        }}
      />
    </>
  );
}

function Facts({
  title,
  rows,
}: {
  title?: string;
  rows: ([label: string, value: React.ReactNode] | "" | false | null)[];
}) {
  return (
    <div className="rounded-lg bg-muted px-4 py-3">
      {title && <p className="mb-1 text-xs text-muted-foreground">{title}</p>}
      <dl className="grid grid-cols-[auto_1fr] items-center gap-x-3 gap-y-1.5">
        {rows
          .filter((row) => !!row)
          .map(([label, value]) => (
            <Fragment key={label}>
              <dt className="text-muted-foreground">{label}</dt>
              <dd className="text-right">{value}</dd>
            </Fragment>
          ))}
      </dl>
    </div>
  );
}

/** 明細書と、一緒に出す診断書。保険会社に渡すときは、読み出すときに同意を確かめる（BR-340） */
function StatementPrint({ view, title, onClose }: { view: StatementView; title: string; onClose: () => void }) {
  const { accidentCertificateId: id, trafficAccidentInsurerId } = view.statement;
  const { data, error } = useData(
    CERTIFICATE,
    { id: id ?? 0, accidentInsurerId: trafficAccidentInsurerId },
    { enabled: id !== null },
  );
  if (id !== null && !data && !error) return null;
  return (
    <PrintDialog
      open
      onOpenChange={onClose}
      title={title}
      fileName={["自賠責の明細書", view.header.patientNumber, view.statement.periodStart]}
      pages={[
        error ? (
          <Refusal key="error" reasons={error.reasons} />
        ) : (
          <StatementSheet key="statement" sheet={toStatementSheet(view)} />
        ),
        ...(data ? [<CertificatePage key="certificate" document={data.accidentCertificate} />] : []),
      ]}
    />
  );
}
