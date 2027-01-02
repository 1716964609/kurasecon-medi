import { createElement } from "react";
import { ChevronRightIcon, type LucideIcon } from "lucide-react";
import { cn } from "@/lib/utils";
import { actionIcon } from "./action-icons";

/** 右の操作欄の、白いまとまり。近い操作を同じまとまりに入れる。 */
export function ActionGroup({ hidden, children }: { hidden?: boolean; children: React.ReactNode }) {
  if (hidden) return null;
  return (
    <div className="flex-none divide-y divide-border overflow-hidden rounded-xl bg-background shadow-raised">
      {children}
    </div>
  );
}

/**
 * 操作 1 つ。絵は言葉から決まる（action-icons.ts）。shortcut を渡すと、右端にキーを出す。
 * 「～を開く」と opensScreen は別の画面に移るので、右端に矢印を出す
 */
export function ActionItem({
  className,
  icon,
  shortcut,
  opensScreen,
  children,
  ...props
}: React.ComponentProps<"button"> & { icon?: LucideIcon; shortcut?: string; opensScreen?: boolean }) {
  const shown = icon ?? actionIcon(children);
  const leaves = opensScreen || (typeof children === "string" && children.endsWith("を開く"));
  return (
    <button
      type="button"
      className={cn(
        "flex min-h-10 w-full items-center gap-2.5 px-3.5 py-1.5 text-left outline-none transition-colors hover:bg-secondary focus-visible:bg-secondary active:bg-row-selected aria-pressed:bg-row-selected aria-pressed:font-bold disabled:text-muted-foreground/70 disabled:hover:bg-transparent",
        className,
      )}
      aria-keyshortcuts={shortcut}
      {...props}
    >
      {shown &&
        createElement(shown, {
          className: "size-4.5 flex-none stroke-[1.7] text-primary in-disabled:text-current",
          "aria-hidden": true,
        })}
      <span className="min-w-0 flex-1">{children}</span>
      {shortcut && <kbd className="font-sans text-xs text-muted-foreground">{shortcut}</kbd>}
      {leaves && <ChevronRightIcon className="size-4 flex-none text-muted-foreground" aria-hidden />}
    </button>
  );
}
