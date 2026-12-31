import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { FilesScreen as SampleFilesScreen } from "@/fake/screens/patient/files-screen";
import { FilesScreen } from "@/features/files/files-screen";

export const metadata: Metadata = { title: "ファイル" };

/** S12 ファイル */
export default function Page({ params }: PageProps<"/patients/[patientId]/files">) {
  return (
    <Suspense>
      <Connected sample={<SampleFilesScreen params={params} />}>
        <FilesScreen params={params} />
      </Connected>
    </Suspense>
  );
}
