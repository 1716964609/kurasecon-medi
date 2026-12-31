import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { HospitalMastersScreen as SampleHospitalMastersScreen } from "@/fake/screens/settings/tabs-screens";
import { HospitalMastersScreen } from "@/features/settings/hospital-masters-screen";

export const metadata: Metadata = { title: "院内マスター" };

/** S33 院内マスター */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleHospitalMastersScreen />}>
        <HospitalMastersScreen />
      </Connected>
    </Suspense>
  );
}
