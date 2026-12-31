import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { HintsScreen as SampleHintsScreen } from "@/fake/screens/claims/hints-screen";
import { HintsScreen } from "@/features/hints/hints-screen";

export const metadata: Metadata = { title: "算定ナビ" };

/** S44 算定ナビ */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleHintsScreen />}>
        <HintsScreen />
      </Connected>
    </Suspense>
  );
}
