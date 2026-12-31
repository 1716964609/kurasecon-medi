"use client";

import { formatShortDate } from "@/lib/format";
import { cn } from "@/lib/utils";
import { placeInBeds, toBedValue } from "./bed";
import { RoomHeading } from "./room-heading";
import { dischargeLabel, type WardRoom } from "./room-list";
import type { WardMovement } from "./ward-status";

/** 病床マップ。空いている病床を押すと、入院の登録が開く（UC-023 の手順 1） */
export function BedMap({
  rooms,
  arrivals,
  selectedId,
  onSelect,
  onAdmit,
}: {
  rooms: WardRoom[];
  arrivals: WardMovement[];
  selectedId?: number;
  onSelect: (hospitalizationId: number) => void;
  onAdmit: (bed: string) => void;
}) {
  return (
    <div className="grid grid-cols-2 gap-4">
      {rooms.map(({ wardName, status }) => {
        const { room } = status;
        // 入る予定の人は、病室までしか分からないので、空いている病床に順に添える
        const expected = arrivals.filter(({ toRoom }) => toRoom?.id === room.id);
        const beds = placeInBeds(room.bedCount, status.patients);
        return (
          <section key={room.id} aria-label={`${room.name}の病床`} className="rounded-lg bg-muted px-4 py-3">
            <h3 className="mb-2.5">
              <RoomHeading status={status} wardName={wardName} />
            </h3>
            <ul className="grid grid-cols-2 gap-2">
              {beds.map((stay, index) => {
                const isSelected = stay !== undefined && stay.hospitalizationId === selectedId;
                const freeIndex = beds.slice(0, index).filter((bed) => !bed).length;
                const next = stay ? undefined : expected[freeIndex];
                const discharge = stay && dischargeLabel(stay);
                return (
                  <li key={index}>
                    <button
                      type="button"
                      aria-pressed={isSelected}
                      className={cn(
                        "flex h-19 w-full flex-col justify-center rounded-lg px-3.5 text-left outline-none focus-visible:ring-2 focus-visible:ring-ring",
                        stay
                          ? "bg-background hover:bg-secondary"
                          : "border border-dashed border-input hover:bg-background",
                        isSelected && "bg-row-selected",
                      )}
                      onClick={() =>
                        stay
                          ? onSelect(stay.hospitalizationId)
                          : onAdmit(toBedValue({ wardId: room.wardId, roomId: room.id, bedPosition: index + 1 }))
                      }
                    >
                      <span className="text-xs text-muted-foreground">{index + 1}</span>
                      {stay ? (
                        <>
                          <span className="font-bold">{stay.patient.name}</span>
                          <span className="text-xs text-muted-foreground">
                            {stay.department?.name}
                            {discharge && `　退院 ${discharge}`}
                          </span>
                        </>
                      ) : (
                        <span className="text-muted-foreground">
                          {next
                            ? `${next.patient.name}（${next.plannedOn ? formatShortDate(next.plannedOn) : "日付未定"} 予定）`
                            : "空き"}
                        </span>
                      )}
                    </button>
                  </li>
                );
              })}
            </ul>
          </section>
        );
      })}
    </div>
  );
}
