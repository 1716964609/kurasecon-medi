"use client";

import { useNow } from "@/lib/use-now";
import { useWorkCounts } from "./work-counts";

/** 主メニューの「オーダー」の右上に出す、自分が処理する件数 */
export function OrderCount() {
  const now = useNow();
  return now && <Count today={now.slice(0, 10)} />;
}

function Count({ today }: { today: string }) {
  const { counts } = useWorkCounts(today);
  const total = Object.values(counts).reduce((sum, count) => sum + count, 0);
  if (total === 0) return null;
  return (
    <span className="absolute -top-1 -right-0.5 flex h-5 min-w-5 items-center justify-center rounded-full bg-problem-strong px-1 text-[0.6875rem] leading-none font-bold text-white ring-2 ring-stone">
      <span aria-hidden>{total > 99 ? "99+" : total}</span>
      <span className="sr-only">処理するもの {total} 件</span>
    </span>
  );
}
