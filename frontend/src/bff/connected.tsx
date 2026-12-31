import "server-only";
import { connection } from "next/server";
import { backendUrl } from "./backend";

/** バックエンドにつなぐ設定があれば中身を、なければ見本を出す。Suspense の中で使う */
export async function Connected({ sample, children }: { sample: React.ReactNode; children: React.ReactNode }) {
  await connection();
  return backendUrl() ? children : sample;
}
