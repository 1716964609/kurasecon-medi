import { ChevronLeftIcon, ChevronRightIcon } from "lucide-react";
import { Button } from "@/components/ui/button";

/** 長い一覧のページ送り。[page] は 0 から数える */
export function Pager({
  page,
  size,
  total,
  onChange,
}: {
  page: number;
  /** 1 ページの件数 */
  size: number;
  total: number;
  onChange: (page: number) => void;
}) {
  const last = Math.ceil(total / size) - 1;
  if (last < 1) return null;
  return (
    <nav aria-label="ページ" className="flex items-center justify-center gap-1 py-4">
      <Button variant="ghost" size="sm" disabled={page === 0} onClick={() => onChange(0)}>
        最初
      </Button>
      <Button variant="ghost" size="sm" disabled={page === 0} onClick={() => onChange(page - 1)}>
        <ChevronLeftIcon data-icon="inline-start" aria-hidden />
        前へ
      </Button>
      <span aria-live="polite" className="min-w-44 text-center text-muted-foreground tabular-nums">
        {(page * size + 1).toLocaleString()}～{Math.min((page + 1) * size, total).toLocaleString()} 件目（
        {(page + 1).toLocaleString()} / {(last + 1).toLocaleString()} ページ）
      </span>
      <Button variant="ghost" size="sm" disabled={page === last} onClick={() => onChange(page + 1)}>
        次へ
        <ChevronRightIcon data-icon="inline-end" aria-hidden />
      </Button>
      <Button variant="ghost" size="sm" disabled={page === last} onClick={() => onChange(last)}>
        最後
      </Button>
    </nav>
  );
}
