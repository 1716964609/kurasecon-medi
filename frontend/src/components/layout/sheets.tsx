"use client";

import { XIcon } from "lucide-react";
import { useEffect, useState } from "react";
import { cn } from "@/lib/utils";

/** これより長く右に払ったら、右の紙をしまう */
const SWIPE = 70;

/** 最後に出した左の紙。同じメニューの中で画面を替えたときは、動かさない */
let lastSheet: string | undefined;

/** 左の紙。主メニューの重しの下から引き出す */
export function LeftSheet({ name, label, children }: { name: string; label: string; children: React.ReactNode }) {
  const [isNew] = useState(() => lastSheet !== name);
  useEffect(() => {
    lastSheet = name;
  }, [name]);
  return (
    <aside
      aria-label={label}
      className={cn(
        "z-20 flex w-53 flex-none flex-col gap-1 overflow-y-auto rounded-r-2xl paper bg-sidebar px-4 py-6 shadow-sheet-left",
        isNew && "animate-in duration-250 ease-out slide-in-from-left-full motion-reduce:animate-none",
      )}
    >
      {children}
    </aside>
  );
}

/**
 * 右の紙。選んだものの操作や、この画面でできることを置く。左の紙と同じ高さに重ねる。
 * 何も選んでいない間（EmptyPanel）は、紙を出さずに案内だけを机に置く
 */
export function RightSheet({
  label,
  className,
  onClose,
  children,
}: {
  label?: string;
  className?: string;
  /** 渡すと、しまうボタンを出す。指で右に払ってもしまえる */
  onClose?: () => void;
  children: React.ReactNode;
}) {
  const [touch, setTouch] = useState<{ x: number; y: number } | null>(null);
  return (
    <aside
      aria-label={label}
      className={cn(
        "relative z-20 flex flex-none flex-col gap-2.5 scroll-sheet rounded-l-2xl [--sheet-bottom:1.5rem] paper bg-panel px-4 py-6 shadow-sheet-right",
        "has-data-empty-panel:bg-transparent has-data-empty-panel:shadow-none",
        className,
      )}
      onTouchStart={(event) => setTouch({ x: event.touches[0].clientX, y: event.touches[0].clientY })}
      onTouchEnd={(event) => {
        const { clientX, clientY } = event.changedTouches[0];
        if (touch && clientX - touch.x > SWIPE && Math.abs(clientY - touch.y) < SWIPE / 2) onClose?.();
        setTouch(null);
      }}
    >
      {onClose && (
        <button
          type="button"
          aria-label="しまう"
          title="しまう"
          className="absolute top-3 right-3 z-10 flex size-8 items-center justify-center rounded-full text-muted-foreground outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
          onClick={onClose}
        >
          <XIcon className="size-4" aria-hidden />
        </button>
      )}
      {children}
    </aside>
  );
}
