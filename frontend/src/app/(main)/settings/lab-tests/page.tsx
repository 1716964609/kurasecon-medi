import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { LabTestsScreen as SampleLabTestsScreen } from "@/fake/screens/settings/tabs-screens";
import { LabTestsScreen } from "@/features/settings/lab-tests-screen";

export const metadata: Metadata = { title: "検査項目" };

/** S34 検査項目 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleLabTestsScreen />}>
        <LabTestsScreen />
      </Connected>
    </Suspense>
  );
}
