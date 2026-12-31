import type { FakeData } from "@/fake/data";
import type { Hospitalization, OutsideVisit, Room } from "@/fake/types";

/** 今、病床を使っている入院 */
export function isInHospital(stay: Hospitalization) {
  return stay.status === "入院中" || stay.status === "退院予定";
}

export function wardOf(data: FakeData, stay: Hospitalization) {
  const room = data.rooms.find((r) => r.id === stay.roomId);
  return data.wards.find((w) => w.id === room?.wardId);
}

/** その日の担当の診療科。転科を完了した日から変わる（BR-186） */
export function departmentOn(stay: Hospitalization, date: string) {
  const moves = stay.moves.filter((m) => m.kind === "転科" && m.isCompleted).sort((a, b) => a.on.localeCompare(b.on));
  const next = moves.find((m) => m.on > date);
  return next?.from?.department ?? stay.department;
}

/** 病棟で今日の看護をする人を、病床の順に並べる */
export function inpatientsOf(data: FakeData, wardId: string) {
  return data.hospitalizations
    .filter((h) => isInHospital(h) && wardOf(data, h)?.id === wardId)
    .map((stay) => ({ stay, patient: data.patients.find((p) => p.id === stay.patientId)! }))
    .sort((a, b) => bedLabel(data, a.stay.roomId, a.stay.bed).localeCompare(bedLabel(data, b.stay.roomId, b.stay.bed)));
}

/** 例：3階病棟 301-2 */
export function bedLabel(data: FakeData, roomId: string | undefined, bed: number | undefined) {
  const room = data.rooms.find((r) => r.id === roomId);
  if (!room) return "病室は未定";
  return `${roomLabel(data, room)}${room.beds > 1 ? `-${bed}` : ""}`;
}

/** 例：3階病棟 301 */
export function roomLabel(data: FakeData, room: Room) {
  return `${data.wards.find((w) => w.id === room.wardId)!.name} ${room.name}`;
}

export type Bed = { roomId: string; bed: number; label: string; stay?: Hospitalization };

/**
 * その日にいる病床。いなければ undefined（BR-246）。
 * 今日までは、完了した移動だけで決める。未来の日には、入院、移動、退院の予定も当てはめる。
 */
function placeOn(data: FakeData, stay: Hospitalization, date: string) {
  const isFuture = date > data.now.slice(0, 10);
  if (!stay.admittedOn || stay.admittedOn > date) return undefined;
  if (stay.status === "入院予定" && !isFuture) return undefined;
  const isEnded = stay.status === "退院済" || isFuture;
  if (isEnded && stay.dischargedOn && stay.dischargedOn <= date) return undefined;

  const moves = stay.moves.filter((m) => m.roomId).sort((a, b) => a.on.localeCompare(b.on));
  const before = moves.find((m) => m.isCompleted && m.on > date)?.from;
  const planned = isFuture ? moves.findLast((m) => !m.isCompleted && m.on <= date) : undefined;
  const { roomId, bed } = before ?? planned ?? stay;
  return roomId ? { roomId, bed } : undefined;
}

/** すべての病床と、その日にそこにいる人 */
export function listBeds(data: FakeData, date = data.now.slice(0, 10)): Bed[] {
  const placed = data.hospitalizations.map((stay) => ({ stay, place: placeOn(data, stay, date) }));
  return data.rooms.flatMap((room) =>
    Array.from({ length: room.beds }, (_, index) => ({
      roomId: room.id,
      bed: index + 1,
      label: bedLabel(data, room.id, index + 1),
      stay: placed.find(({ place }) => place?.roomId === room.id && place.bed === index + 1)?.stay,
    })),
  );
}

/**
 * 他の医療機関を受診した日の、入院料の減算（BR-055）。
 * 出来高の病棟は 1 割。相手が包括された内容を算定したときは 4 割、療養や精神などは 2 割。
 * PET などの高額な検査では、それぞれ 5 ポイント少なくなる。
 */
export function outsideVisitReduction(
  ward: { type: string; isDpc: boolean } | undefined,
  {
    isBundled,
    isCostlyTest,
    isBilledTogether,
  }: { isBundled: boolean; isCostlyTest: boolean; isBilledTogether: boolean },
): Pick<OutsideVisit, "reductionRate" | "billing"> {
  if (ward?.isDpc || isBilledTogether) return { reductionRate: 0, billing: "当院が請求し合議" };
  const isLongTerm = ward?.type === "療養" || ward?.type === "精神";
  const base = isBundled ? (isLongTerm ? 20 : 40) : 10;
  return { reductionRate: isCostlyTest ? base - 5 : base, billing: "他院が請求" };
}
