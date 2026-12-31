import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { WardScreen as SampleWardScreen } from "@/fake/screens/wards/ward-screen";
import { WardScreen } from "@/features/wards/ward-screen";

export const metadata: Metadata = { title: "病棟" };

/** S13 病棟 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleWardScreen />}>
        <WardScreen />
      </Connected>
    </Suspense>
  );
}
