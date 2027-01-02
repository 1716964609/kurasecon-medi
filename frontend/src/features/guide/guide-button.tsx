"use client";

import { BookOpenIcon } from "lucide-react";
import { useState } from "react";
import { createPortal } from "react-dom";
import type { Role } from "@/guide";
import { useShortcuts } from "@/lib/use-shortcuts";
import { cn } from "@/lib/utils";
import { GuideWindow } from "./guide-window";

/**
 * 主メニューの「手引き」。押すと、仕事をしながら読める窓を開く（D40）。
 * 窓は画面を移っても開いたままで、下の画面の操作を止めない。
 */
export function GuideButton({ role }: { role: Role | undefined }) {
  const [isOpen, setIsOpen] = useState(false);
  const toggle = () => setIsOpen((current) => !current);
  useShortcuts({ "?": toggle });

  return (
    <>
      <button
        type="button"
        aria-expanded={isOpen}
        aria-keyshortcuts="?"
        title="手引きを開く（?）"
        onClick={toggle}
        className={cn(
          "group flex w-18 flex-col items-center gap-0.5 text-xs text-stone-foreground outline-none hover:text-white focus-visible:underline",
          isOpen && "font-bold text-white",
        )}
      >
        <span
          className={cn(
            "flex h-8 w-13 items-center justify-center rounded-full transition-colors",
            isOpen ? "bg-background text-primary" : "group-hover:bg-white/12",
          )}
        >
          <BookOpenIcon className="size-5.5" strokeWidth={1.8} aria-hidden />
        </span>
        手引き
      </button>
      {isOpen && createPortal(<GuideWindow ownRole={role} onClose={() => setIsOpen(false)} />, document.body)}
    </>
  );
}
