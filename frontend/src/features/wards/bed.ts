import { graphql } from "@/gql";
import type { BedChoicesQuery, WardStatusQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

/** 病床の呼び方。一人部屋には、室内の位置を付けない。例：301-2 */
export const bedName = (room: { name: string; bedCount?: number }, position: number | null | undefined) =>
  position && room.bedCount !== 1 ? `${room.name}-${position}` : room.name;

/** 例：3 階一般病棟 301-2 */
export function formatBed(stay: {
  ward: { name: string } | null;
  room: { name: string; bedCount?: number } | null;
  location?: { bedPosition: number | null } | null;
}) {
  if (!stay.ward) return "病棟は未定";
  return `${stay.ward.name} ${stay.room ? bedName(stay.room, stay.location?.bedPosition) : "（病室は未定）"}`;
}

const BEDS = graphql(`
  query BedChoices($on: Date!) {
    availableWards(on: $on) {
      ward {
        id
        name
      }
      rooms {
        id
        name
        bedCount
        roomCharge
      }
    }
    wardStatus(date: $on) {
      wards {
        rooms {
          room {
            id
            bedCount
          }
          patients {
            hospitalizationId
            bedPosition
          }
        }
      }
    }
  }
`);

type Positioned = { bedPosition: number | null };

/** 病床の番号順に、そこにいる人を並べる。位置を決めていない人は、空いている病床に置く */
export function placeInBeds<Occupant extends Positioned>(bedCount: number, occupants: Occupant[]) {
  const beds = Array.from({ length: bedCount }, (_, index) => occupants.find((o) => o.bedPosition === index + 1));
  const placed = new Set(beds);
  for (const occupant of occupants.filter((o) => !placed.has(o))) {
    const free = beds.indexOf(undefined);
    if (free < 0) beds.push(occupant);
    else beds[free] = occupant;
  }
  return beds;
}

export type RoomStatus = WardStatusQuery["wardStatus"]["wards"][number]["rooms"][number];
type Room = BedChoicesQuery["availableWards"][number]["rooms"][number];

/** 選択肢の値。病室が未定なら、病棟だけを持つ */
export type BedPlace = { wardId: number; roomId: number | null; bedPosition: number | null };
export const toBedValue = ({ wardId, roomId, bedPosition }: BedPlace) =>
  [wardId, roomId ?? "", bedPosition ?? ""].join("/");
export function parseBedValue(value: string): BedPlace {
  const [wardId, roomId, bedPosition] = value.split("/").map(Number);
  return { wardId, roomId: roomId || null, bedPosition: bedPosition || null };
}

/**
 * その日に空いている病床。allowsUndecided なら、病棟だけを決める選択肢も出す（UC-023 の A1）。
 * current は、直している入院や移動の今の値で、使用中でも選択肢に残す
 */
export function useBedChoices(
  on: string,
  { allowsUndecided, current }: { allowsUndecided?: boolean; current?: string },
) {
  const { data } = useData(BEDS, { on });
  const statuses = data?.wardStatus.wards.flatMap(({ rooms }) => rooms) ?? [];
  const wards = data?.availableWards ?? [];
  const isFree = (room: Room, index: number) =>
    placeInBeds(room.bedCount, statuses.find((s) => s.room.id === room.id)?.patients ?? [])[index] === undefined;

  const choices = wards.flatMap(({ ward, rooms }) => [
    ...(allowsUndecided
      ? [
          {
            value: toBedValue({ wardId: ward.id, roomId: null, bedPosition: null }),
            label: `${ward.name}（病室は未定）`,
          },
        ]
      : []),
    ...rooms.flatMap((room) =>
      Array.from({ length: room.bedCount }, (_, index) => ({
        value: toBedValue({ wardId: ward.id, roomId: room.id, bedPosition: index + 1 }),
        label: `${ward.name} ${bedName(room, index + 1)}`,
        isFree: isFree(room, index),
      })).filter((choice) => choice.isFree || choice.value === current),
    ),
  ]);
  const roomOf = (value: string) => {
    const { roomId } = parseBedValue(value);
    return wards.flatMap(({ rooms }) => rooms).find(({ id }) => id === roomId);
  };
  return { choices: choices.map(({ value, label }) => ({ value, label })), roomOf };
}
