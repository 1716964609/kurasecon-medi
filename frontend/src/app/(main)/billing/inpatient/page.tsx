import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { InpatientScreen as SampleInpatientScreen } from "@/fake/screens/inpatient-billing/inpatient-screen";
import { InpatientScreen } from "@/features/inpatient-billing/inpatient-screen";

export const metadata: Metadata = { title: "入院計算" };

/** S19 入院計算 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleInpatientScreen />}>
        <InpatientScreen />
      </Connected>
    </Suspense>
  );
}
