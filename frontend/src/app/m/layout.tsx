import type { Metadata, Viewport } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { PhoneSample } from "@/features/phone/phone-sample";
import { PhoneTabs } from "@/features/phone/phone-tabs";

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  // 下のメニューを、端末の角の丸みと操作の線に重ねない
  viewportFit: "cover",
  themeColor: "#3a2264",
};

export const metadata: Metadata = {
  appleWebApp: { capable: true, statusBarStyle: "black-translucent", title: "くらせこん" },
};

/** スマートフォン向けの画面。題名と主なボタンと下のメニューを固定し、間だけを動かす */
export default function PhoneLayout({ children }: LayoutProps<"/m">) {
  return (
    <div className="mx-auto flex h-dvh max-w-lg flex-col overflow-hidden bg-desk text-[0.9375rem]">
      <Suspense fallback={<div className="min-h-14 flex-1" />}>
        <Connected sample={<PhoneSample />}>
          {children}
          <PhoneTabs />
        </Connected>
      </Suspense>
    </div>
  );
}
