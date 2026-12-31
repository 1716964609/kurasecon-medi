"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import type { Hospitalization, Room } from "@/fake/types";
import { CautionBadges } from "@/fake/screens/patient/cautions";
import { formatAge, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { cn } from "@/lib/utils";
import { dischargeLabel, stayDays, type RoomView } from "./rooms";

type Props = {
  views: RoomView[];
  date: string;
  /** すべての病棟を見ているときは、病棟の名前を添える */
  showsWard: boolean;
  selectedId?: string;
  onSelect: (id: string) => void;
};

/** 病室ごとに患者を並べる（UC-077 の手順 4、5） */
export function RoomList({ views, date, showsWard, selectedId, onSelect }: Props) {
  return (
    <table className="w-full table-fixed border-separate border-spacing-0">
      <colgroup>
        <col />
        <col className="w-32" />
        <col className="w-44" />
        <col className="w-20" />
        <col className="w-32" />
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
      {views.map((view) => (
        <tbody key={view.room.id}>
          <tr>
            <th scope="rowgroup" colSpan={5} className="pt-3 pb-1 text-left">
              <RoomHeading view={view} showsWard={showsWard} />
            </th>
          </tr>
          {view.stays.map(({ stay, patient, bed }) => (
            <tr
              key={stay.id}
              className={cn(
                "cursor-pointer hover:bg-muted [&>td]:border-b [&>td]:py-2",
                stay.id === selectedId && "bg-row-selected hover:bg-row-selected",
              )}
              onClick={() => onSelect(stay.id)}
            >
              <td className="pl-3">
                <span className="mr-2.5 inline-block w-4 text-xs text-muted-foreground">{bed.bed}</span>
                <button
                  type="button"
                  aria-pressed={stay.id === selectedId}
                  className="mr-3 rounded-sm text-[0.9375rem] font-bold outline-none focus-visible:ring-2 focus-visible:ring-ring"
                >
                  {patient.name}
                </button>
                <span className="text-xs text-muted-foreground">
                  {patient.patientNumber}　{formatAge(patient.birthDate, date)} {patient.sex}
                </span>
              </td>
              <td>
                <span className="flex flex-wrap gap-1">
                  <CautionBadges patientId={patient.id} />
                </span>
              </td>
              <td>
                {stay.department}　{stay.doctor}
              </td>
              <td title={`${formatShortDate(stay.admittedOn!)} に入院`}>{stayDays(stay, date)}日目</td>
              <td>
                <Discharge stay={stay} date={date} />
              </td>
            </tr>
          ))}
        </tbody>
      ))}
    </table>
  );
}

function Discharge({ stay, date }: { stay: Hospitalization; date: string }) {
  if (!stay.dischargedOn) return <span className="text-muted-foreground">未定</span>;
  return <span className={cn(stay.dischargedOn === date && "font-bold")}>{dischargeLabel(stay, date)}</span>;
}

/** 病室の名前、使っている病床、男女、差額、備考 */
export function RoomHeading({ view: { room, stays, sex }, showsWard }: { view: RoomView; showsWard: boolean }) {
  const { data, update } = useFakeStore();
  const [editing, setEditing] = useState<Room | null>(null);
  const ward = data.wards.find((w) => w.id === room.wardId);

  return (
    <span className="flex flex-wrap items-center gap-x-2.5 gap-y-1 whitespace-nowrap">
      <span className="text-[0.9375rem] font-bold">
        {showsWard && `${ward?.name} `}
        {room.name}
      </span>
      <span className={cn("text-xs", stays.length === room.beds ? "font-bold" : "font-normal text-muted-foreground")}>
        {stays.length}/{room.beds}床
      </span>
      {sex && <Badge variant={sex === "混" ? "pending" : "secondary"}>{sex}</Badge>}
      {room.extraCharge > 0 && (
        <span className="text-xs font-normal text-muted-foreground">差額 {formatYen(room.extraCharge)}</span>
      )}
      {room.memo && <span className="rounded-md bg-paper px-2 py-0.5 text-xs font-normal">{room.memo}</span>}
      <Button
        variant="ghost"
        size="xs"
        className="text-info hover:text-info"
        aria-label={`${room.name}の備考を${room.memo ? "直す" : "書く"}`}
        onClick={() => setEditing(room)}
      >
        {room.memo ? "直す" : "備考"}
      </Button>
      {editing && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setEditing(null)}
          title={`${room.name}の備考`}
          fields={[{ name: "memo", label: "備考", maxLength: 200 }]}
          initial={{ memo: room.memo ?? "" }}
          onSave={({ memo }) => {
            update((d) => ({
              rooms: d.rooms.map((r) => (r.id === room.id ? { ...r, memo: memo || undefined } : r)),
            }));
            setEditing(null);
          }}
        />
      )}
    </span>
  );
}
