import { Notice } from "@/components/notice";
import type { ReceiptProblem } from "./receipts";

/** 誤りの可能性があるもの。請求に入れられないものは赤にする（UC-068 の手順 6） */
export function ReceiptProblems({ problems }: { problems: ReceiptProblem[] }) {
  return problems.map(({ kind, message, blocksClaim }, index) => (
    <Notice key={`${kind}-${index}`} tone={blocksClaim ? "problem" : "pending"} title={kind}>
      {message}
    </Notice>
  ));
}
