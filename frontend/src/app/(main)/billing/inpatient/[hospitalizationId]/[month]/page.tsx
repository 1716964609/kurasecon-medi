import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { CalendarScreen as SampleCalendarScreen } from "@/fake/screens/inpatient-billing/calendar-screen";
import { CalendarScreen } from "@/features/inpatient-billing/calendar-screen";

export const metadata: Metadata = { title: "コストカレンダー" };

/** S20 コストカレンダー */
export default function Page({ params }: PageProps<"/billing/inpatient/[hospitalizationId]/[month]">) {
  return (
    <Suspense>
      <Connected sample={<SampleCalendarScreen params={params} />}>
        <CalendarScreen params={params} />
      </Connected>
    </Suspense>
  );
}
