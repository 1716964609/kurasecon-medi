import type { Viewport } from "next";
import { Suspense } from "react";
import { Account } from "@/components/layout/account";
import { StaffGuide } from "@/components/layout/staff-guide";
import { MainNav, WorkLinks } from "@/components/layout/main-nav";
import { OfficeMenu } from "@/components/layout/office-menu";
import { FindPatient, WorkMenu } from "@/components/layout/work-menu";

/**
 * 主メニューと一覧と操作欄が並ぶ、いちばん狭い幅（下の min-w と同じ）。スマートフォンと縦のタブレットでは、
 * 全体を縮めて、横にはみ出さずに出す。パソコンは、この値を使わない
 */
export const viewport: Viewport = { width: 1080, initialScale: undefined };

/** ログイン後のすべての画面。左端に主メニューを置く（screens.md の 2）。 */
export default function MainLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex h-dvh min-w-[67.5rem] bg-desk">
      <MainNav
        find={
          <Suspense fallback={<div className="mb-2 h-15 flex-none" />}>
            <FindPatient />
          </Suspense>
        }
        work={
          <Suspense
            fallback={
              <Suspense>
                <WorkLinks />
              </Suspense>
            }
          >
            <WorkMenu />
          </Suspense>
        }
        office={
          <Suspense>
            <OfficeMenu />
          </Suspense>
        }
        guide={
          <Suspense fallback={<div className="h-12" />}>
            <StaffGuide />
          </Suspense>
        }
        account={
          <Suspense fallback={<div className="h-13" />}>
            <Account />
          </Suspense>
        }
      />
      {children}
    </div>
  );
}
