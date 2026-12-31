import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { ProfileScreen as SampleProfileScreen } from "@/fake/screens/patient/profile-screen";
import { ProfileScreen } from "@/features/patient/profile-screen";

export const metadata: Metadata = { title: "個人" };

/** S11 個人 */
export default function Page({ params }: PageProps<"/patients/[patientId]/profile">) {
  return (
    <Suspense>
      <Connected sample={<SampleProfileScreen params={params} />}>
        <ProfileScreen params={params} />
      </Connected>
    </Suspense>
  );
}
