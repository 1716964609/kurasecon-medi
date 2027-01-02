"use client";

import { DoorOpenIcon, MonitorIcon, PlusIcon, TriangleAlertIcon, UserRoundIcon } from "lucide-react";
import { useState } from "react";
import { formatAge, formatShortDate } from "@/lib/format";
import { HeldItem, useHold } from "@/lib/use-hold";
import { cn } from "@/lib/utils";
import { AdmissionDialog } from "./admission-dialog";
import { placeInBeds, toBedValue } from "./bed";
import { RoomHeading } from "./room-heading";
import type { WardRoom } from "./room-list";
import { isInHospital, useStay } from "./stay";
import { TransferDialog } from "./stay-dialogs";
import type { WardMovement, WardPatient } from "./ward-status";

/** つかんで動かせる人 */
type Person = { hospitalizationId: number; name: string };

/**
 * 病棟の図。廊下をはさんで病室を並べ、病床に人を描く（UC-077）。
 * 空いている病床を押すと入院の登録が、人を空いている病床に置くと移動の登録が開く（UC-023、UC-024）
 */
export function FloorPlan({
  rooms,
  unassigned,
  arrivals,
  now,
  date,
  matches,
  selectedId,
  onSelect,
  onAdmit,
}: {
  rooms: WardRoom[];
  /** 病床がまだ決まっていない人 */
  unassigned: WardMovement[];
  arrivals: WardMovement[];
  now: string;
  /** 見ている日。今日でなければ、人を動かせない */
  date: string;
  /** 探している患者。ほかの人は薄くする */
  matches: (patient: WardPatient["patient"]) => boolean;
  selectedId?: number;
  onSelect: (hospitalizationId: number) => void;
  onAdmit: (bed: string) => void;
}) {
  const [moving, setMoving] = useState<{ id: number; bed: string } | null>(null);
  const isToday = date === now.slice(0, 10);
  const freeBeds = new Set(
    rooms.flatMap(({ status: { room, patients } }) =>
      placeInBeds(room.bedCount, patients).flatMap((stay, index) => (stay ? [] : [bedValue(room, index)])),
    ),
  );
  const { held, holdable } = useHold<Person>({
    canDrop: (_, target) => freeBeds.has(target),
    onDrop: ({ hospitalizationId: id }, bed) => setMoving({ id, bed }),
  });
  const wards = Map.groupBy(rooms, ({ status }) => status.room.wardId);

  return (
    <div className={cn("flex flex-col gap-7", held && "cursor-grabbing select-none")}>
      {unassigned.length > 0 && (
        <section aria-label="病床が決まっていない人" className="rounded-xl bg-pending-soft px-4 py-3">
          <h3 className="mb-2 text-xs font-bold text-pending">
            病床が決まっていない人{isToday && "　空いている病床に置くと、そこに決められます"}
          </h3>
          <ul className="flex flex-wrap gap-2">
            {unassigned.map(({ hospitalizationId, patient, plannedOn }) => (
              <li key={hospitalizationId}>
                <button
                  type="button"
                  aria-pressed={hospitalizationId === selectedId}
                  className={cn(
                    "flex h-10 cursor-grab items-center gap-2 rounded-full bg-background pr-4 pl-1.5 shadow-raised outline-none focus-visible:ring-2 focus-visible:ring-ring",
                    hospitalizationId === selectedId && "ring-2 ring-primary",
                  )}
                  onClick={() => onSelect(hospitalizationId)}
                  {...(isToday && holdable({ hospitalizationId, name: patient.name }))}
                >
                  <Head />
                  <span className="font-bold">{patient.name}</span>
                  <span className="text-xs text-muted-foreground">
                    {plannedOn ? `${formatShortDate(plannedOn)} 入院` : "日付未定"}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}

      {[...wards.values()].map((wardRooms) => {
        const half = Math.ceil(wardRooms.length / 2);
        const row = (some: WardRoom[], isUpper: boolean) => (
          <div className={cn("flex", isUpper ? "items-end" : "items-start")}>
            {some.map((ward) => (
              <Room
                key={ward.status.room.id}
                {...ward}
                isUpper={isUpper}
                arrivals={arrivals}
                date={date}
                matches={matches}
                selectedId={selectedId}
                isMovable={isToday}
                held={held}
                holdable={holdable}
                onSelect={onSelect}
                onAdmit={onAdmit}
              />
            ))}
          </div>
        );
        const { wardName, status } = wardRooms[0];
        return (
          <section key={status.room.wardId} aria-label={`${wardName ?? "病棟"}の図`}>
            {wardName && <h3 className="mb-2 font-heading text-lg font-semibold">{wardName}</h3>}
            <div className="w-fit max-w-full overflow-x-auto pb-2">
              {row(wardRooms.slice(0, half), true)}
              <div className="flex h-13 min-w-full items-center justify-center bg-stone/8">
                <span className="flex h-9 items-center gap-2 rounded-lg bg-stone px-4 text-xs text-white">
                  <MonitorIcon className="size-4" aria-hidden />
                  ナースステーション
                </span>
              </div>
              {row(wardRooms.slice(half), false)}
            </div>
          </section>
        );
      })}

      <HeldItem held={held}>
        <span className="flex h-11 items-center gap-2 rounded-full bg-background pr-5 pl-2 font-bold shadow-2xl ring-2 ring-primary">
          <Head />
          {held?.item.name}
        </span>
      </HeldItem>
      {moving && <MoveDialog {...moving} now={now} onClose={() => setMoving(null)} />}
    </div>
  );
}

const bedValue = (room: WardRoom["status"]["room"], index: number) =>
  toBedValue({ wardId: room.wardId, roomId: room.id, bedPosition: index + 1 });

/** 置いた病床を入れて、登録の窓を開く。入院の前の人は入院の予定を、入院中の人は移動を決める */
function MoveDialog({ id, bed, now, onClose }: { id: number; bed: string; now: string; onClose: () => void }) {
  const { data } = useStay(id);
  if (!data) return null;
  const { hospitalization: stay } = data;
  return isInHospital(stay) ? (
    <TransferDialog stay={stay} now={now} bed={bed} onClose={onClose} />
  ) : (
    <AdmissionDialog today={now.slice(0, 10)} stay={stay} bed={bed} onClose={onClose} />
  );
}

function Room({
  status,
  isUpper,
  arrivals,
  date,
  matches,
  selectedId,
  isMovable,
  held,
  holdable,
  onSelect,
  onAdmit,
}: WardRoom & {
  /** 廊下の上側。戸は下に、枕は上に描く */
  isUpper: boolean;
  isMovable: boolean;
  held: ReturnType<typeof useHold<Person>>["held"];
  holdable: ReturnType<typeof useHold<Person>>["holdable"];
} & Pick<
    React.ComponentProps<typeof FloorPlan>,
    "arrivals" | "date" | "matches" | "selectedId" | "onSelect" | "onAdmit"
  >) {
  const { room, patients } = status;
  const beds = placeInBeds(room.bedCount, patients);
  // 入る予定の人は、病室までしか分からないので、空いている病床に順に添える
  const expected = arrivals.filter(({ toRoom }) => toRoom?.id === room.id);

  return (
    <section
      aria-label={`${room.name}の病床`}
      className={cn(
        "relative flex flex-none flex-col gap-2 border-3 border-stone/45 bg-background p-2.5 not-first:-ml-[3px]",
        isUpper ? "rounded-t-lg" : "flex-col-reverse rounded-b-lg",
      )}
    >
      <ul
        className="grid gap-2"
        style={{ gridTemplateColumns: `repeat(${Math.ceil(beds.length / (beds.length > 1 ? 2 : 1))}, 6.25rem)` }}
      >
        {beds.map((stay, index) => {
          const value = bedValue(room, index);
          const next = stay ? undefined : expected[beds.slice(0, index).filter((bed) => !bed).length];
          return (
            <li key={index}>
              {stay ? (
                <OccupiedBed
                  stay={stay}
                  date={date}
                  position={index + 1}
                  isDimmed={!matches(stay.patient)}
                  isSelected={stay.hospitalizationId === selectedId}
                  isLifted={held?.item.hospitalizationId === stay.hospitalizationId}
                  onClick={() => onSelect(stay.hospitalizationId)}
                  {...(isMovable && holdable({ hospitalizationId: stay.hospitalizationId, name: stay.patient.name }))}
                />
              ) : (
                <FreeBed
                  value={value}
                  position={index + 1}
                  next={next}
                  isReady={held !== null}
                  isOver={held?.over === value}
                  onClick={() => onAdmit(value)}
                />
              )}
            </li>
          );
        })}
      </ul>
      <h4 className="min-w-0 max-w-full pr-1">
        <RoomHeading status={status} isCompact />
      </h4>
      {/* 戸 */}
      <span
        aria-hidden
        className={cn("absolute right-4 h-[3px] w-9 bg-background", isUpper ? "-bottom-[3px]" : "-top-[3px]")}
      />
    </section>
  );
}

const BED =
  "relative flex h-21 w-25 flex-col overflow-hidden rounded-lg text-left outline-none transition-shadow focus-visible:ring-2 focus-visible:ring-ring";

function OccupiedBed({
  stay: { patient, alerts, plannedDischargeOn, daysUntilDischarge },
  date,
  position,
  isDimmed,
  isSelected,
  isLifted,
  ...props
}: {
  stay: WardPatient;
  date: string;
  position: number;
  isDimmed: boolean;
  isSelected: boolean;
  isLifted: boolean;
} & React.ComponentProps<"button">) {
  const warnings = [
    ...alerts.allergyNames.map((name) => `${name}アレルギー`),
    ...(alerts.hasInfection ? ["感染症"] : []),
  ];
  return (
    <button
      type="button"
      aria-pressed={isSelected}
      className={cn(
        BED,
        "cursor-grab bg-muted shadow-raised ring-1 ring-stone/15 hover:shadow-lg",
        isSelected && "ring-3 ring-primary",
        isDimmed && "opacity-30",
        isLifted && "opacity-30",
      )}
      {...props}
    >
      <span className="flex h-7.5 items-center justify-between px-1.5">
        <span className="w-4 text-center text-xs text-muted-foreground">{position}</span>
        <Head />
        <span className="flex w-4 justify-end">
          {warnings.length > 0 && (
            <span title={warnings.join("、")}>
              <TriangleAlertIcon className="size-4 text-problem" aria-label={warnings.join("、")} />
            </span>
          )}
        </span>
      </span>
      <span
        className={cn(
          "flex flex-1 flex-col justify-center rounded-t-lg bg-accent px-2",
          isSelected && "bg-primary text-primary-foreground",
        )}
      >
        <span className="truncate text-[0.8125rem] leading-tight font-bold">
          {patient.name.replace(/^(\S+)\s+/, "$1 ")}
        </span>
        <span className="flex items-center justify-between text-xs">
          <span className={isSelected ? "opacity-85" : "text-muted-foreground"}>
            {formatAge(patient.birthDate, date)} {patient.sex}
          </span>
          {plannedDischargeOn && (
            <span className="flex items-center gap-0.5 font-bold" title="退院予定">
              <DoorOpenIcon className="size-3.5" aria-label="退院予定" />
              {daysUntilDischarge === 0
                ? "今日"
                : `${Number(plannedDischargeOn.slice(5, 7))}/${Number(plannedDischargeOn.slice(8))}`}
            </span>
          )}
        </span>
      </span>
    </button>
  );
}

function FreeBed({
  value,
  position,
  next,
  isReady,
  isOver,
  onClick,
}: {
  value: string;
  position: number;
  /** 入る予定の人 */
  next?: WardMovement;
  /** だれかを持ち上げている間、置ける場所を目立たせる */
  isReady: boolean;
  isOver: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      data-drop={value}
      aria-label={next ? `病床 ${position}　${next.patient.name} が入る予定` : `病床 ${position}　空き。入院を登録`}
      className={cn(
        BED,
        "group/bed border border-dashed border-stone/35 text-muted-foreground hover:bg-secondary",
        isReady && "border-2 border-primary bg-secondary",
        isOver && "border-solid bg-accent shadow-lg",
      )}
      onClick={onClick}
    >
      <span className="h-7.5 px-1.5 pt-1.5 text-xs">{position}</span>
      <span className="flex flex-1 flex-col items-center justify-center rounded-t-lg border-t border-dashed border-stone/25 px-1 text-xs">
        {next ? (
          <>
            <span className="max-w-full truncate font-bold text-pending">{next.patient.name}</span>
            <span>{next.plannedOn ? `${formatShortDate(next.plannedOn)} 予定` : "日付未定"}</span>
          </>
        ) : (
          <>
            <PlusIcon
              className="hidden size-4 text-primary group-hover/bed:block group-focus-visible/bed:block"
              aria-hidden
            />
            <span className="group-hover/bed:hidden group-focus-visible/bed:hidden">空き</span>
          </>
        )}
      </span>
    </button>
  );
}

/** 枕の上の頭 */
function Head() {
  return (
    <span className="flex size-6 flex-none items-center justify-center rounded-full bg-primary/15 text-primary">
      <UserRoundIcon className="size-4" aria-hidden />
    </span>
  );
}
