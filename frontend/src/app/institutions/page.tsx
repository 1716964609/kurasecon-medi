import type { Metadata } from "next";
import { connection } from "next/server";
import { Suspense } from "react";
import { backendUrl, readSession } from "@/bff/backend";
import { InstitutionsScreen, SampleInstitutions } from "@/features/login/institutions-screen";

export const metadata: Metadata = { title: "医療機関の選択" };

/** S02 医療機関の選択（UC-003 の手順 3） */
export default function Page() {
  return (
    <main className="flex min-h-dvh flex-col items-center justify-center gap-6 bg-sidebar px-8">
      <h1 className="font-heading text-2xl font-semibold">医療機関を選んでください</h1>
      <Suspense>
        <Institutions />
      </Suspense>
    </main>
  );
}

async function Institutions() {
  await connection();
  if (!backendUrl()) return <SampleInstitutions />;
  const session = await readSession();
  return <InstitutionsScreen institutions={session?.institutions ?? []} />;
}
