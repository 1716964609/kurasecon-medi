import Link from "next/link";
import { cn } from "@/lib/utils";
import { PATIENT_TAB_ICONS } from "./patient-tab-icons";

export type FolderTab = { label: string; href?: string; isCurrent: boolean };

/**
 * カルテのとじ込みの見出し。今の見出しは、下の紙とつながる。
 * 開けないものは薄くし、理由を吹き出しに出す
 */
export function FolderTabs({ tabs, closedReason }: { tabs: FolderTab[]; closedReason: string }) {
  return (
    <nav
      aria-label="患者のタブ"
      className="flex h-(--binder-tabs) w-max items-end gap-0.5 pl-4 whitespace-nowrap @2xl:gap-1"
    >
      {tabs.map(({ label, href, isCurrent }) => {
        const Icon = PATIENT_TAB_ICONS[label];
        const face = (
          <>
            {Icon && <Icon className="hidden size-4 stroke-[1.8] @3xl:block" aria-hidden />}
            {label}
          </>
        );
        const className = cn(
          "flex items-center gap-1.5 rounded-t-xl px-2 text-[0.8125rem] outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset @2xl:px-4.5 @2xl:text-sm",
          isCurrent
            ? "relative z-20 bg-background pt-2 pb-2 font-bold text-foreground shadow-folder [clip-path:inset(-12px_-12px_0_-12px)]"
            : "bg-[#d5c5ec] pt-1.5 pb-1 text-accent-foreground hover:bg-accent hover:pb-2",
        );
        return href || isCurrent ? (
          <Link key={label} href={href ?? ""} className={className} aria-current={isCurrent ? "page" : undefined}>
            {face}
          </Link>
        ) : (
          <span
            key={label}
            className={cn(className, "bg-[#9585b3] text-stone/75 hover:bg-[#9585b3]")}
            title={closedReason}
          >
            {face}
          </span>
        );
      })}
    </nav>
  );
}
