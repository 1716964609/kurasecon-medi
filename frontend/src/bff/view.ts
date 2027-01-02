import "server-only";
import { cookies, headers } from "next/headers";
import { isPhoneAgent, VIEW_COOKIE } from "@/lib/phone";

/** スマートフォン向けの画面を開くか。本人が選んでいれば、それに合わせる */
export async function usesPhoneView() {
  const chosen = (await cookies()).get(VIEW_COOKIE)?.value;
  return chosen ? chosen === "phone" : isPhoneAgent((await headers()).get("user-agent"));
}
