import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { SamplePatientsScreen } from "@/fake/screens/patient/patients-screen";
import { PatientsScreen } from "@/features/patient/patients-screen";

export const metadata: Metadata = { title: "患者一覧" };

/** S05 患者一覧 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SamplePatientsScreen />}>
        <PatientsScreen />
      </Connected>
    </Suspense>
  );
}
