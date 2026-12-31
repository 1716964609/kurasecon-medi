import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { FacilityScreen as SampleFacilityScreen } from "@/fake/screens/settings/facility-screen";
import { FacilityScreen } from "@/features/settings/facility-screen";

export const metadata: Metadata = { title: "施設" };

/** S28 施設 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleFacilityScreen />}>
        <FacilityScreen />
      </Connected>
    </Suspense>
  );
}
