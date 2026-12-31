import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { PatientBillingScreen as SamplePatientBillingScreen } from "@/fake/screens/billing/patient-billing-screen";
import { PatientBillingScreen } from "@/features/billing/patient-billing-screen";

export const metadata: Metadata = { title: "患者の会計" };

/** S10 患者の会計 */
export default function Page({ params }: PageProps<"/patients/[patientId]/billing">) {
  return (
    <Suspense>
      <Connected sample={<SamplePatientBillingScreen params={params} />}>
        <PatientBillingScreen params={params} />
      </Connected>
    </Suspense>
  );
}
