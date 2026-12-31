import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { InjectionsScreen as SampleInjectionsScreen } from "@/fake/screens/wards/injections-screen";
import { InjectionsScreen } from "@/features/wards/injections-screen";

export const metadata: Metadata = { title: "注射の実施" };

/** S15 注射の実施 */
export default function Page({ params }: PageProps<"/wards/[wardId]/injections">) {
  return (
    <Suspense>
      <Connected sample={<SampleInjectionsScreen params={params} />}>
        <InjectionsScreen params={params} />
      </Connected>
    </Suspense>
  );
}
