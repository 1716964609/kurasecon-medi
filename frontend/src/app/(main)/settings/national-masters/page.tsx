import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { NationalMastersScreen as SampleNationalMastersScreen } from "@/fake/screens/settings/national-screen";
import { NationalMastersScreen } from "@/features/settings/national-screen";

export const metadata: Metadata = { title: "国のマスター" };

/** S30 国のマスター */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleNationalMastersScreen />}>
        <NationalMastersScreen />
      </Connected>
    </Suspense>
  );
}
