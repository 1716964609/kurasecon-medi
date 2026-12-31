import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { NoticesScreen as SampleNoticesScreen } from "@/fake/screens/claims/notices-screen";
import { NoticesScreen } from "@/features/claims/notices-screen";

export const metadata: Metadata = { title: "審査の通知" };

/** S25 審査支払機関の通知 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleNoticesScreen />}>
        <NoticesScreen />
      </Connected>
    </Suspense>
  );
}
