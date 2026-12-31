"use client";

import { ChevronLeftIcon, ChevronRightIcon, PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import type { Hospitalization } from "@/fake/types";
import { addDays, formatAge, formatDate, formatShortDate } from "@/lib/format";
import { matchesSearch } from "@/lib/search";
import { useUrlFilters } from "@/lib/use-url-filters";
import { cn } from "@/lib/utils";
import { BedMap } from "./bed-map";
import { RoomList } from "./room-list";
import { occupancyOf, plansOf, roomViews, type PlanRow } from "./rooms";
import { roomLabel, wardOf } from "./stay";
import { StayDialog, type StayTarget } from "./stay-dialog";
import { StayPanel } from "./stay-panel";
import { WardMenu } from "./ward-menu";

const VIEWS = ["入院中", "病床未割当", "入室予定", "退室予定", "退院済"] as const;
const ALL_WARDS = "all";

/** S13 病棟（UC-023～026、UC-077） */
export function WardScreen() {
  const { data } = useFakeStore();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [target, setTarget] = useState<StayTarget | null>(null);

  const today = data.now.slice(0, 10);
  const date = params.get("date") ?? today;
  const isAll = params.get("ward") === ALL_WARDS;
  const ward = data.wards.find((w) => w.id === params.get("ward")) ?? data.wards[0];
  const wardId = isAll ? undefined : ward.id;
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const layout = params.get("layout") === "map" ? "病床マップ" : "リスト";

  const patientOf = (stay: Hospitalization) => data.patients.find((p) => p.id === stay.patientId)!;
  const matches = (stay: Hospitalization) => {
    const { patientNumber, name, kana } = patientOf(stay);
    return matchesSearch(keyword, patientNumber, name, kana);
  };

  const allViews = roomViews(data, date);
  const views = allViews.filter((v) => isAll || v.room.wardId === ward.id);
  const shown = views.map((v) => ({ ...v, stays: v.stays.filter(({ stay }) => matches(stay)) }));
  const plans = plansOf(data, wardId);
  const discharged = data.hospitalizations
    .filter((h) => h.status === "退院済" && (isAll || wardOf(data, h)?.id === ward.id))
    .map((stay): PlanRow => ({ id: stay.id, stay, kind: "退院", on: stay.dischargedOn, from: stay.roomId }));
  const rows = (view === "退院済" ? discharged : view === "入院中" ? [] : plans[view]).filter((row) =>
    matches(row.stay),
  );
  const count = { ...plans, 入院中: views.flatMap((v) => v.stays), 退院済: discharged };
  const selected = data.hospitalizations.find((h) => h.id === params.get("selected"));

  const moveTo = (next: string) => setParam("date", next === today ? null : next);
  const placeOf = (roomId?: string) => {
    const room = data.rooms.find((r) => r.id === roomId);
    return room ? roomLabel(data, room) : "―";
  };

  return (
    <ListLayout
      title="病棟"
      panelLabel="選んだ患者"
      menu={
        <>
          <WardMenu wardId={ward.id} current="list" />
          {VIEWS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={count[label].length}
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
        <StayPanel key={selected?.id} stay={selected} patient={selected && patientOf(selected)} onOpen={setTarget} />
      }
    >
      <ScreenTitle title={isAll ? "すべての病棟" : ward.name} note={isAll ? undefined : ward.type}>
        {view === "入院中" && (
          <Chips
            label="見せ方"
            options={["リスト", "病床マップ"] as const}
            value={layout}
            onChange={(value) => setParam("layout", value === "病床マップ" ? "map" : null)}
          />
        )}
        <Button className="font-bold" onClick={() => setTarget({ kind: "入院" })}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          入院を登録
        </Button>
      </ScreenTitle>

      <div className="mb-5 flex flex-wrap items-center gap-2.5">
        <WardCard
          name="すべての病棟"
          {...occupancyOf(allViews)}
          isSelected={isAll}
          onSelect={() => setParam("ward", ALL_WARDS)}
        />
        {data.wards.map((w) => (
          <WardCard
            key={w.id}
            name={w.name}
            {...occupancyOf(allViews.filter((v) => v.room.wardId === w.id))}
            isSelected={!isAll && w.id === ward.id}
            onSelect={() => setParam("ward", w.id)}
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

      {view !== "入院中" ? (
        <DataTable
          rows={rows}
          title={(row) => patientOf(row.stay).name}
          titleHeader="患者"
          detail={(row) => {
            const patient = patientOf(row.stay);
            return `${patient.patientNumber}　${formatAge(patient.birthDate, today)} ${patient.sex}`;
          }}
          selectedId={rows.find((row) => row.stay.id === selected?.id)?.id}
          onSelect={(id) => setParam("selected", rows.find((row) => row.id === id)!.stay.id)}
          empty={`${view}の患者はいません。`}
          columns={[
            { header: "内容", width: "w-28", cell: (row) => row.kind },
            { header: "日付", width: "w-24", cell: (row) => (row.on ? formatShortDate(row.on) : "未定") },
            { header: "今の病室", width: "w-36", cell: (row) => placeOf(row.from) },
            { header: "行き先", width: "w-36", cell: (row) => placeOf(row.to) },
            {
              header: "診療科と担当医",
              width: "w-44",
              cell: ({ stay }) => `${stay.department}　${stay.doctor}`,
            },
          ]}
        />
      ) : layout === "病床マップ" ? (
        <BedMap
          views={views}
          date={date}
          showsWard={isAll}
          selectedId={selected?.id}
          onSelect={(id) => setParam("selected", id)}
          onAdmit={(bed) => setTarget({ kind: "入院", bed })}
        />
      ) : (
        <RoomList
          views={shown}
          date={date}
          showsWard={isAll}
          selectedId={selected?.id}
          onSelect={(id) => setParam("selected", id)}
        />
      )}
      <StayDialog target={target} onClose={() => setTarget(null)} />
    </ListLayout>
  );
}

/** 病棟を選ぶ札。使っている病床の数と空きを出す（UC-077 の手順 2） */
function WardCard({
  name,
  used,
  total,
  rate,
  isSelected,
  onSelect,
}: {
  name: string;
  used: number;
  total: number;
  rate: number;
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
        <strong className="text-lg">{used}</strong>/{total}床
        <span className="ml-2.5 text-xs">
          空き{total - used}　{rate}%
        </span>
      </span>
    </button>
  );
}
