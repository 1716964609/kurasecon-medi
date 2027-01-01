import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { ExplanationFormsScreen as SampleExplanationFormsScreen } from "@/fake/screens/settings/explanation-forms-screen";
import { ExplanationFormsScreen } from "@/features/explanations/forms-screen";

export const metadata: Metadata = { title: "説明文書" };

/** S47 説明文書 */
export default function Page() {
  return (
    <Suspense>
      <Connected sample={<SampleExplanationFormsScreen />}>
        <ExplanationFormsScreen />
      </Connected>
    </Suspense>
  );
}
