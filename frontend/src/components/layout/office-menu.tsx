import { connection } from "next/server";
import { backendUrl } from "@/bff/backend";
import { readHome } from "@/bff/home";
import { roleOf } from "@/guide";
import { OfficeLinks } from "./main-nav";

/** 主メニューのうち、医事課が使うもの。職種が分からない人には、すべて出す */
export async function OfficeMenu() {
  await connection();
  if (!backendUrl()) return <OfficeLinks isOffice />;
  const role = roleOf((await readHome())?.staff.occupation);
  return <OfficeLinks isOffice={role === undefined || role === "医療事務" || role === "システム管理者"} />;
}
