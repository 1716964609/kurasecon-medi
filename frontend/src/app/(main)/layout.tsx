import { Suspense } from "react";
import { Account } from "@/components/layout/account";
import { StaffGuide } from "@/components/layout/staff-guide";
import { MainNav } from "@/components/layout/main-nav";
import { OfficeMenu } from "@/components/layout/office-menu";

/** ログイン後のすべての画面。左端に主メニューを置く（screens.md の 2）。 */
export default function MainLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex h-dvh min-w-[67.5rem] bg-desk">
      <MainNav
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
