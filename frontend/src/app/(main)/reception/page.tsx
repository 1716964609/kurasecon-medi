import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { SampleReceptionScreen } from "@/fake/screens/reception/reception-screen";
import { ReceptionScreen } from "@/features/reception/reception-screen";

export const metadata: Metadata = { title: "外来受付" };

/** S03 外来受付 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleReceptionScreen />}>
        <ReceptionScreen />
      </Connected>
    </Suspense>
  );
}
