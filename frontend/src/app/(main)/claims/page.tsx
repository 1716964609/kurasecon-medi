import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { ClaimsScreen as SampleClaimsScreen } from "@/fake/screens/claims/claims-screen";
import { ClaimsScreen } from "@/features/claims/claims-screen";

export const metadata: Metadata = { title: "レセプト一覧" };

/** S22 レセプト一覧 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleClaimsScreen />}>
        <ClaimsScreen />
      </Connected>
    </Suspense>
  );
}
