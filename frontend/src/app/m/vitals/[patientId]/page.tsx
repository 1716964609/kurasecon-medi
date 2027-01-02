import type { Metadata } from "next";
import { Suspense } from "react";
import { VitalEntryScreen } from "@/features/phone/vital-entry-screen";

// 患者の名前は、題名にも URL にも入れない（NFR-030）
export const metadata: Metadata = { title: "検温" };

export default function Page({ params }: PageProps<"/m/vitals/[patientId]">) {
  return (
    <Suspense>
      <VitalEntryScreen params={params} />
    </Suspense>
  );
}
