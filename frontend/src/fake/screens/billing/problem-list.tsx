import { Notice } from "@/components/notice";
import type { AccountingProblem, SyncConflict } from "@/fake/types";

const TONES = { 赤: "problem", 黄: "pending", 青: "info" } as const;
const SEVERITIES = ["赤", "黄", "青"] as const;
const MEANINGS = { 赤: "確定できません", 黄: "請求に影響するおそれがあります", 青: "確認してください" } as const;

/** 問題の報告。重い順に並べ、解決済みのものは出さない（BR-151） */
export function ProblemList({
  problems,
  onResolve,
}: {
  problems: AccountingProblem[];
  onResolve?: (problem: AccountingProblem) => void;
}) {
  const open = problems.filter((problem) => !problem.isResolved);

  return SEVERITIES.flatMap((severity) =>
    open
      .filter((problem) => problem.severity === severity)
      .map((problem) => (
        <Notice
          key={problem.id}
          tone={TONES[severity]}
          title={MEANINGS[severity]}
          // 赤は、内容を直さないと消えない
          action={severity !== "赤" && onResolve ? "解決済みにする" : undefined}
          onAction={() => onResolve?.(problem)}
        >
          {problem.message}
        </Notice>
      )),
  );
}

/** 取り込みを決めていないオーダー。決めるまで確定できない（UC-059 の A2） */
export function ConflictList({
  conflicts,
  onResolve,
}: {
  conflicts: SyncConflict[];
  onResolve: (conflict: SyncConflict, resolution: NonNullable<SyncConflict["resolution"]>) => void;
}) {
  return conflicts
    .filter((conflict) => !conflict.resolution)
    .map((conflict) => (
      <Notice key={conflict.id} tone="pending" title={conflict.reason}>
        <p>{conflict.content}</p>
        <div className="mt-2 flex flex-wrap gap-2">
          {(conflict.unit ? (["会計に取り込む", "取り込まない"] as const) : (["変更を確認済み"] as const)).map(
            (resolution) => (
              <button
                key={resolution}
                type="button"
                className="h-7.5 rounded-full bg-background px-3.5 font-bold outline-none hover:bg-background/70 focus-visible:ring-2 focus-visible:ring-ring"
                onClick={() => onResolve(conflict, resolution)}
              >
                {resolution}
              </button>
            ),
          )}
        </div>
      </Notice>
    ));
}
