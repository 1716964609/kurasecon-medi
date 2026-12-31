import "server-only";
import { readFile } from "node:fs/promises";
import { connection } from "next/server";

type DemoStaff = { occupation: string; email: string; otpKey: string };
type DemoStaffFile = { password: string; staff: DemoStaff[] };

/** 試しに使える職員。DEMO_STAFF_FILE がないか、読めないときは、だれもいないことにする。中身はログに出さない */
async function readStaff(): Promise<DemoStaffFile> {
  const path = process.env.DEMO_STAFF_FILE;
  if (!path) return { password: "", staff: [] };
  try {
    return JSON.parse(await readFile(path, "utf8"));
  } catch {
    console.error("DEMO_STAFF_FILE を読めません");
    return { password: "", staff: [] };
  }
}

/** 画面に出す職種。パスワードと鍵は、画面に渡さない */
export async function demoOccupations(): Promise<string[]> {
  await connection();
  return (await readStaff()).staff.map((staff) => staff.occupation);
}

export async function demoStaffOf(occupation: unknown): Promise<(DemoStaff & { password: string }) | null> {
  const { password, staff } = await readStaff();
  const found = staff.find((one) => one.occupation === occupation);
  return found ? { ...found, password } : null;
}
