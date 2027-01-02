"use client";

import { CheckIcon, ChevronLeftIcon } from "lucide-react";
import { useRouter } from "next/navigation";
import { useFlash } from "./flash";

/** スマートフォンの一つの画面。上に題名、下に主なボタンを固定し、間だけが動く */
export function PhonePage({
  title,
  back,
  onBack,
  action,
  below,
  footer,
  children,
}: {
  title: React.ReactNode;
  /** 渡すと、左上に「戻る」を出す。前の画面がないときは、ここへ移る */
  back?: string;
  /** 同じ画面の中で、開いたものを閉じるとき */
  onBack?: () => void;
  /** 題名の右に置く、小さなボタン */
  action?: React.ReactNode;
  /** 題名の下に続けて出すもの */
  below?: React.ReactNode;
  /** 親指の届くところに置く、主なボタン */
  footer?: React.ReactNode;
  children: React.ReactNode;
}) {
  const router = useRouter();
  const flash = useFlash();
  return (
    <>
      <header className="flex-none bg-stone pt-[env(safe-area-inset-top)] text-white">
        <div className="flex min-h-14 items-center gap-1 px-4">
          {(back || onBack) && (
            <button
              type="button"
              aria-label="戻る"
              className="-ml-3 flex size-11 flex-none items-center justify-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-white"
              onClick={onBack ?? (() => (window.history.length > 1 ? router.back() : router.replace(back!)))}
            >
              <ChevronLeftIcon className="size-6" aria-hidden />
            </button>
          )}
          <div className="min-w-0 flex-1 font-heading text-xl font-semibold">{title}</div>
          {action}
        </div>
        {below}
      </header>
      <main className="desk scroll-sheet flex min-h-0 flex-1 flex-col overscroll-contain px-4 py-4 [--sheet-bottom:1rem]">
        {flash && (
          <p
            role="status"
            className="mb-3 flex items-center gap-2 rounded-lg bg-done-soft px-3.5 py-2.5 font-bold text-done"
          >
            <CheckIcon className="size-4.5 flex-none" aria-hidden />
            {flash}
          </p>
        )}
        <div className="flex flex-col gap-3">{children}</div>
      </main>
      {footer && (
        <div className="relative z-1 flex flex-none gap-2.5 bg-background px-4 py-3 shadow-[var(--shadow-from-top)]">
          {footer}
        </div>
      )}
    </>
  );
}

/** 題名の右の、丸いボタンの形 */
export const ROUND_BUTTON =
  "flex size-11 flex-none items-center justify-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-white [&_svg]:size-5.5";

/** 机の上の白い紙 */
export function Card({ label, children }: { label?: string; children: React.ReactNode }) {
  return (
    <section aria-label={label} className="paper flex flex-col rounded-xl px-4 py-3 shadow-raised">
      {label && <h2 className="mb-1 text-xs text-muted-foreground">{label}</h2>}
      {children}
    </section>
  );
}

export function EmptyCard({ children }: { children: React.ReactNode }) {
  return <p className="rounded-xl bg-background px-4 py-10 text-center text-muted-foreground">{children}</p>;
}
