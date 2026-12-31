import { cn } from "@/lib/utils";

/** 右の操作欄の、白いまとまり。近い操作を同じまとまりに入れる。 */
export function ActionGroup({ hidden, children }: { hidden?: boolean; children: React.ReactNode }) {
  if (hidden) return null;
  return <div className="flex-none divide-y divide-border overflow-hidden rounded-lg bg-background">{children}</div>;
}

/** 操作 1 つ。shortcut を渡すと、右端にキーを出す。 */
export function ActionItem({
  className,
  shortcut,
  children,
  ...props
}: React.ComponentProps<"button"> & { shortcut?: string }) {
  return (
    <button
      type="button"
      className={cn(
        "flex min-h-9 w-full items-center justify-between gap-2 px-3.5 py-1.5 text-left outline-none hover:bg-secondary focus-visible:bg-secondary disabled:pointer-events-none disabled:text-muted-foreground/70",
        className,
      )}
      aria-keyshortcuts={shortcut}
      {...props}
    >
      {children}
      {shortcut && <kbd className="font-sans text-xs text-muted-foreground">{shortcut}</kbd>}
    </button>
  );
}
