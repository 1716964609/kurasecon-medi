"use client";

import { ChevronDownIcon } from "lucide-react";
import { useSyncExternalStore } from "react";
import { readLastWard, rememberWard } from "@/features/wards/last-ward";
import { useWardOverview, type WardPatient, type WardStatus } from "@/features/wards/ward-status";

const listeners = new Set<() => void>();
function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** いま見ている病棟。下のメニューの件数と、どの画面でも同じものを使う。パソコンで前に開いた病棟とは、端末ごとに別に覚える */
export function usePhoneWard(today: string) {
  const query = useWardOverview(today);
  const lastWard = useSyncExternalStore(subscribe, readLastWard, () => null);
  const wards = query.data?.wards.map(({ ward }) => ward) ?? [];
  return { query, wards, ward: wards.find(({ id }) => String(id) === lastWard) ?? wards[0] };
}

function selectWard(wardId: number) {
  rememberWard(wardId);
  listeners.forEach((listener) => listener());
}

/** 題名の代わりに置く、病棟の選択。端末の標準の選び方を使う */
export function WardSelect({ today }: { today: string }) {
  const { wards, ward } = usePhoneWard(today);
  if (!ward) return null;
  return (
    <label className="relative flex w-fit max-w-full items-center gap-1">
      <span className="truncate">{ward.name}</span>
      <ChevronDownIcon className="size-5 flex-none" aria-hidden />
      <select
        aria-label="病棟を替える"
        className="absolute inset-0 w-full cursor-pointer text-base opacity-0"
        value={ward.id}
        onChange={(event) => selectWard(Number(event.target.value))}
      >
        {wards.map(({ id, name }) => (
          <option key={id} value={id} className="text-foreground">
            {name}
          </option>
        ))}
      </select>
    </label>
  );
}

export type Inpatient = WardPatient & { ward: { id: number; name: string }; place: string };

/** 病床の番号の順に並べた、入院中の患者 */
export const inpatientsOf = (status: WardStatus | undefined): Inpatient[] =>
  (status?.wards ?? []).flatMap(({ occupancy: { ward }, rooms }) =>
    rooms.flatMap(({ room, patients }) =>
      patients
        .toSorted((a, b) => (a.bedPosition ?? 0) - (b.bedPosition ?? 0))
        .map((patient) => ({
          ...patient,
          ward,
          place: patient.bedPosition && room.bedCount !== 1 ? `${room.name}-${patient.bedPosition}` : room.name,
        })),
    ),
  );
