import { Suspense } from "react";
import { Account } from "@/components/layout/account";
import { MainNav } from "@/components/layout/main-nav";

/** ログイン後のすべての画面。左端に主メニューを置く（screens.md の 2）。 */
export default function MainLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex h-dvh min-w-7xl">
      <MainNav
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
