"use client";

import { useUrlFilters } from "@/lib/use-url-filters";
import { cn } from "@/lib/utils";
import { RememberList } from "./back-to-list";
import { LeftSheet, RightSheet } from "./sheets";

/**
 * 一覧型の骨組み（screens.md の 2、ui-guidelines.md の 5）。
 * 左に表示メニューと絞り込みの紙、中央の机に一覧、右に選んだものへの操作の紙を置く。
 * 右の紙は、選ぶまで出さない。選ぶと、選んだものから帯でつながって出てくる。狭い画面では、机の上に重ねる。
 */
export function ListLayout({
  title,
  search,
  menu,
  filters,
  children,
  panel,
  panelLabel,
}: {
  title: string;
  /** 患者を探す欄 */
  search?: React.ReactNode;
  menu: React.ReactNode;
  filters?: React.ReactNode;
  children: React.ReactNode;
  /** 右の紙の中身。何も選んでいなければ EmptyPanel にする。渡さないときは、中央を右端まで広げる */
  panel?: React.ReactNode;
  panelLabel?: string;
}) {
  const { params, setParam } = useUrlFilters();
  return (
    <>
      <RememberList title={title} />
      <LeftSheet name={title} label="表示と絞り込み">
        <h1 className="mb-3 pl-3.5 font-heading text-[1.625rem] leading-tight font-semibold">{title}</h1>
        {search && <div className="mb-3">{search}</div>}
        {menu}
        {filters && (
          <div className="mt-4 flex flex-col gap-2.5 border-t pt-4">
            <h2 className="pl-3.5 text-xs text-muted-foreground">絞り込み</h2>
            {filters}
          </div>
        )}
      </LeftSheet>
      <div className="desk relative flex min-w-0 flex-1">
        <main className="scroll-sheet min-w-0 flex-1 px-7 py-6 [--sheet-bottom:1.5rem]">{children}</main>
        {panel && (
          <>
            <div aria-hidden className="picked-link mr-59 bg-row-selected" />
            <RightSheet
              label={panelLabel}
              onClose={params.has("selected") ? () => setParam("selected", null) : undefined}
              className="w-59 duration-200 max-xl:absolute max-xl:inset-y-0 max-xl:right-0 max-xl:has-data-empty-panel:hidden ease-out not-has-data-empty-panel:animate-in not-has-data-empty-panel:slide-in-from-right-full motion-reduce:animate-none"
            >
              {panel}
            </RightSheet>
          </>
        )}
      </div>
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
