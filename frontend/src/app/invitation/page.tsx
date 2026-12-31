import type { Metadata } from "next";
import { InvitationScreen } from "@/features/login/invitation-screen";

export const metadata: Metadata = { title: "招待の受け取り" };

/** S39 招待の受け取り */
export default function Page() {
  return (
    <main className="flex min-h-dvh items-center justify-center bg-sidebar px-8 py-12">
      <InvitationScreen />
    </main>
  );
}
