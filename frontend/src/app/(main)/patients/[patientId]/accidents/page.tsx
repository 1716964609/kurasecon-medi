import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { PatientAccidentsScreen as SamplePatientAccidentsScreen } from "@/fake/screens/accidents/patient-accidents-screen";
import { PatientAccidentsScreen } from "@/features/accidents/patient-accidents-screen";

export const metadata: Metadata = { title: "患者の交通事故" };

/** S41 患者の交通事故 */
export default function Page({ params }: PageProps<"/patients/[patientId]/accidents">) {
  return (
    <Suspense>
      <Connected sample={<SamplePatientAccidentsScreen params={params} />}>
        <PatientAccidentsScreen params={params} />
      </Connected>
    </Suspense>
  );
}
