import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { DiseasesScreen as SampleDiseasesScreen } from "@/fake/screens/diseases/diseases-screen";
import { DiseasesScreen } from "@/features/diseases/diseases-screen";

export const metadata: Metadata = { title: "疾患" };

/** S08 疾患 */
export default function Page({ params }: PageProps<"/patients/[patientId]/diseases">) {
  return (
    <Suspense>
      <Connected sample={<SampleDiseasesScreen params={params} />}>
        <DiseasesScreen params={params} />
      </Connected>
    </Suspense>
  );
}
