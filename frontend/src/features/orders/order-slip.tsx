"use client";

import { usePatientBand } from "@/components/layout/patient-layout";
import { SlipCell } from "@/components/slip";
import { formatShortDate } from "@/lib/format";
import type { OrderKind } from "./order-view";

/** オーダーの種類ごとの、伝票の名前。病院で使う紙の呼び方に合わせる */
export const SLIP_NAMES: Record<OrderKind, string> = {
  処方: "処方箋",
  注射: "注射箋",
  検体検査: "検査依頼票",
  生体検査: "検査依頼票",
  照射: "撮影依頼票",
  リハビリ: "リハビリ処方箋",
  食事: "食事箋",
  会計依頼: "会計伝票",
  輸血: "輸血依頼票",
};

/** 伝票の上の、患者と日付。入力を始める前に、だれの伝票かを確かめられる */
export function SlipPatient({ patientId, today }: { patientId: number; today: string }) {
  const { data } = usePatientBand(patientId, today);
  if (!data) return null;
  const { patient, age } = data.patient;
  return (
    <>
      <SlipCell label="氏名" className="flex-1">
        {patient.name}
      </SlipCell>
      <SlipCell label="番号">{patient.patientNumber}</SlipCell>
      <SlipCell label="年齢">
        {age ?? "不明"} {patient.sex}
      </SlipCell>
      <SlipCell label="日付">{formatShortDate(today)}</SlipCell>
    </>
  );
}
