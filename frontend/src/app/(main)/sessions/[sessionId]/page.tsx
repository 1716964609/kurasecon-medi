import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { ConsultationScreen as SampleConsultationScreen } from "@/fake/screens/consultation/consultation-screen";
import { ConsultationScreen } from "@/features/consultation/consultation-screen";

// 患者の氏名はブラウザの履歴に残るので、題名に入れない（NFR-021）
export const metadata: Metadata = { title: "診察" };

/** S04 診察 */
export default function ConsultationPage({ params }: PageProps<"/sessions/[sessionId]">) {
  return (
    <Suspense>
      <Connected sample={<SampleConsultationScreen params={params} />}>
        <ConsultationScreen params={params} />
      </Connected>
    </Suspense>
  );
}
