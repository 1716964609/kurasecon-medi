import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { OutpatientBillingScreen as SampleOutpatientBillingScreen } from "@/fake/screens/billing/outpatient-screen";
import { OutpatientBillingScreen } from "@/features/billing/outpatient-screen";

export const metadata: Metadata = { title: "外来会計" };

/** S18 外来会計 */
export default function OutpatientBillingPage({ params }: PageProps<"/billing/outpatient/[sessionId]">) {
  return (
    <Suspense>
      <Connected sample={<SampleOutpatientBillingScreen params={params} />}>
        <OutpatientBillingScreen params={params} />
      </Connected>
    </Suspense>
  );
}
