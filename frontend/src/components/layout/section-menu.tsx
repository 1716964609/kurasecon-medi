"use client";

import Link from "next/link";
import { cn } from "@/lib/utils";

/** 同じ主メニューの中で、画面を切り替える。例：会計の「入院計算」と「請求書と領収」 */
export function SectionMenu({ items, current }: { items: { label: string; href: string }[]; current: string }) {
  return (
    <nav aria-label="画面の切り替え" className="flex flex-col gap-0.5 not-last:mb-3 not-last:border-b not-last:pb-3">
      {items.map((item) => (
        <Link
          key={item.href}
          href={item.href}
          aria-current={item.label === current ? "page" : undefined}
          className={cn(
            "rounded-lg px-3.5 py-2 outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
            item.label === current && "bg-accent font-bold text-accent-foreground hover:bg-accent",
          )}
        >
          {item.label}
        </Link>
      ))}
    </nav>
  );
}
