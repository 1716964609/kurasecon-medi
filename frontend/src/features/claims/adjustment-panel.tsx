"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { NewHintRuleDialog } from "@/features/hints/hint-rule-dialog";
import { graphql } from "@/gql";
import type { DecideAdjustmentMutationVariables } from "@/gql/graphql";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import type { AdjustmentRow } from "./adjustments";
import { RequestActions, RequestNotice } from "./reassessment-request";

const DECIDE = graphql(`
  mutation DecideAdjustment($id: Long!, $decision: ReviewAdjustmentDecision!, $reason: String) {
    decideReviewAdjustment(id: $id, decision: $decision, reason: $reason) {
      isProcessed
    }
  }
`);

const CONFIRM_INSURER = graphql(`
  mutation ConfirmReviewedInsurer($id: Long!, $input: InsurerConfirmationInput) {
    confirmReviewedInsurer(id: $id, input: $input) {
      isProcessed
    }
  }
`);

const CANDIDATES = graphql(`
  query ReviewMatchCandidates($id: Long!) {
    reviewMatchCandidates(adjustmentId: $id) {
      insuranceName
      patient {
        patientNumber
        name
      }
      receipt {
        id
        totalPoints
      }
    }
  }
`);

const MATCH = graphql(`
  mutation MatchReviewAdjustment($id: Long!, $receiptId: Long!) {
    matchReviewAdjustment(id: $id, receiptId: $receiptId) {
      isProcessed
    }
  }
`);

type Dialog = "再審査" | "再請求" | "対応づけ" | "保険" | "知らせる";

