import { cn } from "@/lib/utils";

/**
 * 作業型の骨組み（screens.md の 2、ui-guidelines.md の 5）。
 * 左に過去の内容、中央に今日の内容、右に操作を置く。
 */
export function WorkLayout({
  past,
  children,
  panel,
  panelLabel,
  wide = false,
}: {
  past: React.ReactNode;
  children: React.ReactNode;
  panel: React.ReactNode;
  panelLabel: string;
  /** 中央に選択欄の多い表を置くとき、左を少し狭くする */
  wide?: boolean;
}) {
  return (
    <>
      <div className={cn("flex flex-1 flex-col overflow-hidden pt-5 pl-7", wide ? "min-w-130" : "min-w-140")}>
        {past}
      </div>
      <main
        className={cn(
          "z-10 flex flex-1 flex-col gap-6 overflow-y-auto bg-background px-7 py-6 shadow-[-6px_0_24px_rgba(76,44,130,.10)]",
          wide ? "min-w-120" : "min-w-110",
        )}
      >
        {children}
      </main>
      <aside
        aria-label={panelLabel}
        className="z-10 flex w-51 flex-none flex-col gap-2.5 overflow-y-auto bg-panel px-4 py-6"
      >
        {panel}
      </aside>
    </>
  );
}
