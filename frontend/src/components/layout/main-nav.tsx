"use client";

import {
  BedDoubleIcon,
  CalculatorIcon,
  ClipboardCheckIcon,
  ClipboardListIcon,
  HospitalIcon,
  ReceiptTextIcon,
  SearchIcon,
  SlidersHorizontalIcon,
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

/** 仕事の場所。患者を探すのは場所ではないので、一番上に分けて置く */
const WORK_ITEMS = {
  reception: { label: "外来", icon: HospitalIcon, href: "/reception", prefixes: ["/reception", "/sessions"] },
  wards: { label: "病棟", icon: BedDoubleIcon, href: "/wards", prefixes: ["/wards"] },
  orders: { label: "オーダー", icon: ClipboardListIcon, href: "/requests", prefixes: ["/requests"] },
} satisfies Record<string, NavItem>;

/** 医事課が使うもの */
const OFFICE_ITEMS: NavItem[] = [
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

type Slots = Record<"find" | "work" | "office" | "guide" | "account", React.ReactNode>;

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

function NavBar({ pathname, find, work, office, guide, account }: { pathname: string } & Slots) {
  return (
    <nav
      aria-label="主メニュー"
      className="z-30 flex w-18 flex-none flex-col items-center gap-3.5 overflow-y-auto bg-stone py-5 shadow-stone"
    >
      <Image src="/logo-small.svg" alt={PRODUCT_NAME} width={48} height={48} loading="eager" unoptimized />
      {find}
      {work}
      {office}
      <div className="mt-auto flex flex-col items-center gap-2.5">
        {guide}
        <NavLink item={SETTINGS} pathname={pathname} />
        {account}
      </div>
    </nav>
  );
}

/** 仕事の場所。links は、職種に合わせた開き方 */
export function WorkLinks({
  links,
  orderCount,
}: {
  links?: Record<keyof typeof WORK_ITEMS, string>;
  /** 「オーダー」の右上に出す件数 */
  orderCount?: React.ReactNode;
}) {
  const pathname = usePathname();
  return (Object.keys(WORK_ITEMS) as (keyof typeof WORK_ITEMS)[]).map((key) => (
    <NavLink
      key={key}
      item={{ ...WORK_ITEMS[key], href: links?.[key] ?? WORK_ITEMS[key].href }}
      pathname={pathname}
      badge={key === "orders" && orderCount}
    />
  ));
}

const FIND_CLASS =
  "group mb-2 flex w-18 flex-none flex-col items-center gap-1 text-xs text-stone-foreground outline-none hover:text-white";

/** 虫めがね。仕事の場所と見分けられるように、形を変える */
function FindFace() {
  return (
    <>
      <span className="flex size-10 items-center justify-center rounded-full border border-stone-foreground/60 transition-colors group-hover:border-white group-hover:bg-white/12 group-focus-visible:ring-2 group-focus-visible:ring-ring">
        <SearchIcon className="size-5" strokeWidth={2} aria-hidden />
      </span>
      患者を探す
    </>
  );
}

export function FindButton({ onClick }: { onClick: () => void }) {
  return (
    <button type="button" className={FIND_CLASS} onClick={onClick}>
      <FindFace />
    </button>
  );
}

/** バックエンドにつながないときは、患者一覧で探す */
export function PatientListLink() {
  return (
    <Link href="/patients" className={FIND_CLASS}>
      <FindFace />
    </Link>
  );
}

/** ほかの職種には、今いる画面のものだけを出す。URL やリンクからは、だれでも開ける */
export function OfficeLinks({ isOffice }: { isOffice: boolean }) {
  const pathname = usePathname();
  return OFFICE_ITEMS.filter((item) => isOffice || isIn(item, pathname)).map((item) => (
    <NavLink key={item.label} item={item} pathname={pathname} />
  ));
}

const isIn = ({ prefixes }: NavItem, pathname: string) => prefixes.some((prefix) => pathname.startsWith(prefix));

function NavLink({ item, pathname, badge }: { item: NavItem; pathname: string; badge?: React.ReactNode }) {
  const active = isIn(item, pathname);
  const Icon = item.icon;
  const content = (
    <>
      <span
        className={cn(
          "relative flex h-8 w-13 items-center justify-center rounded-full transition-colors",
          active ? "bg-background text-primary" : "group-hover:bg-white/12",
        )}
      >
        <Icon className="size-5.5" strokeWidth={1.8} aria-hidden />
        {badge}
      </span>
      {item.label}
    </>
  );
  const className = cn(
    "group flex w-18 flex-col items-center gap-0.5 text-xs text-stone-foreground outline-none hover:text-white focus-visible:underline",
    active && "font-bold text-white",
  );

  return (
    <Link href={item.href} className={className} aria-current={active ? "page" : undefined}>
      {content}
    </Link>
  );
}
