"use client";

import {
  BedDoubleIcon,
  CalculatorIcon,
  ClipboardCheckIcon,
  HospitalIcon,
  InboxIcon,
  ReceiptTextIcon,
  SlidersHorizontalIcon,
  UserSearchIcon,
  type LucideIcon,
} from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { Suspense } from "react";
import { PRODUCT_NAME } from "@/lib/product";
import { cn } from "@/lib/utils";

type NavItem = {
  label: string;
  icon: LucideIcon;
  /** メニューを押したときに開く画面 */
  href: string;
  /** このメニューに属する URL の先頭 */
  prefixes: string[];
};

const ITEMS: NavItem[] = [
  { label: "患者", icon: UserSearchIcon, href: "/patients", prefixes: ["/patients"] },
  { label: "外来", icon: HospitalIcon, href: "/reception", prefixes: ["/reception", "/sessions"] },
  { label: "病棟", icon: BedDoubleIcon, href: "/wards", prefixes: ["/wards"] },
  { label: "依頼", icon: InboxIcon, href: "/requests", prefixes: ["/requests"] },
  { label: "会計", icon: CalculatorIcon, href: "/billing/inpatient", prefixes: ["/billing"] },
  { label: "レセプト", icon: ReceiptTextIcon, href: "/claims", prefixes: ["/claims"] },
  { label: "施設基準", icon: ClipboardCheckIcon, href: "/facility-standards", prefixes: ["/facility-standards"] },
];

const SETTINGS: NavItem = {
  label: "設定",
  icon: SlidersHorizontalIcon,
  href: "/settings/facility",
  prefixes: ["/settings", "/simulators"],
};

type Slots = { guide: React.ReactNode; account: React.ReactNode };

export function MainNav(slots: Slots) {
  // 番号を含む URL では、今の画面がどれかは開くまで決まらない。それまでは、どれも選んでいない形で出す。
  return (
    <Suspense fallback={<NavBar pathname="" {...slots} />}>
      <CurrentNavBar {...slots} />
    </Suspense>
  );
}

function CurrentNavBar(slots: Slots) {
  return <NavBar pathname={usePathname()} {...slots} />;
}

function NavBar({ pathname, guide, account }: { pathname: string } & Slots) {
  return (
    <nav
      aria-label="主メニュー"
      className="flex w-18 flex-none flex-col items-center gap-3.5 overflow-y-auto bg-sidebar py-5"
    >
      <Image
        src="/logo-small.svg"
        alt={PRODUCT_NAME}
        width={48}
        height={48}
        className="mb-3"
        loading="eager"
        unoptimized
      />
      {ITEMS.map((item) => (
        <NavLink key={item.label} item={item} pathname={pathname} />
      ))}
      <div className="mt-auto flex flex-col items-center gap-2.5">
        {guide}
        <NavLink item={SETTINGS} pathname={pathname} />
        {account}
      </div>
    </nav>
  );
}

function NavLink({ item, pathname }: { item: NavItem; pathname: string }) {
  const active = item.prefixes.some((prefix) => pathname.startsWith(prefix));
  const Icon = item.icon;
  const content = (
    <>
      <span
        className={cn(
          "flex h-8 w-13 items-center justify-center rounded-full transition-colors",
          active ? "bg-sidebar-accent" : "group-hover:bg-secondary",
        )}
      >
        <Icon className="size-5.5" strokeWidth={1.8} aria-hidden />
      </span>
      {item.label}
    </>
  );
  const className = cn(
    "group flex w-18 flex-col items-center gap-0.5 text-xs text-sidebar-foreground outline-none focus-visible:underline",
    active && "font-bold text-sidebar-accent-foreground",
  );

  return (
    <Link href={item.href} className={className} aria-current={active ? "page" : undefined}>
      {content}
    </Link>
  );
}
