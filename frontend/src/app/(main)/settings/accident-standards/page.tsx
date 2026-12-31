import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { AccidentStandardsScreen as SampleAccidentStandardsScreen } from "@/fake/screens/settings/accident-standards-screen";
import { AccidentStandardsScreen } from "@/features/settings/accident-standards-screen";

export const metadata: Metadata = { title: "労災と自賠責の基準" };

/** S43 労災と自賠責の基準 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleAccidentStandardsScreen />}>
        <AccidentStandardsScreen />
      </Connected>
    </Suspense>
  );
}
