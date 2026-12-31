import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { CalculationRulesScreen as SampleCalculationRulesScreen } from "@/fake/screens/settings/tabs-screens";
import { CalculationRulesScreen } from "@/features/settings/calculation-rules-screen";

export const metadata: Metadata = { title: "算定ルール" };

/** S31 算定ルール */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleCalculationRulesScreen />}>
        <CalculationRulesScreen />
      </Connected>
    </Suspense>
  );
}
