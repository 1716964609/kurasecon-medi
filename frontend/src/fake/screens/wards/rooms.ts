import type { FakeData } from "@/fake/data";
import type { Hospitalization, Patient, Room } from "@/fake/types";
import { listBeds, type Bed } from "./stay";

export type RoomView = {
  room: Room;
  beds: Bed[];
  stays: { stay: Hospitalization; patient: Patient; bed: Bed }[];
  /** 誰もいなければ undefined（BR-249） */
  sex?: "男" | "女" | "混";
};

/** 病室ごとの状況（UC-077 の手順 4、5） */
export function roomViews(data: FakeData, date: string, wardId?: string): RoomView[] {
  const beds = listBeds(data, date);
  return data.rooms
    .filter((room) => wardId === undefined || room.wardId === wardId)
    .map((room) => {
      const own = beds.filter((bed) => bed.roomId === room.id);
      const stays = own.flatMap((bed) => {
        const patient = data.patients.find((p) => p.id === bed.stay?.patientId);
        return bed.stay && patient ? [{ stay: bed.stay, patient, bed }] : [];
      });
      const sexes = new Set(stays.map(({ patient }) => patient.sex));
      const sex = sexes.size > 1 ? "混" : [...sexes][0];
      return { room, beds: own, stays, sex: sex === "不明" ? undefined : sex };
    });
}

/** 使っている病床と、病床の数（BR-246、BR-247） */
export function occupancyOf(views: RoomView[]) {
  const used = views.reduce((sum, view) => sum + view.stays.length, 0);
  const total = views.reduce((sum, view) => sum + view.room.beds, 0);
  return { used, total, rate: total === 0 ? 0 : Math.round((used / total) * 100) };
}

export type PlanRow = {
  id: string;
  stay: Hospitalization;
  kind: "入院" | "退院" | "転棟・転室";
  on?: string;
  from?: string;
  to?: string;
};

/** 病床未割当、入室予定、退室予定（BR-248）。完了したものは出さない */
export function plansOf(data: FakeData, wardId?: string) {
  const wardIdOf = (roomId?: string) => data.rooms.find((r) => r.id === roomId)?.wardId;
  const isHere = (roomId?: string) => roomId !== undefined && (wardId === undefined || wardIdOf(roomId) === wardId);

  const unassigned: PlanRow[] = [];
  const incoming: PlanRow[] = [];
  const outgoing: PlanRow[] = [];
  for (const stay of data.hospitalizations) {
    if (stay.status === "入院予定") {
      const row: PlanRow = { id: stay.id, stay, kind: "入院", on: stay.admittedOn, to: stay.roomId };
      if (!stay.roomId) unassigned.push(row);
      else if (isHere(stay.roomId)) incoming.push(row);
    }
    if (stay.status === "退院予定" && isHere(stay.roomId))
      outgoing.push({ id: stay.id, stay, kind: "退院", on: stay.dischargedOn, from: stay.roomId });
    for (const move of stay.moves) {
      if (move.isCompleted || !move.roomId || stay.status === "退院済") continue;
      const row: PlanRow = {
        id: `${stay.id}-${move.id}`,
        stay,
        kind: "転棟・転室",
        on: move.on,
        from: stay.roomId,
        to: move.roomId,
      };
      if (isHere(move.roomId)) incoming.push(row);
      if (isHere(stay.roomId)) outgoing.push(row);
    }
  }
  return { 病床未割当: unassigned, 入室予定: incoming, 退室予定: outgoing };
}

/** 入院何日目か */
export function stayDays(stay: Hospitalization, date: string) {
  return Math.round((Date.parse(date) - Date.parse(stay.admittedOn!)) / 86_400_000) + 1;
}

/** 例：3/15 まで 6日 */
export function dischargeLabel(stay: Hospitalization, date: string) {
  if (!stay.dischargedOn) return "未定";
  const days = Math.round((Date.parse(stay.dischargedOn) - Date.parse(date)) / 86_400_000);
  const on = `${Number(stay.dischargedOn.slice(5, 7))}/${Number(stay.dischargedOn.slice(8, 10))}`;
  return days === 0 ? `${on}（今日）` : days > 0 ? `${on}（あと${days}日）` : on;
}
