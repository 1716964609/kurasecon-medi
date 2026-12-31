import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { SimulatorsScreen as SampleSimulatorsScreen } from "@/fake/screens/simulators/simulators-screen";
import { SimulatorsScreen } from "@/features/simulators/simulators-screen";

export const metadata: Metadata = { title: "シミュレーター" };

/** S38 シミュレーター */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleSimulatorsScreen />}>
        <SimulatorsScreen />
      </Connected>
    </Suspense>
  );
}
