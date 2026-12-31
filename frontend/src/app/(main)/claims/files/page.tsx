import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { ClaimFilesScreen as SampleClaimFilesScreen } from "@/fake/screens/claims/files-screen";
import { ClaimFilesScreen } from "@/features/claims/claim-files-screen";

export const metadata: Metadata = { title: "請求ファイル" };

/** S23 請求ファイル */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleClaimFilesScreen />}>
        <ClaimFilesScreen />
      </Connected>
    </Suspense>
  );
}
