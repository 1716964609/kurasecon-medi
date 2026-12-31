import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { ReturnsScreen as SampleReturnsScreen } from "@/fake/screens/claims/returns-screen";
import { ReturnsScreen } from "@/features/claims/returns-screen";

export const metadata: Metadata = { title: "返戻" };

/** S24 返戻 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleReturnsScreen />}>
        <ReturnsScreen />
      </Connected>
    </Suspense>
  );
}
