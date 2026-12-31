import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { InsurerClaimsScreen as SampleInsurerClaimsScreen } from "@/fake/screens/accidents/insurer-claims-screen";
import { InsurerClaimsScreen } from "@/features/accidents/insurer-claims-screen";

export const metadata: Metadata = { title: "保険会社への請求" };

/** S42 保険会社への請求 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleInsurerClaimsScreen />}>
        <InsurerClaimsScreen />
      </Connected>
    </Suspense>
  );
}
