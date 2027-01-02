"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import { graphql } from "@/gql";
import type { RecordReassessmentMutationVariables, RequestFieldsFragment } from "@/gql/graphql";
import { formatDate, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

// 再審査の申出と、請求の取下げ。通知への対応と、取下げの一覧で同じものを使う（UC-073 の手順 5、6、A4）

graphql(`
  fragment RequestFields on ReassessmentRequest {
    id
    kind
    status
    reason
    result
    submittedOn
  }
`);

const SUBMIT = graphql(`
  mutation SubmitReassessment($requestId: Long!) {
    submitReassessment(requestId: $requestId) {
      request {
        id
      }
    }
  }
`);

const RECORD = graphql(`
  mutation RecordReassessment($requestId: Long!, $result: ReassessmentRequestResult!) {
    recordReassessmentResult(requestId: $requestId, result: $result) {
      id
    }
  }
`);

const DOCUMENT = graphql(`
  query ReassessmentDocument($requestId: Long!) {
    reassessmentDocument(requestId: $requestId) {
      claimMonth
      insurerNumber
      itemName
      payer
      pointDifference
      reviewReason
      institution {
        name
        institutionCode
        address
        phoneNumber
      }
      patient {
        name
        patientNumber
      }
      receipt {
        treatmentMonth
        scope
        totalPoints
      }
      request {
        kind
        reason
        submittedOn
      }
    }
  }
`);

export function RequestNotice({ request }: { request: RequestFieldsFragment }) {
  return (
    <Notice tone={request.status === "結果済" ? "done" : "info"} title={`${request.kind}：${request.status}`}>
      {request.reason}
      {request.submittedOn && <p>{formatShortDate(request.submittedOn)} に申し出</p>}
      {request.result && <p>結果　{request.result}</p>}
    </Notice>
  );
}

/** 書類を出し、結果を入れる */
export function RequestActions({ request }: { request: RequestFieldsFragment }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [dialog, setDialog] = useState<"結果" | "申出書" | null>(null);
  const close = () => setDialog(null);
  const isWithdrawal = request.kind === "取下げ";
  return (
    <>
      <Refusal reasons={reasons} />
      <ActionGroup>
        {request.status === "作成中" ? (
          <ActionItem
            disabled={isSending}
            onClick={() =>
              submit(async () => {
                await act(SUBMIT, { requestId: request.id });
                setDialog("申出書");
              })
            }
          >
            {isWithdrawal ? "取下げの依頼書を出す" : "申出書を出す"}
          </ActionItem>
        ) : (
          <ActionItem onClick={() => setDialog("申出書")}>{isWithdrawal ? "依頼書を印刷" : "申出書を印刷"}</ActionItem>
        )}
        <ActionItem disabled={request.status !== "申出中"} onClick={() => setDialog("結果")}>
          結果を入れる
        </ActionItem>
      </ActionGroup>
      {dialog === "結果" && (
        <FormDialog
          open
          onOpenChange={close}
          title={isWithdrawal ? "取下げの結果" : "再審査の結果"}
          description={isWithdrawal ? "取り下げると、レセプトは「請求保留」になります。" : undefined}
          fields={[
            {
              name: "result",
              label: "結果",
              type: "select",
              options: isWithdrawal ? ["取下げ済"] : ["復活", "原審どおり"],
              required: true,
            },
          ]}
          initial={isWithdrawal ? { result: "取下げ済" } : undefined}
          onSave={async ({ result }) => {
            await act(RECORD, {
              requestId: request.id,
              result: result as RecordReassessmentMutationVariables["result"],
            });
            close();
          }}
        />
      )}
      {dialog === "申出書" && <DocumentPrint requestId={request.id} onClose={close} />}
    </>
  );
}

function DocumentPrint({ requestId, onClose }: { requestId: number; onClose: () => void }) {
  const document = useData(DOCUMENT, { requestId }).data?.reassessmentDocument;
  if (!document) return null;
  const { institution, patient, receipt, request } = document;
  const isWithdrawal = request.kind === "取下げ";
  return (
    <PrintDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={isWithdrawal ? "取下げの依頼書" : "再審査の申出書"}
      fileName={[isWithdrawal ? "取下げ依頼書" : "再審査申出書", patient.patientNumber, receipt.treatmentMonth]}
    >
      <p className="text-center text-2xl font-bold tracking-widest">
        {isWithdrawal ? "診療報酬明細書取下げ依頼書" : "再審査申出書"}
      </p>
      <div className="flex justify-between text-sm">
        <p>審査支払機関（{document.payer}） 御中</p>
        <div className="text-right">
          {request.submittedOn && <p>{formatDate(request.submittedOn)}</p>}
          <p>
            {institution.name}（{institution.institutionCode}）
          </p>
          <p>{institution.address}</p>
          <p>{institution.phoneNumber}</p>
        </div>
      </div>
      <PrintRows
        rows={[
          ["患者", `${patient.name}（${patient.patientNumber}）`],
          ["保険者番号", document.insurerNumber],
          ["診療月", `${formatMonth(receipt.treatmentMonth)}　${receipt.scope}`],
          ["請求月", formatMonth(document.claimMonth)],
          ["請求した点数", `${formatNumber(receipt.totalPoints)}点`],
          ...(isWithdrawal
            ? []
            : ([
                ["項目", document.itemName],
                ["減点", `${formatNumber(document.pointDifference ?? 0)}点`],
                ["審査の理由", document.reviewReason],
              ] as [string, React.ReactNode][])),
        ]}
      />
      <div className="min-h-40 border border-neutral-400 px-3 py-2 text-sm whitespace-pre-wrap">
        <p className="mb-1 font-bold">{isWithdrawal ? "取り下げる理由" : "再審査を求める理由"}</p>
        {request.reason}
      </div>
    </PrintDialog>
  );
}
