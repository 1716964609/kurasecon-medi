import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { RecordsScreen as SampleRecordsScreen } from "@/fake/screens/records/records-screen";
import { RecordsScreen } from "@/features/records/records-screen";

export const metadata: Metadata = { title: "記録" };

/** S06 記録 */
export default function Page({ params }: PageProps<"/patients/[patientId]/records">) {
  return (
    <Suspense>
      <Connected sample={<SampleRecordsScreen params={params} />}>
        <RecordsScreen params={params} />
      </Connected>
    </Suspense>
  );
}
