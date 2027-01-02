"use client";

import {
  ClipboardCheckIcon,
  ClipboardListIcon,
  DoorOpenIcon,
  HeartPulseIcon,
  ListTodoIcon,
  MenuIcon,
  SyringeIcon,
  UsersIcon,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useWorkCounts } from "@/features/requests/work-counts";
import { isRemaining, useWardInjections } from "@/features/wards/ward-injections";
import { roleOf } from "@/guide";
import { phoneTabs, type PhoneTab } from "@/lib/role-home";
import { useMe } from "@/lib/use-me";
import { useNow } from "@/lib/use-now";
import { cn } from "@/lib/utils";
import { usePhoneWard } from "./phone-ward";

const ICONS: Record<PhoneTab, LucideIcon> = {
  今日: ListTodoIcon,
  検温: HeartPulseIcon,
  注射: SyringeIcon,
  患者: UsersIcon,
  承認: ClipboardCheckIcon,
  オーダー: ClipboardListIcon,
  外来: DoorOpenIcon,
  その他: MenuIcon,
};

/** 画面の一番下の、職種ごとの入り口。赤い数は、自分がまだ処理していないもの */
export function PhoneTabs() {
  const pathname = usePathname();
  const now = useNow();
  const occupation = useMe()?.staff.occupation;
  return (
    <nav
      aria-label="主なメニュー"
      className="flex flex-none border-t bg-background pt-1.5 pb-[max(0.375rem,env(safe-area-inset-bottom))]"
    >
      {occupation !== undefined ? (
        phoneTabs(roleOf(occupation)).map(({ label, href }) => {
          const Icon = ICONS[label];
          const isCurrent = pathname === href || pathname.startsWith(`${href}/`);
          return (
            <Link
              key={label}
              href={href}
              aria-current={isCurrent ? "page" : undefined}
              className={cn(
                "relative flex h-12 flex-1 flex-col items-center justify-center gap-0.5 rounded-lg text-xs text-muted-foreground outline-none focus-visible:ring-2 focus-visible:ring-ring",
                isCurrent && "font-bold text-primary",
              )}
            >
              <Icon className="size-5.5" strokeWidth={isCurrent ? 2.25 : 1.75} aria-hidden />
              {label}
              {now && label === "注射" && <InjectionCount today={now.slice(0, 10)} />}
              {now && (label === "承認" || label === "オーダー") && <OrderCount today={now.slice(0, 10)} />}
            </Link>
          );
        })
      ) : (
        <div className="h-12" />
      )}
    </nav>
  );
}

function InjectionCount({ today }: { today: string }) {
  const { ward } = usePhoneWard(today);
  return <Count value={useWardInjections(ward?.id, today).data?.filter(isRemaining).length} />;
}

function OrderCount({ today }: { today: string }) {
  const { counts } = useWorkCounts(today);
  return <Count value={Object.values(counts).reduce((sum, count) => sum + count, 0)} />;
}

function Count({ value }: { value: number | undefined }) {
  if (!value) return null;
  return (
    <span className="absolute top-0 left-1/2 ml-1.5 flex h-4.5 min-w-4.5 items-center justify-center rounded-full bg-problem-strong px-1 text-[0.6875rem] font-bold text-white">
      {value > 99 ? "99+" : value}
      <span className="sr-only">件</span>
    </span>
  );
}
