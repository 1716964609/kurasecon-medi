"use client";

import { Menu as MenuPrimitive } from "@base-ui/react/menu";
import { EllipsisIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export type MenuAction = { label: string; disabled?: boolean; isQuiet?: boolean; onSelect: () => void };

/** ふだんは使わない操作を、「…」の中にしまう */
export function MoreMenu({ label, actions }: { label: string; actions: MenuAction[] }) {
  if (actions.length === 0) return null;
  return (
    <MenuPrimitive.Root>
      <MenuPrimitive.Trigger render={<Button variant="ghost" size="icon-xs" aria-label={label} title="ほかの操作" />}>
        <EllipsisIcon className="size-4!" aria-hidden />
      </MenuPrimitive.Trigger>
      <MenuPrimitive.Portal>
        <MenuPrimitive.Positioner side="bottom" align="end" sideOffset={4} className="z-50">
          <MenuPrimitive.Popup className="min-w-36 origin-(--transform-origin) rounded-lg bg-popover py-1 text-sm shadow-xl ring-1 ring-foreground/10 outline-none data-open:animate-in data-open:fade-in-0 data-open:zoom-in-95">
            {actions.map(({ label, disabled, isQuiet, onSelect }) => (
              <MenuPrimitive.Item
                key={label}
                disabled={disabled}
                onClick={onSelect}
                className={cn(
                  "cursor-default px-3.5 py-2 outline-none data-disabled:opacity-45 data-highlighted:bg-secondary",
                  isQuiet && "text-problem",
                )}
              >
                {label}
              </MenuPrimitive.Item>
            ))}
          </MenuPrimitive.Popup>
        </MenuPrimitive.Positioner>
      </MenuPrimitive.Portal>
    </MenuPrimitive.Root>
  );
}
