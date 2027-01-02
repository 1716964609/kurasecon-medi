import type { Metadata } from "next";
import { Suspense } from "react";
import { InjectionScreen } from "@/features/phone/injection-screen";

// 患者の名前は、題名にも URL にも入れない（NFR-030）
export const metadata: Metadata = { title: "注射の実施" };

export default function Page({ params }: PageProps<"/m/injections/[taskId]">) {
  return (
    <Suspense>
      <InjectionScreen params={params} />
    </Suspense>
  );
}
