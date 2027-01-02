import { Notice } from "@/components/notice";
import { withoutRuleNumbers } from "@/lib/api";
import type { ReceiptProblem } from "./receipts";

/** 誤りの可能性があるもの。請求に入れられないものは赤にする（UC-068 の手順 6） */
export function ReceiptProblems({ problems }: { problems: ReceiptProblem[] }) {
  // 種類と重さが同じものは、一つにまとめる
  const groups = Map.groupBy(problems, ({ kind, blocksClaim }) => `${blocksClaim}${kind}`);
  return [...groups].map(([key, same]) => (
    <Notice key={key} tone={same[0].blocksClaim ? "problem" : "pending"} title={same[0].kind}>
      <ul className="divide-y divide-current/15">
        {[...new Set(same.map(({ message }) => message))].map((message) => (
          <li key={message} className="py-1.5 first:pt-0 last:pb-0">
            {withoutRuleNumbers(message)}
          </li>
        ))}
      </ul>
    </Notice>
  ));
}
