"use client";

import { createContext, use, useState } from "react";
import { cn } from "@/lib/utils";

/** 骨組みが用意した、入力の紙を出す場所 */
const Host = createContext<HTMLElement | null>(null);
/** この中で開いた窓を、重ねずに紙として出す場所。ui/dialog.tsx が読む */
export const PaneTarget = createContext<HTMLElement | null>(null);

/**
 * 横に並べて出す、入力の紙。カルテを隠さずに、見ながら入力できるようにする。
 * render に渡した slot を、右の操作の紙のすぐ左に置く。紙が開いている間は、囲みに group/pane の印が付く
 */
export function PaneHost({
  className,
  children,
}: {
  className?: string;
  children: (slot: React.ReactNode) => React.ReactNode;
}) {
  const [element, setElement] = useState<HTMLElement | null>(null);
  /** 最後に押した高さ。紙は、そこから伸びて出てくる */
  const [origin, setOrigin] = useState("50%");
  const slot = (
    <div
      ref={setElement}
      data-pane-slot
      className={cn(
        "relative z-15 flex min-w-0 flex-[0_1_0px] overflow-hidden transition-[flex-grow,min-width] duration-250 ease-out motion-reduce:transition-none",
        "not-empty:min-w-110 not-empty:flex-[1.15_1_0px] not-empty:rounded-l-2xl not-empty:bg-popover not-empty:shadow-sheet-right",
      )}
    />
  );
  return (
    <div
      className={cn("group/pane", className)}
      style={{ "--pane-origin": origin } as React.CSSProperties}
      onClickCapture={({ clientY, currentTarget }) => {
        // キーで押したときは 0 になる
        if (clientY > 0) setOrigin(`${clientY - currentTarget.getBoundingClientRect().top}px`);
      }}
    >
      <Host value={element}>{children(slot)}</Host>
    </div>
  );
}

/** この中の窓を、重ねる表示ではなく、横の紙として出す。用意のない画面では、いつもどおり重ねる */
export function InPane({ children }: { children: React.ReactNode }) {
  return <PaneTarget value={use(Host)}>{children}</PaneTarget>;
}
