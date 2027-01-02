import { ChevronRightIcon } from "lucide-react";
import Link from "next/link";

export type TodayItem = { label: string; note: string; href: string };

/** 仕事の初めの画面の一番上に出す、今日まだ終わっていないもの。なければ、何も出さない */
export function TodayBar({ items }: { items: TodayItem[] }) {
  if (items.length === 0) return null;
  return (
    <nav
      aria-label="今日やること"
      className="mb-4 flex flex-wrap items-center gap-x-2 gap-y-1.5 rounded-lg bg-background px-4 py-2 shadow-raised"
    >
      <h2 className="mr-1.5 text-xs text-muted-foreground">今日やること</h2>
      {items.map(({ label, note, href }) => (
        <Link
          key={label}
          href={href}
          className="flex items-center gap-1.5 rounded-full py-1 pr-1.5 pl-3 outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
        >
          {label}
          <strong className="tabular-nums">{note}</strong>
          <ChevronRightIcon className="size-4 text-muted-foreground" aria-hidden />
        </Link>
      ))}
    </nav>
  );
}
