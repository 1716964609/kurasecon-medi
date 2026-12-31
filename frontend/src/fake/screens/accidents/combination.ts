import type { Accident, PaymentRoute } from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import type { Patient } from "@/fake/types";
import { daysBetween, formatShortDate } from "@/lib/format";

// 事故を含む保険組合せ（補足文書の 6.1）。事故だけなら自賠責の基準、医療保険もあれば第三者行為として計算する。

export const liabilityName = (accident: Accident) => `自賠責 ${formatShortDate(accident.accidentDate)}`;
export const thirdPartyName = ({ insurance }: Patient, accident: Accident) =>
  `${insurance.insuranceSystem} ${insurance.burdenRate}割（第三者行為 ${formatShortDate(accident.accidentDate)}）`;

const isIn = (period: { startDate: string; endDate?: string }, on: string) =>
  period.startDate <= on && (!period.endDate || period.endDate >= on);

export const routesOf = (data: FakeData, accidentId: string) =>
  data.paymentRoutes.filter((r) => r.accidentId === accidentId).sort((a, b) => a.startDate.localeCompare(b.startDate));

/** その日の支払方法。治療が終わった後は、なくなる */
export const routeOn = (data: FakeData, accidentId: string, on: string) =>
  routesOf(data, accidentId).find((r) => isIn(r, on));

/** その日に治療中の事故と、支払方法 */
export function accidentsOn(data: FakeData, patientId: string, on: string) {
  return data.accidents
    .filter((a) => a.patientId === patientId)
    .flatMap((accident) => {
      const route = routeOn(data, accident.id, on);
      return route ? [{ accident, route }] : [];
    });
}

/** その日に選べる、事故を含む組合せの名前。労災は、労災保険の登録から作るので入れない */
export function accidentCombinations(data: FakeData, patient: Patient, on: string) {
  return accidentsOn(data, patient.id, on).flatMap(({ accident, route }) =>
    route.method === "労災" ? [] : combinationNameOf(patient, accident, route),
  );
}

export const combinationNameOf = (patient: Patient, accident: Accident, route: PaymentRoute) =>
  route.method === "健康保険" ? thirdPartyName(patient, accident) : liabilityName(accident);

/** 組合せの名前から事故を探す。事故を含まなければ undefined */
export function accidentOf(data: FakeData, patientId: string, combination: string | undefined) {
  if (!combination) return undefined;
  const accident = data.accidents.find(
    (a) => a.patientId === patientId && combination.includes(formatShortDate(a.accidentDate)),
  );
  return accident && { accident, isLiability: combination.startsWith("自賠責") };
}

/** 病名にひも付けられる事故の選択肢（BR-367） */
export const accidentOptions = (data: FakeData, patientId: string) =>
  data.accidents
    .filter((a) => a.patientId === patientId)
    .map((a) => ({ value: a.id, label: `${formatShortDate(a.accidentDate)} の事故` }));

export function insurerNameOf(data: FakeData, accidentInsurerId: string | undefined) {
  const link = data.accidentInsurers.find((i) => i.id === accidentInsurerId);
  return data.autoInsurers.find((i) => i.id === link?.insurerId)?.name;
}

/** 支払方法が決まらないまま、何日たったか */
export function waitingLabel(startDate: string, today: string) {
  const days = daysBetween(startDate, today);
  return days > 0 ? `診療を始めてから ${days} 日たっています。` : "";
}
