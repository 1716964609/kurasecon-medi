import Image from "next/image";
import Link from "next/link";
import { HelpSearch } from "@/features/guide/help-search";
import { PRODUCT_NAME } from "@/lib/product";

/** ヘルプセンターの枠。ログインしなくても読める。患者や医療機関の情報は、何も出さない */
export default function HelpLayout({ children }: LayoutProps<"/help">) {
  return (
    <div className="flex min-h-dvh flex-col bg-sidebar text-[0.9375rem]">
      <header className="sticky top-0 z-10 border-b bg-background">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center gap-4 px-4 sm:gap-8 sm:px-8">
          <Link
            href="/help"
            className="flex items-center gap-2.5 rounded-lg outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            <Image src="/logo-small.svg" alt="" width={36} height={36} loading="eager" unoptimized />
            <span className="font-heading text-lg font-semibold max-sm:sr-only">{PRODUCT_NAME} ヘルプセンター</span>
          </Link>
          <div className="ml-auto w-full max-w-sm">
            <HelpSearch />
          </div>
        </div>
      </header>
      <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8 sm:px-8 sm:py-10">{children}</main>
      <footer className="border-t bg-background">
        <p className="mx-auto w-full max-w-6xl px-4 py-5 sm:px-8 text-xs leading-relaxed text-muted-foreground">
          ここに書いてあるのは、システムの使い方だけです。診療の判断と、院内の決まりは、職場の人に確かめてください。個人が作った検証用のシステムで、患者はすべて架空です。
        </p>
      </footer>
    </div>
  );
}
