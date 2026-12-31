import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { RecordItemsScreen as SampleRecordItemsScreen } from "@/fake/screens/settings/tabs-screens";
import { RecordItemsScreen } from "@/features/settings/record-items-screen";

export const metadata: Metadata = { title: "記録とデータの項目" };

/** S37 記録とデータの項目 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleRecordItemsScreen />}>
        <RecordItemsScreen />
      </Connected>
    </Suspense>
  );
}
