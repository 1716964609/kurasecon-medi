import { connection } from "next/server";
import { backendUrl } from "@/bff/backend";
import { readHome } from "@/bff/home";
import { SampleGuideButton } from "@/fake/screens/layout/sample-guide-button";
import { GuideButton } from "@/features/guide/guide-button";
import { roleOf } from "@/guide";

/** 主メニューの「手引き」。ログイン中の職員の職種に合わせて開く */
export async function StaffGuide() {
  await connection();
  if (!backendUrl()) return <SampleGuideButton />;
  const home = await readHome();
  return <GuideButton role={roleOf(home?.staff.occupation)} />;
}
