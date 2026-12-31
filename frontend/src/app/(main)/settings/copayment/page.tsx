import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { CopaymentScreen as SampleCopaymentScreen } from "@/fake/screens/settings/tabs-screens";
import { CopaymentScreen } from "@/features/settings/copayment-screen";

export const metadata: Metadata = { title: "自己負担と公費" };

/** S32 自己負担と公費 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleCopaymentScreen />}>
        <CopaymentScreen />
      </Connected>
    </Suspense>
  );
}
