"use client";

import { ChevronLeftIcon, ChevronRightIcon, PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import { addDays, formatDate, formatShortDate } from "@/lib/format";
import { useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { useUrlFilters } from "@/lib/use-url-filters";
import { cn } from "@/lib/utils";
import { AdmissionDialog } from "./admission-dialog";
import { toBedValue } from "./bed";
import { BedMap } from "./bed-map";
import { RoomList, type WardRoom } from "./room-list";
import { StayPanel } from "./stay-panel";
import { WardMenu } from "./ward-menu";
import { useWardOverview, useWardStatus, type WardMovement, type WardStatus } from "./ward-status";

const DISCHARGED = graphql(`
  query DischargedPatients($wardId: Long) {
    patientList(category: "退院済み", wardId: $wardId, limit: 100) {
      hospitalization {
        hospitalization {
          id
          dischargedOn
        }
        ward {
          name
        }
        room {
          name
        }
      }
      patient {
        patient {
          id
          patientNumber
          name
          kana
          sex
        }
      }
    }
  }
`);

const VIEWS = ["入院中", "病床未割当", "入室予定", "退室予定", "退院済"] as const;
const ALL_WARDS = "all";

/** 入院中のほかの一覧の 1 行 */
type MovementRow = {
  id: string;
  hospitalizationId: number;
  patient: WardMovement["patient"];
  kind: string;
  on: string | null;
  from: string;
  to: string;
};

/** S13 病棟（UC-023～026、UC-048、UC-077） */
export function WardScreen() {
  const now = useNow();
  return now && <Wards now={now} />;
}

function Wards({ now }: { now: string }) {
  const { params, setParam } = useUrlFilters();
  // 氏名は個人情報なので URL に入れない（NFR-030）
  const [keyword, setKeyword] = useState("");
  const [admitting, setAdmitting] = useState<{ bed?: string } | null>(null);

  const today = now.slice(0, 10);
  const date = params.get("date") ?? today;
  const overview = useWardOverview(date);
  const isAll = params.get("ward") === ALL_WARDS;
  const current =
    overview.data?.wards.find(({ ward }) => String(ward.id) === params.get("ward")) ?? overview.data?.wards[0];
  const wardId = isAll ? null : (current?.ward.id ?? null);
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const layout = params.get("layout") === "map" ? "病床マップ" : "リスト";
  const status = useWardStatus(date, wardId);
  const { data: discharged } = useData(DISCHARGED, { wardId });
  const selectedId = Number(params.get("selected")) || undefined;

  const matches = ({ patientNumber, name, kana }: WardMovement["patient"]) =>
    matchesSearch(keyword, patientNumber, name, kana);
  const rows: Record<(typeof VIEWS)[number], MovementRow[]> = {
    入院中: [],
    病床未割当: toRows(status.data?.unassigned),
    入室予定: toRows(status.data?.arrivals),
    退室予定: toRows(status.data?.departures),
    退院済: (discharged?.patientList ?? []).flatMap(({ patient: { patient }, hospitalization: stay }) =>
      stay
        ? [
            {
              id: String(stay.hospitalization.id),
              hospitalizationId: stay.hospitalization.id,
              patient,
              kind: "退院",
              on: stay.hospitalization.dischargedOn,
              from: placeOf(stay.ward, stay.room),
              to: "―",
            },
          ]
        : [],
    ),
  };
  const shown = rows[view].filter((row) => matches(row.patient));
  const select = (id: number) => setParam("selected", String(id));
  const moveTo = (next: string) => setParam("date", next === today ? null : next);

  const countOf = (label: (typeof VIEWS)[number]) =>
    label === "入院中" ? (isAll ? overview.data?.occupiedBeds : current?.occupiedBeds) : rows[label].length;

  return (
    <ListLayout
      title="病棟"
      panelLabel="選んだ患者"
      menu={
        <>
          <WardMenu wardId={current?.ward.id} current="list" />
          {VIEWS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={status.data && countOf(label)}
              selected={view === label}
              onSelect={() => setParam("view", label)}
            />
          ))}
        </>
      }
      filters={
        <Input
          type="search"
          aria-label="患者を探す"
          placeholder="患者番号、氏名"
          className="bg-background"
          value={keyword}
          onChange={(event) => setKeyword(event.target.value)}
        />
      }
      panel={
        selectedId ? (
          <StayPanel key={selectedId} id={selectedId} now={now} onRemoved={() => setParam("selected", null)} />
        ) : (
          <p className="px-1 text-muted-foreground">一覧から患者を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle
        title={isAll ? "すべての病棟" : (current?.ward.name ?? "病棟")}
        note={isAll ? undefined : current?.ward.wardType}
      >
        {view === "入院中" && (
          <Chips
            label="見せ方"
            options={["リスト", "病床マップ"] as const}
            value={layout}
            onChange={(value) => setParam("layout", value === "病床マップ" ? "map" : null)}
          />
        )}
        <Button
          className="font-bold"
          onClick={() => setAdmitting(wardId ? { bed: toBedValue({ wardId, roomId: null, bedPosition: null }) } : {})}
        >
          <PlusIcon data-icon="inline-start" aria-hidden />
          入院を登録
        </Button>
      </ScreenTitle>

      <div className="mb-5 flex flex-wrap items-center gap-2.5">
        {overview.data && (
          <WardCard
            name="すべての病棟"
            occupiedBeds={overview.data.occupiedBeds}
            bedCount={overview.data.bedCount}
            rate={overview.data.occupancyRate}
            isSelected={isAll}
            onSelect={() => setParam("ward", ALL_WARDS)}
          />
        )}
        {overview.data?.wards.map(({ ward, ...occupancy }) => (
          <WardCard
            key={ward.id}
            name={ward.name}
            {...occupancy}
            isSelected={ward.id === wardId}
            onSelect={() => setParam("ward", String(ward.id))}
          />
        ))}
        <div className="ml-auto flex items-center gap-1">
          <Button variant="ghost" size="icon-sm" aria-label="前の日" onClick={() => moveTo(addDays(date, -1))}>
            <ChevronLeftIcon />
          </Button>
          <Input
            type="date"
            aria-label="見る日"
            className="w-38"
            value={date}
            onChange={(event) => event.target.value && moveTo(event.target.value)}
          />
          <Button variant="ghost" size="icon-sm" aria-label="次の日" onClick={() => moveTo(addDays(date, 1))}>
            <ChevronRightIcon />
          </Button>
          <Button variant="secondary" size="sm" disabled={date === today} onClick={() => moveTo(today)}>
            今日
          </Button>
        </div>
      </div>
      {date !== today && view === "入院中" && (
        <Notice tone="info" className="mb-4">
          {formatDate(date)} の{date > today ? "見込みです。入院、移動、退院の予定を当てはめています。" : "状況です。"}
        </Notice>
      )}

      <Loaded query={overview.error ? { ...overview, data: undefined } : status}>
        {(data) => {
          if (view !== "入院中") {
            return (
              <DataTable
                rows={shown}
                title={(row) => row.patient.name}
                titleHeader="患者"
                detail={({ patient }) => `${patient.patientNumber}　${patient.sex}`}
                selectedId={shown.find((row) => row.hospitalizationId === selectedId)?.id}
                onSelect={(id) => select(shown.find((row) => row.id === id)!.hospitalizationId)}
                empty={`${view}の患者はいません。`}
                columns={[
                  { header: "内容", width: "w-22", cell: (row) => row.kind },
                  { header: "日付", width: "w-22", cell: (row) => (row.on ? formatShortDate(row.on) : "未定") },
                  { header: "今の病室", width: "w-40", wrap: true, cell: (row) => row.from },
                  { header: "行き先", width: "w-40", wrap: true, cell: (row) => row.to },
                ]}
              />
            );
          }
          const rooms = roomsOf(data, isAll);
          return layout === "病床マップ" ? (
            <BedMap
              rooms={rooms}
              arrivals={data.arrivals}
              selectedId={selectedId}
              onSelect={select}
              onAdmit={(bed) => setAdmitting({ bed })}
            />
          ) : (
            <RoomList rooms={rooms} date={date} matches={matches} selectedId={selectedId} onSelect={select} />
          );
        }}
      </Loaded>
      {admitting && (
        <AdmissionDialog today={today} {...admitting} onClose={() => setAdmitting(null)} onSaved={select} />
      )}
    </ListLayout>
  );
}

const roomsOf = ({ wards }: WardStatus, isAll: boolean): WardRoom[] =>
  wards.flatMap(({ occupancy, rooms }) =>
    rooms.map((status) => ({ wardName: isAll ? occupancy.ward.name : undefined, status })),
  );

const placeOf = (ward: { name: string } | null, room: { name: string } | null) =>
  ward ? `${ward.name} ${room?.name ?? "（病室は未定）"}` : "―";

const toRows = (movements: WardMovement[] = []): MovementRow[] =>
  movements.map((movement) => ({
    id: `${movement.kind}-${movement.hospitalizationId}-${movement.plannedOn}-${movement.toRoom?.id}`,
    hospitalizationId: movement.hospitalizationId,
    patient: movement.patient,
    kind: movement.kind,
    on: movement.plannedOn,
    from: placeOf(movement.fromWard, movement.fromRoom),
    to: placeOf(movement.toWard, movement.toRoom),
  }));

/** 病棟を選ぶ札。使っている病床の数と空きを出す（UC-077 の手順 2） */
function WardCard({
  name,
  occupiedBeds,
  bedCount,
  rate,
  isSelected,
  onSelect,
}: {
  name: string;
  occupiedBeds: number;
  bedCount: number;
  /** すべての病棟の稼働率（BR-247） */
  rate?: string | null;
  isSelected: boolean;
  onSelect: () => void;
}) {
  return (
    <button
      type="button"
      aria-pressed={isSelected}
      className={cn(
        "flex flex-col rounded-lg bg-muted px-4 py-2 text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
        isSelected && "bg-accent text-accent-foreground hover:bg-accent",
      )}
      onClick={onSelect}
    >
      <span className="text-xs">{name}</span>
      <span>
        <strong className="text-lg">{occupiedBeds}</strong>/{bedCount}床
        <span className="ml-2.5 text-xs">
          空き{bedCount - occupiedBeds}
          {rate && `　稼働率 ${rate}%`}
        </span>
      </span>
    </button>
  );
}
