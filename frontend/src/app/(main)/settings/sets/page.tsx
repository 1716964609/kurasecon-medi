import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { SetsScreen as SampleSetsScreen } from "@/fake/screens/settings/sets-screen";
import { SetsScreen } from "@/features/settings/sets-screen";

export const metadata: Metadata = { title: "セットとテンプレート" };

/** S35 セットとテンプレート */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleSetsScreen />}>
        <SetsScreen />
      </Connected>
    </Suspense>
  );
}
