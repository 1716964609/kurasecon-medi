import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { SchedulesScreen as SampleSchedulesScreen } from "@/fake/screens/settings/schedules-screen";
import { SchedulesScreen } from "@/features/settings/schedules-screen";

export const metadata: Metadata = { title: "定期処方の締切" };

/** S36 定期処方の締切 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleSchedulesScreen />}>
        <SchedulesScreen />
      </Connected>
    </Suspense>
  );
}
