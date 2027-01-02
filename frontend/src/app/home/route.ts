import { redirect } from "next/navigation";
import { connection } from "next/server";
import { backendUrl } from "@/bff/backend";
import { readHome } from "@/bff/home";
import { usesPhoneView } from "@/bff/view";
import { roleOf } from "@/guide";
import { homeOf, phoneTabs } from "@/lib/role-home";

/** ログインした職員の職種と、使っている端末に合う画面へ送る（UC-003 の手順 4） */
export async function GET() {
  await connection();
  if (!backendUrl()) redirect(homeOf({ role: undefined, staffId: undefined }));
  const staff = (await readHome())?.staff;
  const role = roleOf(staff?.occupation);
  redirect((await usesPhoneView()) ? phoneTabs(role)[0].href : homeOf({ role, staffId: staff?.id }));
}
