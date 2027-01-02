"use client";

import { ChevronLeftIcon, ChevronRightIcon, PlusIcon } from "lucide-react";
import { useEffect, useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { PatientSearchBox } from "@/components/layout/patient-search-box";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import { addDays, formatDate, formatShortDate } from "@/lib/format";
import { useCan } from "@/features/settings/permissions";
import { useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { useUrlFilters } from "@/lib/use-url-filters";
import { AdmissionDialog } from "./admission-dialog";
import { toBedValue } from "./bed";
import { Building } from "./building";
import { FloorPlan } from "./floor-plan";
import { readLastWard, rememberWard } from "./last-ward";
import { useWardPlan } from "./plan";
import { PlanEditor } from "./plan-editor";
import { RoomList, type WardRoom } from "./room-list";
import { StayPanel } from "./stay-panel";
import { WardMenu } from "./ward-menu";
import { useWardOverview, useWardStatus, type WardMovement, type WardStatus } from "./ward-status";
import { WardToday } from "./ward-today";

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
  const [lastWard] = useState(readLastWard);
  const wardById = (id: string | null) => overview.data?.wards.find(({ ward }) => String(ward.id) === id);
  const current = wardById(params.get("ward")) ?? wardById(lastWard) ?? overview.data?.wards[0];
  const wardId = isAll ? null : (current?.ward.id ?? null);
  useEffect(() => {
    if (wardId !== null) rememberWard(wardId);
  }, [wardId]);
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const layout = params.get("layout") === "list" ? "一覧" : "病室の図";
  const status = useWardStatus(date, wardId);
  const plan = useWardPlan(wardId, date).data?.wardPlan ?? null;
  const canArrange =
    useCan("マスター編集") && wardId !== null && date === today && view === "入院中" && layout === "病室の図";
  /** 配置を変えている病棟 */
  const [arranging, setArranging] = useState<number | null>(null);
  const isArranging = canArrange && arranging === wardId;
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

  const occupancy = isAll ? overview.data : current;
  const rate = isAll && overview.data?.occupancyRate;

  return (
    <ListLayout
      title="病棟"
      panelLabel="選んだ患者"
      menu={
        <>
          {overview.data && (
            <Building
              overview={overview.data}
              selectedId={wardId}
              onSelect={(id) => setParam("ward", id === null ? ALL_WARDS : String(id))}
            />
          )}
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
      search={<PatientSearchBox value={keyword} onChange={setKeyword} />}
      panel={
        selectedId ? (
          <StayPanel key={selectedId} id={selectedId} now={now} onRemoved={() => setParam("selected", null)} />
        ) : (
          <EmptyPanel>一覧から患者を選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      {!isAll && current && date === today && <WardToday ward={current.ward} today={today} status={status.data} />}
      <ScreenTitle
        title={isAll ? "すべての病棟" : `${current?.ward.name ?? "病棟"}${isArranging ? " の配置" : ""}`}
        note={
          occupancy &&
          [`${occupancy.occupiedBeds}/${occupancy.bedCount}床`, rate && `稼働率 ${rate}%`].filter(Boolean).join("　")
        }
      >
        {/* 配置を変えている間は、ほかの操作を出さない */}
        {!isArranging && (
          <>
            <div className="flex items-center gap-1">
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
            {view === "入院中" && (
              <Chips
                label="見せ方"
                options={["病室の図", "一覧"] as const}
                value={layout}
                onChange={(value) => setParam("layout", value === "一覧" ? "list" : null)}
              />
            )}
            <Button
              className="font-bold"
              onClick={() =>
                setAdmitting(wardId ? { bed: toBedValue({ wardId, roomId: null, bedPosition: null }) } : {})
              }
            >
              <PlusIcon data-icon="inline-start" aria-hidden />
              入院を登録
            </Button>
          </>
        )}
      </ScreenTitle>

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
                number={({ patient }) => patient.patientNumber}
                detail={({ patient }) => patient.sex}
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
          if (isArranging) {
            return (
              <PlanEditor key={wardId} wardId={wardId} rooms={rooms} saved={plan} onClose={() => setArranging(null)} />
            );
          }
          return layout === "病室の図" ? (
            <FloorPlan
              rooms={rooms}
              plan={plan}
              unassigned={data.unassigned}
              arrivals={data.arrivals}
              now={now}
              date={date}
              matches={matches}
              selectedId={selectedId}
              onSelect={select}
              onAdmit={(bed) => setAdmitting({ bed })}
              onArrange={canArrange ? () => setArranging(wardId) : undefined}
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
