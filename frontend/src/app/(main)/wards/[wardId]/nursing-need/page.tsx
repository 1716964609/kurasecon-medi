import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { NursingNeedScreen as SampleNursingNeedScreen } from "@/fake/screens/wards/nursing-need-screen";
import { NursingNeedScreen } from "@/features/wards/nursing-need-screen";

export const metadata: Metadata = { title: "看護必要度" };

/** S16 看護必要度 */
export default function Page({ params }: PageProps<"/wards/[wardId]/nursing-need">) {
  return (
    <Suspense>
      <Connected sample={<SampleNursingNeedScreen params={params} />}>
        <NursingNeedScreen params={params} />
      </Connected>
    </Suspense>
  );
}
