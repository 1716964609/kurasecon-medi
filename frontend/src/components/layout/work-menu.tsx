import { connection } from "next/server";
import { backendUrl } from "@/bff/backend";
import { readHome } from "@/bff/home";
import { roleOf } from "@/guide";
import { menuLinks } from "@/lib/role-home";
import { OrderCount } from "@/features/requests/order-count";
import { PatientFinder } from "@/features/patient/patient-finder";
import { PatientListLink, WorkLinks } from "./main-nav";

/** 主メニューのうち、仕事の場所。開く画面の初めの絞り込みを、職種に合わせる */
export async function WorkMenu() {
  await connection();
  if (!backendUrl()) return <WorkLinks />;
  const staff = (await readHome())?.staff;
  return (
    <WorkLinks links={menuLinks({ role: roleOf(staff?.occupation), staffId: staff?.id })} orderCount={<OrderCount />} />
  );
}

/** 主メニューの一番上。どの画面からでも、すべての患者から探す */
export async function FindPatient() {
  await connection();
  return backendUrl() ? <PatientFinder /> : <PatientListLink />;
}
