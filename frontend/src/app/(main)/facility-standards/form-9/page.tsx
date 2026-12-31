import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { Form9Screen as SampleForm9Screen } from "@/fake/screens/facility-standards/form9-screen";
import { Form9Screen } from "@/features/facility-standards/form9-screen";

export const metadata: Metadata = { title: "様式9" };

/** S27 様式9 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleForm9Screen />}>
        <Form9Screen />
      </Connected>
    </Suspense>
  );
}
