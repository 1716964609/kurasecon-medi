import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { StandardsScreen as SampleStandardsScreen } from "@/fake/screens/facility-standards/standards-screen";
import { StandardsScreen } from "@/features/facility-standards/standards-screen";

export const metadata: Metadata = { title: "施設基準" };

/** S26 施設基準 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleStandardsScreen />}>
        <StandardsScreen />
      </Connected>
    </Suspense>
  );
}
