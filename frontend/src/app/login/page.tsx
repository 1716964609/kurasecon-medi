import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { demoOccupations } from "@/bff/demo-staff";
import { LoginScreen } from "@/features/login/login-screen";
import { PhoneIntro } from "@/features/login/phone-intro";
import { SampleLogin } from "@/features/login/sample-login";

export const metadata: Metadata = { title: "ログイン" };

/** S01 ログイン（UC-003） */
export default function Page() {
  return (
    <main className="flex min-h-dvh items-center justify-center gap-16 bg-sidebar px-5 py-10 sm:px-8 sm:py-12">
      <Suspense>
        <PhoneIntro>
          <Connected sample={<SampleLogin />}>
            <ConnectedLogin />
          </Connected>
        </PhoneIntro>
      </Suspense>
    </main>
  );
}

const ConnectedLogin = async () => <LoginScreen demoOccupations={await demoOccupations()} />;
