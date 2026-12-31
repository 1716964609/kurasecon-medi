import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { UsersScreen as SampleUsersScreen } from "@/fake/screens/settings/users-screen";
import { UsersScreen } from "@/features/settings/users-screen";

export const metadata: Metadata = { title: "ユーザーと権限" };

/** S29 ユーザーと権限 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleUsersScreen />}>
        <UsersScreen />
      </Connected>
    </Suspense>
  );
}
