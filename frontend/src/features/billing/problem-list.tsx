"use client";

import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { graphql } from "@/gql";
import type { ProblemFieldsFragment } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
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
export function ProblemList({ problems, isReadOnly }: { problems: ProblemFieldsFragment[]; isReadOnly?: boolean }) {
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
        const { severity, message } = group[0];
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
          </Notice>
        );
      })}
    </>
  );
}

/** 例：26/12/25、26/12/25 など 5 日 */
const describeDates = (dates: string[]) =>
  dates.length > 1 ? `${formatShortDate(dates[0])} など ${dates.length} 日` : dates.map(formatShortDate).join();
