import { cn } from "@/lib/utils";

/**
 * 診療録の用紙。紙のカルテの二号用紙と同じ、左に症状と経過、右に処方や検査を書く形にする。
 * 狭いところでは上下に並べる
 */
export function ChartPaper({
  notes,
  orders,
  ordersAction,
  isToday = false,
  drop,
}: {
  notes: React.ReactNode;
  orders: React.ReactNode;
  /** 右の見出しの端に置くもの */
  ordersAction?: React.ReactNode;
  /** 今日の用紙は、外の線を濃くする */
  isToday?: boolean;
  /** 右の欄に、つかんだオーダーを置けるようにするとき */
  drop?: { target: string; isReady: boolean; isOver: boolean };
}) {
  const heading = "flex h-7.5 items-center border-b border-rule bg-muted px-3 text-xs text-muted-foreground";
  return (
    <div className="@container/paper">
      <div
        className={cn(
          "grid rounded-sm border border-rule bg-background @[25rem]/paper:grid-cols-[1.05fr_1fr]",
          isToday && "border-2 border-primary/60",
        )}
      >
        <section aria-label="症状と経過" className="min-w-0">
          <h4 className={heading}>症状と経過</h4>
          {notes}
        </section>
        <section
          aria-label="処方、検査、処置"
          data-drop={drop?.target}
          className={cn(
            "min-w-0 border-t border-rule transition-colors @[25rem]/paper:border-t-0 @[25rem]/paper:border-l",
            drop?.isReady && "bg-secondary outline-2 -outline-offset-4 outline-primary outline-dashed",
            drop?.isOver && "bg-accent",
          )}
        >
          <h4 className={heading}>
            処方、検査、処置
            <span className="ml-auto">{ordersAction}</span>
          </h4>
          {drop?.isReady && (
            <p className="px-3 py-4 text-center font-bold text-primary">ここに置くと、今日の伝票に写します</p>
          )}
          <div className="divide-y divide-rule">{orders}</div>
        </section>
      </div>
    </div>
  );
}
