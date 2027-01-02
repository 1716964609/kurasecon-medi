import type { Metadata } from "next";
import { Suspense } from "react";
import { PatientScreen } from "@/features/phone/patient-screen";

// 患者の名前は、題名にも URL にも入れない（NFR-030）
export const metadata: Metadata = { title: "患者" };

export default function Page({ params }: PageProps<"/m/patients/[patientId]">) {
  return (
    <Suspense>
      <PatientScreen params={params} />
    </Suspense>
  );
}
