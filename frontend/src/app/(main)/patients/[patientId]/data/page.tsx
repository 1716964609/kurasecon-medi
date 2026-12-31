import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { DataScreen as SampleDataScreen } from "@/fake/screens/measurements/data-screen";
import { DataScreen } from "@/features/measurements/data-screen";

export const metadata: Metadata = { title: "データ" };

/** S07 データ */
export default function Page({ params }: PageProps<"/patients/[patientId]/data">) {
  return (
    <Suspense>
      <Connected sample={<SampleDataScreen params={params} />}>
        <DataScreen params={params} />
      </Connected>
    </Suspense>
  );
}