/** 選んだ変更箇所への対応（UC-073 の手順 3～6） */
export function AdjustmentPanel({ row, usesHints }: { row: AdjustmentRow; usesHints: boolean }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);
  const { adjustment, insurer, request, receipt, notice } = row;
  const isApplied = request !== null && request.status !== "作成中";
  const decide = (decision: DecideAdjustmentMutationVariables["decision"], reason?: string) =>
    act(DECIDE, { id: adjustment.id, decision, reason });

  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{receipt.patientName}</h2>
        <p className="text-xs text-muted-foreground">
          {receipt.patientNumber}　{formatMonth(receipt.treatmentMonth)}診療　{notice.payer}
          {row.doctorName && (
            <>
              <br />
              担当医　{row.doctorName}
            </>
          )}
        </p>
      </div>
      {receipt.claimedPoints !== null && receipt.receivablePoints !== null && (
        <dl className="grid grid-cols-[1fr_auto] gap-y-1 px-1">
          <dt className="text-muted-foreground">請求した点数</dt>
          <dd className="text-right">{formatNumber(receipt.claimedPoints)}点</dd>
          <dt className="text-muted-foreground">受け取る点数</dt>
          <dd className="text-right font-bold">{formatNumber(receipt.receivablePoints)}点</dd>
          <dt className="text-muted-foreground">受け取る額</dt>
          <dd className="text-right">{formatYen(Number(receipt.receivableAmount ?? 0))}</dd>
        </dl>
      )}
      {insurer && (
        <Notice
          tone={insurer.isConfirmed ? "done" : "pending"}
          title={insurer.isConfirmed ? "新しい保険を反映しました" : "保険が変わっています"}
          action={insurer.isConfirmed || !receipt.receipt ? undefined : "患者の保険に反映する"}
          onAction={() => setDialog("保険")}
        >
          {insurer.currentInsurerNumber && `${insurer.currentInsurerNumber} から `}
          {insurer.insurerNumber}
          {insurer.number && `　${insurer.symbol ?? ""}・${insurer.number}`}
          {insurer.validFrom && `　${formatShortDate(insurer.validFrom)} から`}
        </Notice>
      )}
      {request && <RequestNotice request={request} />}
      <Refusal reasons={reasons} />
      {!receipt.receipt && (
        <>
          <Notice tone="problem">元のレセプトが見つかりません。</Notice>
          <ActionGroup>
            <ActionItem onClick={() => setDialog("対応づけ")}>レセプトを選ぶ</ActionItem>
          </ActionGroup>
        </>
      )}
      <ActionGroup>
        <ActionItem disabled={isSending || isApplied} onClick={() => submit(() => decide("受け入れ"))}>
          受け入れる
        </ActionItem>
        <ActionItem disabled={isApplied || !receipt.receipt} onClick={() => setDialog("再審査")}>
          再審査を求める
        </ActionItem>
        <ActionItem disabled={isApplied || !receipt.receipt} onClick={() => setDialog("再請求")}>
          取り下げて、直して再請求する
        </ActionItem>
        {usesHints && adjustment.itemName && (
          <ActionItem onClick={() => setDialog("知らせる")}>次から知らせる</ActionItem>
        )}
      </ActionGroup>
      {request && <RequestActions request={request} />}

      {(dialog === "再審査" || dialog === "再請求") && (
        <FormDialog
          open
          onOpenChange={close}
          title={dialog === "再審査" ? "再審査の申出" : "取り下げて、直して再請求"}
          description={[adjustment.itemName, `${formatNumber(adjustment.pointDifference)}点`, adjustment.reason]
            .filter(Boolean)
            .join("　")}
          fields={[
            {
              name: "reason",
              label: dialog === "再審査" ? "再審査を求める理由" : "取り下げる理由",
              type: "textarea",
              required: true,
            },
          ]}
          initial={{ reason: request?.reason ?? "" }}
          onSave={async ({ reason }) => {
            await decide(dialog === "再審査" ? "再審査" : "修正して再請求", reason);
            close();
          }}
        />
      )}
      {dialog === "知らせる" && <NewHintRuleDialog origin={{ reviewAdjustmentId: adjustment.id }} onClose={close} />}
      {dialog === "対応づけ" && <MatchDialog row={row} onClose={close} />}
      {dialog === "保険" && insurer && (
        <FormDialog
          open
          onOpenChange={close}
          title="新しい保険を患者に反映する"
          description={`保険者番号　${insurer.insurerNumber}`}
          fields={[
            { name: "symbol", label: "記号", width: "half" },
            { name: "number", label: "番号", required: true, width: "half" },
            { name: "validFrom", label: "開始日", type: "date", required: true, width: "half" },
            { name: "burdenRate", label: "負担割合（空なら、今と同じ）", type: "number", unit: "割", width: "half" },
          ]}
          initial={{
            symbol: insurer.symbol ?? "",
            number: insurer.number ?? "",
            validFrom: insurer.validFrom ?? "",
          }}
          action="反映する"
          onSave={async ({ symbol, number, validFrom, burdenRate }) => {
            await act(CONFIRM_INSURER, {
              id: adjustment.id,
              input: {
                symbol: symbol || null,
                number,
                validFrom,
                burdenRate: burdenRate ? Number(burdenRate) : null,
              },
            });
            close();
          }}
        />
      )}
    </>
  );
}

/** 元のレセプトを手で選ぶ（A3） */
function MatchDialog({ row, onClose }: { row: AdjustmentRow; onClose: () => void }) {
  const act = useAction();
  const { data } = useData(CANDIDATES, { id: row.adjustment.id });
  if (!data) return null;
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="対応するレセプトを選ぶ"
      description={`${row.receipt.patientName}　${formatMonth(row.receipt.treatmentMonth)}診療　${row.receipt.scope}`}
      fields={[
        {
          name: "receipt",
          label: "レセプト",
          type: "search",
          options: data.reviewMatchCandidates.map(({ patient, receipt, insuranceName }) => ({
            value: String(receipt.id),
            label: `${patient.patientNumber}　${patient.name}　${insuranceName}　${formatNumber(receipt.totalPoints)}点`,
          })),
          required: true,
        },
      ]}
      note={() =>
        data.reviewMatchCandidates.length === 0 && <Notice tone="info">対応させられるレセプトはありません。</Notice>
      }
      onSave={async ({ receipt }) => {
        await act(MATCH, { id: row.adjustment.id, receiptId: Number(receipt) });
        onClose();
      }}
    />
  );
}
