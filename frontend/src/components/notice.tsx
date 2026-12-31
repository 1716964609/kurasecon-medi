import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

const TONES = {
  problem: "bg-problem-soft text-problem",
  pending: "bg-pending-soft text-pending",
  done: "bg-done-soft text-done",
  info: "bg-info-soft text-info",
} as const;

/** 色の付いた知らせ。色の使い分けは ui-guidelines.md の 2.2。 */
export function Notice({
  tone,
  title,
  action,
  onAction,
  className,
  children,
}: {
  tone: keyof typeof TONES;
  title?: string;
  action?: string;
  onAction?: () => void;
  className?: string;
  children?: React.ReactNode;
}) {
  return (
    <div className={cn("flex flex-col gap-1.5 rounded-lg px-3.5 py-3", TONES[tone], className)}>
      {title && <p className="font-bold">{title}</p>}
      {children && <div className="text-[0.8125rem] leading-relaxed">{children}</div>}
      {action && (
        <Button
          variant="ghost"
          size="sm"
          className="mt-1 bg-background font-bold hover:bg-background/70 hover:text-current"
          onClick={onAction}
        >
          {action}
        </Button>
      )}
    </div>
  );
}
