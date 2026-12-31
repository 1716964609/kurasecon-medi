import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { InvoicesScreen as SampleInvoicesScreen } from "@/fake/screens/billing/invoices-screen";
import { InvoicesScreen } from "@/features/billing/invoices-screen";

export const metadata: Metadata = { title: "請求書と領収" };

/** S21 請求書と領収 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleInvoicesScreen />}>
        <InvoicesScreen />
      </Connected>
    </Suspense>
  );
}
