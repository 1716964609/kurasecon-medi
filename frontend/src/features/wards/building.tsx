import { cn } from "@/lib/utils";
import type { WardOverviewQuery } from "@/gql/graphql";

type Overview = WardOverviewQuery["wardOverview"];

/** 点で描く病床の上限。これより多い病棟は、帯で描く */
const MAX_DOTS = 24;

/** 「3 階一般病棟」を、階と呼び名に分ける。階のない名前は、そのまま呼び名にする */
export function floorOf(name: string) {
  const [, floor, rest] = /^(\d+)\s*階\s*(.*)$/.exec(name) ?? [];
  return { floor: floor ? Number(floor) : undefined, label: (rest ?? name).replace(/\s*病棟$/, "") || name };
}

/** 病院の建物。上の階ほど上に描き、階を押すとその階の図を開く。四角は病床で、塗ってあるものに人がいる */
export function Building({
  overview: { wards, occupiedBeds, bedCount },
  selectedId,
  onSelect,
}: {
  overview: Overview;
  /** 建物全体を見ているときは null */
  selectedId: number | null;
  onSelect: (wardId: number | null) => void;
}) {
  const floors = wards
    .map((row) => ({ ...row, ...floorOf(row.ward.name) }))
    .toSorted((a, b) => (b.floor ?? -1) - (a.floor ?? -1));
  const face =
    "w-full text-left outline-none transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset";

  return (
    <div role="group" aria-label="病棟を選ぶ" className="mb-4">
      <button
        type="button"
        aria-pressed={selectedId === null}
        aria-label={`建物全体　${occupiedBeds}/${bedCount}床`}
        className={cn(
          face,
          "flex h-9 items-end justify-between bg-stone/85 px-7 pb-1.5 text-xs text-white [clip-path:polygon(9%_0,91%_0,100%_100%,0_100%)] hover:bg-stone",
          selectedId === null && "bg-stone font-bold",
        )}
        onClick={() => onSelect(null)}
      >
        全体
        <span>
          {occupiedBeds}/{bedCount}
        </span>
      </button>
      <div className="mx-1.5 divide-y-2 divide-stone/25 border-2 border-t-0 border-stone/25 bg-background">
        {floors.map(({ ward, floor, label, ...beds }) => (
          <button
            key={ward.id}
            type="button"
            aria-pressed={ward.id === selectedId}
            aria-label={`${ward.name}　${beds.occupiedBeds}/${beds.bedCount}床`}
            className={cn(
              face,
              "flex items-center gap-2 px-2 py-1.5 hover:bg-secondary",
              ward.id === selectedId && "bg-row-selected hover:bg-row-selected",
            )}
            onClick={() => onSelect(ward.id)}
          >
            {floor && <span className="w-5 text-center font-heading text-lg leading-none font-bold">{floor}</span>}
            <span className="min-w-0 flex-1">
              <span className="flex items-baseline justify-between gap-1 text-xs">
                <span className={cn("truncate", ward.id === selectedId && "font-bold")}>{label}</span>
                <span className="text-muted-foreground">
                  {beds.occupiedBeds}/{beds.bedCount}
                </span>
              </span>
              <Beds {...beds} />
            </span>
          </button>
        ))}
      </div>
      <div className="h-1 rounded-full bg-stone/40" />
    </div>
  );
}

function Beds({ occupiedBeds, bedCount }: { occupiedBeds: number; bedCount: number }) {
  if (bedCount > MAX_DOTS) {
    return (
      <span className="mt-1 block h-1.5 overflow-hidden rounded-full bg-stone/15">
        <span
          className="block h-full bg-primary"
          style={{ width: `${Math.min(100, (occupiedBeds / bedCount) * 100)}%` }}
        />
      </span>
    );
  }
  return (
    <span className="mt-1 flex flex-wrap gap-0.5">
      {Array.from({ length: Math.max(bedCount, occupiedBeds) }, (_, index) => (
        <span
          key={index}
          className={cn(
            "h-2 w-2.5 rounded-[2px]",
            index < occupiedBeds ? "bg-primary" : "bg-background ring-1 ring-stone/30 ring-inset",
          )}
        />
      ))}
    </span>
  );
}
