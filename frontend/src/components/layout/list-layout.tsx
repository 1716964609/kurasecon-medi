import { cn } from "@/lib/utils";

/**
 * 一覧型の骨組み（screens.md の 2、ui-guidelines.md の 5）。
 * 左に表示メニューと絞り込み、中央に一覧、右に選んだものへの操作を置く。
 */
export function ListLayout({
  title,
  menu,
  filters,
  children,
  panel,
  panelLabel,
}: {
  title: string;
  menu: React.ReactNode;
  filters?: React.ReactNode;
  children: React.ReactNode;
  /** 渡さないときは、中央を右端まで広げる */
  panel?: React.ReactNode;
  panelLabel?: string;
}) {
  return (
    <>
      <aside
        aria-label="表示と絞り込み"
        className="flex w-53 flex-none flex-col gap-1 overflow-y-auto border-l bg-sidebar px-4 py-6"
      >
        <h1 className="mb-3 pl-3.5 font-heading text-[1.625rem] leading-tight font-semibold">{title}</h1>
        {menu}
        {filters && <div className="mt-auto flex flex-col gap-2.5 pt-6">{filters}</div>}
      </aside>
      <main className="min-w-0 flex-1 overflow-y-auto px-7 py-6">{children}</main>
      {panel && (
        <aside
          aria-label={panelLabel}
          className="flex w-59 flex-none flex-col gap-2.5 overflow-y-auto bg-panel px-4 py-6"
        >
          {panel}
        </aside>
      )}
    </>
  );
}

/** 表示メニューの 1 行。件数を右に出す。 */
export function ListMenuItem({
  label,
  count,
  selected,
  onSelect,
}: {
  label: string;
  count?: number;
  selected: boolean;
  onSelect: () => void;
}) {
  return (
    <button
      type="button"
      aria-pressed={selected}
      onClick={onSelect}
      className={cn(
        "flex items-center justify-between rounded-lg px-3.5 py-2 text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
        selected && "bg-accent font-bold text-accent-foreground hover:bg-accent",
      )}
    >
      <span>{label}</span>
      <span>{count}</span>
    </button>
  );
}
