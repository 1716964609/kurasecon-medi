import { cn } from "@/lib/utils";
import type { Mark } from "./build";

const LOOKS: Record<Mark["status"], { symbol: string; className: string }> = {
  実施済: { symbol: "●", className: "text-done" },
  スキップ: { symbol: "✖", className: "text-foreground" },
  予定日超過: { symbol: "〇", className: "font-bold text-problem-strong" },
  未投与: { symbol: "・", className: "font-bold text-primary" },
};
const STATUSES = Object.keys(LOOKS) as Mark["status"][];

/** 投与の印。形でも区別する（BR-228、ui-guidelines.md の 6.1） */
export function MarkSymbol({ status }: { status: Mark["status"] }) {
  const { symbol, className } = LOOKS[status];
  return (
    <span aria-hidden className={cn("inline-block w-4 text-center leading-none", className)}>
      {symbol}
    </span>
  );
}

export function MarkLegend() {
  return (
    <ul aria-label="印の意味" className="flex gap-3.5 text-xs text-muted-foreground">
      {STATUSES.map((status) => (
        <li key={status} className="flex items-center gap-0.5">
          <MarkSymbol status={status} />
          {status}
        </li>
      ))}
    </ul>
  );
}
