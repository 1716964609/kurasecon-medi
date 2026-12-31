import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { VitalsScreen as SampleVitalsScreen } from "@/fake/screens/wards/vitals-screen";
import { VitalsScreen } from "@/features/wards/vitals-screen";

export const metadata: Metadata = { title: "バイタルの一括入力" };

/** S14 バイタルの一括入力 */
export default function Page({ params }: PageProps<"/wards/[wardId]/vitals">) {
  return (
    <Suspense>
      <Connected sample={<SampleVitalsScreen params={params} />}>
        <VitalsScreen params={params} />
      </Connected>
    </Suspense>
  );
}
