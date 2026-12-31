"use client";

import { useState } from "react";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import type { HintView } from "@/features/hints/hint";
import type { InquiryView } from "@/features/hints/inquiry";
import { AskDialog } from "@/features/hints/inquiry-dialogs";
import { graphql } from "@/gql";
import type { ProblemFieldsFragment } from "@/gql/graphql";
import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const DISMISS = graphql(`
  mutation DismissProblem($id: Long!, $isDismissed: Boolean!) {
    dismissAccountingProblem(id: $id, isDismissed: $isDismissed) {
      id
    }
  }
`);

const RED = "赤（確定できない）";
const TONES = {
  [RED]: "problem",
  "黄（請求に問題のおそれ）": "pending",
  "青（要確認）": "info",
} as const satisfies Record<ProblemFieldsFragment["severity"], string>;
const TITLES = {
  [RED]: "確定できません",
  "黄（請求に問題のおそれ）": "請求に影響するおそれがあります",
  "青（要確認）": "確認してください",
} as const satisfies Record<ProblemFieldsFragment["severity"], string>;

export const isBlocking = ({ severity }: Pick<ProblemFieldsFragment, "severity">) => severity === RED;

/** 問題の報告。重い順に届く。解決済みのものは出さない（BR-151）。何日も続く同じ問題は、一つにまとめる */
export function ProblemList({
  problems,
  isReadOnly,
  hints = [],
  inquiries = [],
  canAsk,
}: {
  problems: ProblemFieldsFragment[];
  isReadOnly?: boolean;
  /** 診察と病棟で示した、同じ内容の手がかり。答えを並べる（FR-162） */
  hints?: HintView[];
  /** この会計で、医師に聞いたこと（UC-092） */
  inquiries?: InquiryView[];
  /** 算定ナビを使っていて、医師に聞けるか */
  canAsk?: boolean;
}) {
  const [askingId, setAskingId] = useState<number | null>(null);
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const groups = new Map<string, ProblemFieldsFragment[]>();
  for (const problem of problems) {
    if (problem.isDismissed) continue;
    const key = `${problem.severity}${problem.message}`;
    groups.set(key, [...(groups.get(key) ?? []), problem]);
  }

  async function dismiss(group: ProblemFieldsFragment[]) {
    for (const { id } of group) await act(DISMISS, { id, isDismissed: true });
  }

  return (
    <>
      <Refusal reasons={reasons} />
      {[...groups].map(([key, group]) => {
        const { severity, message, hintKey, id } = group[0];
        const hint = hintKey ? hints.find((view) => view.hint.hintKey === hintKey) : undefined;
        const asked = inquiries.filter(({ inquiry }) => inquiry.subject === message);
        const dates = [...new Set(group.map(({ serviceDate }) => serviceDate))].filter((date) => date !== null).sort();
        return (
          <Notice
            key={key}
            tone={TONES[severity]}
            title={[describeDates(dates), TITLES[severity]].filter(Boolean).join("　")}
            // 赤は、内容を直さないと消えない
            action={severity === RED || isReadOnly ? undefined : "解決済みにする"}
            onAction={() => !isSending && submit(() => dismiss(group))}
          >
            {message}
            {hint && hint.hint.status !== "表示中" && <p className="mt-1 font-medium">{describeAnswer(hint)}</p>}
            {asked.map((view) => (
              <p key={view.inquiry.id} className="mt-1 font-medium">
                {describeInquiry(view)}
              </p>
            ))}
            {canAsk && asked.length === 0 && (
              <Button
                variant="ghost"
                size="xs"
                className="mt-1 -ml-2 hover:bg-background/60 hover:text-current"
                onClick={() => setAskingId(id)}
              >
                医師に確認
              </Button>
            )}
          </Notice>
        );
      })}
      {askingId !== null && <AskDialog problemReportId={askingId} onClose={() => setAskingId(null)} />}
    </>
  );
}

/** 例：26/12/25、26/12/25 など 5 日 */
const describeDates = (dates: string[]) =>
  dates.length > 1 ? `${formatShortDate(dates[0])} など ${dates.length} 日` : dates.map(formatShortDate).join();

function describeAnswer({ hint, answeredByName }: HintView) {
  if (hint.status === "解消") return "記録が直され、条件を満たしました（対応済み）";
  const by = [answeredByName, hint.answeredAt && formatDateTime(toLocal(hint.answeredAt))].filter(Boolean).join("、");
  return `「${hint.answer}」と答えがありました（${by}）`;
}

function describeInquiry({ inquiry, doctorName, repliedByName, overdueDays }: InquiryView) {
  if (inquiry.status === "返事待ち") {
    const due = `${formatShortDate(inquiry.dueOn)} まで`;
    return `${doctorName}に確認中（${overdueDays > 0 ? `期限を ${overdueDays} 日過ぎています` : due}）`;
  }
  return `${repliedByName ?? doctorName}の返事：${[inquiry.answer, inquiry.reply].filter(Boolean).join("　")}`;
}
