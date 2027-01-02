"use client";

import { useRef, useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { DecideFacilityCriterionMutationVariables } from "@/gql/graphql";
import { fileUrl, uploadFile } from "@/lib/api";
import { formatDate, formatShortDate } from "@/lib/format";
import { withoutHeic } from "@/lib/photo";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { FilingDialog } from "./filing-dialog";
import { ResultDialog } from "./result-dialog";
import { describeThreshold, describeValue, MARKS, type CriterionStatus } from "./standards";
import type { StandardRow } from "./standards-screen";

const DECIDE = graphql(`
  mutation DecideFacilityCriterion(
    $criterionId: Long!
    $standardId: Long!
    $yearMonth: String!
    $decision: FacilityCriterionResultDecision!
  ) {
    decideFacilityCriterion(
      facilityCriterionId: $criterionId
      facilityStandardId: $standardId
      yearMonth: $yearMonth
      decision: $decision
    ) {
      id
    }
  }
`);

const COMPLETE_TASK = graphql(`
  mutation CompleteFacilityTask($id: Long!) {
    completeFacilityTask(id: $id) {
      id
    }
  }
`);

const ACCEPT = graphql(`
  mutation AcceptFacilityFiling($id: Long!, $number: String!, $acceptedOn: Date!, $transitionalUntil: Date) {
    acceptFacilityFiling(
      id: $id
      acceptanceNumber: $number
      acceptedOn: $acceptedOn
      transitionalUntil: $transitionalUntil
    ) {
      validFrom
    }
  }
`);

const RETURN = graphql(`
  mutation ReturnFacilityFiling($id: Long!, $reason: String!) {
    returnFacilityFiling(id: $id, reason: $reason) {
      id
    }
  }
`);

const WITHDRAW = graphql(`
  mutation WithdrawFacilityStandard($id: Long!, $lastDay: Date!) {
    withdrawFacilityStandard(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const SAVE_COPY = graphql(`
  mutation SaveFacilityFilingCopy($id: Long!, $storageKey: String!) {
    saveFacilityFilingCopy(id: $id, storageKey: $storageKey) {
      id
    }
  }
`);

type Decision = DecideFacilityCriterionMutationVariables["decision"];
type Dialog = { kind: "届出" | "受理" | "補正" | "辞退" } | { kind: "対応" | "実績"; criterion: CriterionStatus };

/** 選んだ施設基準の、実績、用件、届出の操作 */
export function StandardPanel({
  row: { standard, wardName, criteria, tasks, dueSoon },
  month,
  today,
  onAddTask,
  onOpenForm9,
}: {
  row: StandardRow;
  month: string;
  today: string;
  onAddTask: () => void;
  onOpenForm9: () => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const input = useRef<HTMLInputElement>(null);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);
  const { id, status, copyStorageKey } = standard;
  const isActive = status === "受理" || status === "停止中";
  const usesForm9 = criteria.some(({ criterion }) => criterion.formNumber?.includes("9")) || standard.nursingRatio;

  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-base font-bold">{standard.name}</h2>
        <p className="text-xs text-muted-foreground">
          {[standard.notation, wardName, standard.nursingRatio && `${standard.nursingRatio} 対 1`]
            .filter(Boolean)
            .join("　")}
          {standard.acceptanceNumber && (
            <>
              <br />
              受理番号　{standard.acceptanceNumber}
            </>
          )}
          {isActive && (
            <>
              <br />
              {formatShortDate(standard.validFrom)} から算定
            </>
          )}
          {status === "審査中" && standard.submittedOn && (
            <>
              <br />
              {formatShortDate(standard.submittedOn)} に提出
            </>
          )}
          {standard.coveredNotations && (
            <>
              <br />
              一緒に算定できる区分　{standard.coveredNotations.split("\n").join("、")}
            </>
          )}
        </p>
      </div>
      {standard.returnedReason && (
        <Notice tone="pending" title="補正か不受理">
          {standard.returnedReason}
        </Notice>
      )}
      {standard.suspendedFrom && (
        <Notice tone="problem" title="算定を止めています">
          {standard.suspendedFrom} から {standard.suspendedTo}
        </Notice>
      )}
      {criteria.map((criterion) => (
        <Criterion
          key={criterion.criterion.id}
          status={criterion}
          onDecide={() => setDialog({ kind: "対応", criterion })}
          onEnter={() => setDialog({ kind: "実績", criterion })}
        />
      ))}
      {tasks.map((task) => {
        const daysLeft = dueSoon.find((notice) => notice.task.id === task.id)?.daysLeft;
        return (
          <Notice
            key={task.id}
            tone={daysLeft === undefined ? "info" : daysLeft < 0 ? "problem" : "pending"}
            title={
              daysLeft === undefined
                ? task.kind
                : daysLeft < 0
                  ? `${task.kind}の期限を ${-daysLeft} 日過ぎました`
                  : `${task.kind}まで あと ${daysLeft} 日`
            }
            action="提出した"
            onAction={() => !isSending && submit(() => act(COMPLETE_TASK, { id: task.id }))}
          >
            期限は {formatShortDate(task.dueOn)}
            {task.graceUntil && `、猶予は ${formatShortDate(task.graceUntil)} まで`}です。
            {task.formNumber && `　${task.formNumber}`}
          </Notice>
        );
      })}
      <Refusal reasons={reasons} />
      <ActionGroup>
        {status === "準備中" && (
          <ActionItem onClick={() => setDialog({ kind: "届出" })}>足りない条件と様式を見る</ActionItem>
        )}
        {status === "審査中" && (
          <>
            <ActionItem onClick={() => setDialog({ kind: "受理" })}>受理を登録</ActionItem>
            <ActionItem onClick={() => setDialog({ kind: "補正" })}>補正、不受理</ActionItem>
          </>
        )}
        {usesForm9 && <ActionItem onClick={onOpenForm9}>様式9 を開く</ActionItem>}
        <ActionItem onClick={onAddTask}>用件を登録</ActionItem>
        {copyStorageKey && (
          <ActionItem onClick={() => window.open(fileUrl(copyStorageKey), "_blank", "noopener")}>
            届出書の写しを見る
          </ActionItem>
        )}
        <ActionItem
          disabled={isSending}
          title="届出書と添付資料の写しは、適時調査のときに見せます"
          onClick={() => input.current?.click()}
        >
          {copyStorageKey ? "写しを入れ替える" : "届出書の写しを付ける"}
        </ActionItem>
      </ActionGroup>
      {isActive && (
        <ActionGroup>
          <ActionItem onClick={() => setDialog({ kind: "辞退" })}>算定をやめる（辞退）</ActionItem>
        </ActionGroup>
      )}
      <input
        ref={input}
        type="file"
        hidden
        accept=".pdf,image/*"
        aria-label="届出書の写しを選ぶ"
        onChange={(event) => {
          const [file] = event.target.files ?? [];
          event.target.value = "";
          if (file)
            submit(async () => act(SAVE_COPY, { id, storageKey: (await uploadFile(await withoutHeic(file))).key }));
        }}
      />

      {dialog?.kind === "届出" && <FilingDialog standardId={id} today={today} onClose={close} />}
      {dialog?.kind === "対応" && (
        <FormDialog
          open
          onOpenChange={close}
          title="対応を選ぶ"
          description={`${standard.name}　${dialog.criterion.criterion.name}`}
          fields={[
            {
              name: "decision",
              label: "対応",
              type: "select",
              options: ["経過観察", "改善", "変更届"],
              required: true,
            },
          ]}
          initial={{ decision: dialog.criterion.result?.decision ?? "" }}
          note={({ decision }) =>
            decision === "変更届" &&
            dialog.criterion.changeDueOn && (
              <Notice tone="info">
                {formatShortDate(dialog.criterion.changeDueOn)} までに届け出ると、
                {dialog.criterion.changeEffectiveFrom && formatShortDate(dialog.criterion.changeEffectiveFrom)}{" "}
                から新しい入院料に変わります。
              </Notice>
            )
          }
          onSave={async ({ decision }) => {
            await act(DECIDE, {
              criterionId: dialog.criterion.criterion.id,
              standardId: id,
              yearMonth: month,
              decision: decision as Decision,
            });
            close();
          }}
        />
      )}
      {dialog?.kind === "実績" && (
        <ResultDialog
          standardId={id}
          criterion={dialog.criterion.criterion}
          yearMonth={month}
          result={dialog.criterion.isUnconfirmed ? undefined : dialog.criterion.result}
          onClose={close}
        />
      )}
      {dialog?.kind === "受理" && (
        <FormDialog
          open
          onOpenChange={close}
          title="受理を登録"
          description="受理日から、算定を始める日を決めます。"
          fields={[
            { name: "number", label: "受理番号", required: true },
            { name: "acceptedOn", label: "受理日", type: "date", required: true, width: "half" },
            { name: "transitionalUntil", label: "経過措置の期限", type: "date", width: "half" },
          ]}
          initial={{ acceptedOn: today }}
          onSave={async ({ number, acceptedOn, transitionalUntil }) => {
            await act(ACCEPT, { id, number, acceptedOn, transitionalUntil: transitionalUntil || null });
            close();
          }}
        />
      )}
      {dialog?.kind === "補正" && (
        <FormDialog
          open
          onOpenChange={close}
          title="補正、不受理"
          description="「準備中」に戻します。算定は始まりません。"
          fields={[{ name: "reason", label: "理由", type: "textarea", required: true }]}
          onSave={async ({ reason }) => {
            await act(RETURN, { id, reason });
            close();
          }}
        />
      )}
      {dialog?.kind === "辞退" && (
        <FormDialog
          open
          onOpenChange={close}
          title="算定をやめる"
          description={`${standard.name}の辞退届を出したら登録します。`}
          fields={[{ name: "lastDay", label: "最後に算定する日", type: "date", required: true }]}
          initial={{ lastDay: today }}
          note={({ lastDay }) =>
            lastDay && <Notice tone="info">{formatDate(lastDay)} の次の日から、関係する算定を止めます。</Notice>
          }
          action="辞退する"
          onSave={async ({ lastDay }) => {
            await act(WITHDRAW, { id, lastDay });
            close();
          }}
        />
      )}
    </>
  );
}

const TONES = { 緑: "done", 黄: "pending", 灰: "info", 赤: "problem" } as const;

/** 一つの条件の実績と、満たしていないときの対応（UC-055 の手順 3、4） */
function Criterion({
  status: { mark, criterion, result, isAutomatic, isUnconfirmed, unmetMonths, toleratedMonths },
  onDecide,
  onEnter,
}: {
  status: CriterionStatus;
  onDecide: () => void;
  onEnter: () => void;
}) {
  const isOutside = mark === "黄" || mark === "赤";
  return (
    <Notice
      tone={TONES[mark]}
      title={`${criterion.name}　${MARKS[mark].label}`}
      action={isOutside && !isUnconfirmed ? "対応を選ぶ" : undefined}
      onAction={onDecide}
    >
      実績 {describeValue(result)}　基準 {describeThreshold(criterion)}
      {isUnconfirmed && <p>この月の結果がまだありません。前の月の状態を引き継いでいます。</p>}
      {unmetMonths > 0 && (
        <p>
          {unmetMonths} か月続けて外れています。
          {mark === "黄" && toleratedMonths > 0 && `${toleratedMonths} か月までは、届出がいりません。`}
        </p>
      )}
      {result?.decision && <p>対応　{result.decision}</p>}
      {/* 自動で計算できない条件は、職員が入れる */}
      {!isAutomatic && (
        <Button
          variant="ghost"
          size="sm"
          className="mt-1.5 w-full bg-background font-bold hover:bg-background/70 hover:text-current"
          onClick={onEnter}
        >
          {isUnconfirmed ? "実績を入れる" : "実績を直す"}
        </Button>
      )}
    </Notice>
  );
}
