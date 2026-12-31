import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { AccidentsScreen as SampleAccidentsScreen } from "@/fake/screens/accidents/accidents-screen";
import { AccidentsScreen } from "@/features/accidents/accidents-screen";

export const metadata: Metadata = { title: "交通事故" };

/** S40 交通事故の一覧 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleAccidentsScreen />}>
        <AccidentsScreen />
      </Connected>
    </Suspense>
  );
}
