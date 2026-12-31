import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { RequestsScreen as SampleRequestsScreen } from "@/fake/screens/requests/requests-screen";
import { RequestsScreen } from "@/features/requests/requests-screen";

export const metadata: Metadata = { title: "依頼" };

/** S17 依頼 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleRequestsScreen />}>
        <RequestsScreen />
      </Connected>
    </Suspense>
  );
}
