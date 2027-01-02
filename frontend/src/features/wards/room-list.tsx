"use client";

import { AlertBadges } from "@/features/patient/alert-badges";
import { formatAge } from "@/lib/format";
import { cn } from "@/lib/utils";
import type { RoomStatus } from "./bed";
import { RoomHeading } from "./room-heading";
import type { WardPatient } from "./ward-status";

export type WardRoom = { wardName?: string; status: RoomStatus };

/** 病室ごとに患者を並べる（UC-077 の手順 4、5） */
export function RoomList({
  rooms,
  date,
  matches,
  selectedId,
  onSelect,
}: {
  rooms: WardRoom[];
  date: string;
  /** 探している患者だけを出す */
  matches: (patient: WardPatient["patient"]) => boolean;
  selectedId?: number;
  onSelect: (hospitalizationId: number) => void;
}) {
  return (
    <table className="w-full table-fixed border-separate border-spacing-0">
      <colgroup>
        <col />
        <col className="w-24" />
        <col className="w-40" />
        <col className="w-16" />
        <col className="w-30" />
      </colgroup>
      <thead className="text-left text-xs text-muted-foreground">
        <tr className="[&>th]:pb-2 [&>th]:font-normal">
          <th scope="col">患者</th>
          <th scope="col">注意事項</th>
          <th scope="col">診療科と担当医</th>
          <th scope="col">入院</th>
          <th scope="col">退院予定</th>
        </tr>
      </thead>
      {rooms.map(({ wardName, status }) => (
        <tbody key={status.room.id}>
          <tr>
            <th scope="rowgroup" colSpan={5} className="pt-3 pb-1 text-left">
              <RoomHeading status={status} wardName={wardName} />
            </th>
          </tr>
          {status.patients
            .filter(({ patient }) => matches(patient))
            .map((stay) => (
              <PatientRow
                key={stay.hospitalizationId}
                stay={stay}
                date={date}
                isSelected={stay.hospitalizationId === selectedId}
                onSelect={() => onSelect(stay.hospitalizationId)}
              />
            ))}
        </tbody>
      ))}
    </table>
  );
}

function PatientRow({
  stay,
  date,
  isSelected,
  onSelect,
}: {
  stay: WardPatient;
  date: string;
  isSelected: boolean;
  onSelect: () => void;
}) {
  const { patient } = stay;
  return (
    <tr
      data-picked={isSelected || undefined}
      className={cn(
        "cursor-pointer hover:bg-muted [&>td]:border-b [&>td]:py-2",
        isSelected && "bg-row-selected hover:bg-row-selected",
      )}
      onClick={onSelect}
    >
      <td className="pl-3">
        <span className="mr-2.5 inline-block w-4 text-xs text-muted-foreground">{stay.bedPosition}</span>
        <button
          type="button"
          aria-pressed={isSelected}
          className="mr-3 rounded-sm text-[0.9375rem] font-bold outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {patient.name}
        </button>
        <span className="inline-block text-xs whitespace-nowrap text-muted-foreground">
          {patient.patientNumber}　{formatAge(patient.birthDate, date)} {patient.sex}
        </span>
      </td>
      <td>
        <span className="flex flex-wrap gap-1">
          <AlertBadges patientId={patient.id} alerts={stay.alerts} />
        </span>
      </td>
      <td>
        {stay.department?.name}　{stay.doctor?.name}
      </td>
      <td>{stay.dayNumber}日目</td>
      <td className={cn(stay.daysUntilDischarge === 0 && "font-bold")}>
        {dischargeLabel(stay) ?? <span className="text-muted-foreground">未定</span>}
      </td>
    </tr>
  );
}

/** 例：3/15（あと6日） */
export function dischargeLabel({ plannedDischargeOn, daysUntilDischarge: days }: WardPatient) {
  if (!plannedDischargeOn) return undefined;
  const on = `${Number(plannedDischargeOn.slice(5, 7))}/${Number(plannedDischargeOn.slice(8, 10))}`;
  return days === 0 ? `${on}（今日）` : days !== null && days > 0 ? `${on}（あと${days}日）` : on;
}
