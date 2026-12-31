import { connection } from "next/server";
import { backendUrl, readSession } from "@/bff/backend";
import { readHome } from "@/bff/home";
import { AccountButton } from "./account-button";
import { SampleAccountButton } from "@/fake/screens/layout/sample-account-button";

/** 主メニューの一番下に出す、ログイン中の職員 */
export async function Account() {
  await connection();
  if (!backendUrl()) return <SampleAccountButton />;
  const [home, session] = await Promise.all([readHome(), readSession()]);
  return <AccountButton home={home} canChangeInstitution={(session?.institutions.length ?? 0) > 1} />;
}
