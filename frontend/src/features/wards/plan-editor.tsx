"use client";

import { MonitorIcon, MoveDiagonal2Icon, PlusIcon } from "lucide-react";
import { useState } from "react";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { useWidth } from "@/lib/use-width";
import { cn } from "@/lib/utils";
import {
  autoPlan,
  freeSpot,
  MAX_LABEL,
  MAX_SIDE,
  MIN_SIDE,
  problemsOf,
  roomKey,
  roomSize,
  toPlan,
  type Plan,
  type PlanItem,
  type WardPlan,
} from "./plan";
import type { WardRoom } from "./room-list";

const SAVE = graphql(`
  mutation SaveWardPlan($wardId: Long!, $version: Int!, $input: WardPlanInput!) {
    saveWardPlan(wardId: $wardId, version: $version, input: $input) {
      version
    }
  }
`);

const DELETE = graphql(`
  mutation DeleteWardPlan($wardId: Long!, $version: Int!) {
    deleteWardPlan(wardId: $wardId, version: $version)
  }
`);

/** 升目の大きさ（px）。幅に合わせて変え、この間に収める */
const MIN_CELL = 18;
const MAX_CELL = 40;

const ARROWS: Record<string, [number, number]> = {
  ArrowLeft: [-1, 0],
  ArrowRight: [1, 0],
  ArrowUp: [0, -1],
  ArrowDown: [0, 1],
};

type Grip = { key: string; isSizing: boolean; startX: number; startY: number; origin: PlanItem };

/** 病棟の配置図を作る（UC-001）。方眼の上で、病室や設備を引いて動かす。矢印のキーでも動かせる */
export function PlanEditor({
  wardId,
  rooms,
  saved,
  onClose,
}: {
  wardId: number;
  rooms: WardRoom[];
  /** 前に作った配置図。なければ、いまの自動の並びから始める */
  saved: WardPlan | null;
  onClose: () => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit, clear } = useSubmit();
  const [plan, setPlan] = useState<Plan>(() => (saved ? toPlan(saved) : autoPlan(rooms)));
  const [selectedKey, setSelectedKey] = useState<string | null>(null);
  const [grip, setGrip] = useState<Grip | null>(null);
  const [added, setAdded] = useState(0);
  const [ref, width] = useWidth();

  const cell = Math.max(MIN_CELL, Math.min(MAX_CELL, Math.floor(width / plan.columns)));
  const roomOf = new Map(rooms.map(({ status: { room } }) => [room.id, room]));
  const nameOf = ({ kind, roomId, label }: PlanItem) =>
    kind === "病室" ? (roomOf.get(roomId!)?.name ?? "病室") : label || (kind === "その他" ? "名前のない場所" : kind);
  const problems = problemsOf(plan, nameOf);
  const selected = plan.items.find(({ key }) => key === selectedKey);
  const unplaced = rooms.filter(({ status }) => !plan.items.some(({ roomId }) => roomId === status.room.id));

  const edit = (next: Partial<Plan>) => {
    clear();
    setPlan({ ...plan, ...next });
  };
  const change = (key: string, next: Partial<PlanItem>) =>
    edit({ items: plan.items.map((item) => (item.key === key ? { ...item, ...next } : item)) });
  const moveBy = (item: PlanItem, dx: number, dy: number) =>
    change(item.key, {
      x: clamp(item.x + dx, 0, plan.columns - item.width),
      y: clamp(item.y + dy, 0, plan.rows - item.height),
    });
  const sizeBy = (item: PlanItem, dx: number, dy: number) =>
    change(item.key, {
      width: clamp(item.width + dx, 1, plan.columns - item.x),
      height: clamp(item.height + dy, 1, plan.rows - item.y),
    });
  const add = (item: Pick<PlanItem, "key" | "kind" | "roomId" | "label">, size: { width: number; height: number }) => {
    edit({ items: [...plan.items, { ...item, ...size, ...freeSpot(plan, size) }] });
    setSelectedKey(item.key);
  };
  const addPlace = (kind: "ナースステーション" | "その他") => {
    setAdded(added + 1);
    add({ key: `added-${added}`, kind, roomId: null, label: null }, { width: 3, height: kind === "その他" ? 2 : 1 });
  };

  const gripOf = (item: PlanItem, isSizing: boolean) => ({
    onPointerDown: (event: React.PointerEvent<HTMLElement>) => {
      if (event.button !== 0) return;
      event.stopPropagation();
      event.currentTarget.setPointerCapture(event.pointerId);
      setSelectedKey(item.key);
      setGrip({ key: item.key, isSizing, startX: event.clientX, startY: event.clientY, origin: item });
    },
    onPointerMove: (event: React.PointerEvent) => {
      if (grip?.key !== item.key || grip.isSizing !== isSizing) return;
      const dx = Math.round((event.clientX - grip.startX) / cell);
      const dy = Math.round((event.clientY - grip.startY) / cell);
      (isSizing ? sizeBy : moveBy)(grip.origin, dx, dy);
    },
    onPointerUp: () => setGrip(null),
    onPointerCancel: () => setGrip(null),
  });

  const save = () =>
    submit(async () => {
      await act(SAVE, {
        wardId,
        version: saved?.version ?? 0,
        input: {
          columns: plan.columns,
          rows: plan.rows,
          items: plan.items.map(({ kind, roomId, label, x, y, width, height }) => ({
            kind,
            roomId,
            label: label?.trim() || null,
            x,
            y,
            width,
            height,
          })),
        },
      });
      onClose();
    });

  return (
    <div className="flex flex-col gap-4">
      <p className="text-muted-foreground">
        四角を引いて動かし、右下の角で大きさを変えます。選んでから矢印のキーで動かし、Shift
        を押しながらで大きさを変えることもできます。
      </p>
      <div className="flex flex-wrap items-end gap-x-5 gap-y-3">
        <Side label="横の升目" value={plan.columns} onChange={(columns) => edit({ columns })} />
        <Side label="縦の升目" value={plan.rows} onChange={(rows) => edit({ rows })} />
        <div className="flex flex-wrap gap-2">
          <Button variant="secondary" size="sm" onClick={() => addPlace("ナースステーション")}>
            <PlusIcon data-icon="inline-start" aria-hidden />
            ナースステーション
          </Button>
          <Button variant="secondary" size="sm" onClick={() => addPlace("その他")}>
            <PlusIcon data-icon="inline-start" aria-hidden />
            階段、デイルームなど
          </Button>
        </div>
      </div>

      {unplaced.length > 0 && (
        <section aria-label="配置していない病室" className="flex flex-wrap items-center gap-2">
          <h3 className="text-xs font-bold text-pending">配置していない病室</h3>
          {unplaced.map(({ status: { room } }) => (
            <Button
              key={room.id}
              variant="secondary"
              size="xs"
              onClick={() =>
                add({ key: roomKey(room.id), kind: "病室", roomId: room.id, label: null }, roomSize(room.bedCount))
              }
            >
              {room.name} を置く
            </Button>
          ))}
        </section>
      )}

      <div ref={ref} className="overflow-x-auto">
        <div
          role="group"
          aria-label="配置図"
          className="relative touch-pan-x rounded-sm bg-background shadow-raised"
          style={{
            width: plan.columns * cell,
            height: plan.rows * cell,
            backgroundImage:
              "linear-gradient(var(--rule) 1px, transparent 1px), linear-gradient(90deg, var(--rule) 1px, transparent 1px)",
            backgroundSize: `${cell}px ${cell}px`,
          }}
          onPointerDown={() => setSelectedKey(null)}
        >
          {plan.items.map((item) => {
            const isSelected = item.key === selectedKey;
            const isWrong = problems.keys.has(item.key);
            return (
              <div
                key={item.key}
                className="absolute"
                style={{
                  left: item.x * cell,
                  top: item.y * cell,
                  width: item.width * cell,
                  height: item.height * cell,
                  zIndex: isSelected ? 1 : undefined,
                }}
              >
                <button
                  type="button"
                  aria-pressed={isSelected}
                  aria-label={`${nameOf(item)}　横 ${item.width}、縦 ${item.height}`}
                  className={cn(
                    "flex size-full touch-none items-center justify-center gap-1.5 overflow-hidden rounded-sm border-2 px-1 text-sm font-bold outline-none focus-visible:ring-2 focus-visible:ring-ring",
                    grip?.key === item.key ? "cursor-grabbing shadow-xl" : "cursor-grab",
                    item.kind === "病室" && "border-stone/45 bg-background",
                    item.kind === "ナースステーション" && "border-stone bg-stone text-xs text-white",
                    item.kind === "その他" && "border-stone/30 bg-muted text-xs text-muted-foreground",
                    isSelected && "border-primary ring-2 ring-primary/35",
                    isWrong && "border-problem-strong bg-problem-soft text-problem",
                  )}
                  onKeyDown={(event) => {
                    const arrow = ARROWS[event.key];
                    if (!arrow) return;
                    event.preventDefault();
                    (event.shiftKey ? sizeBy : moveBy)(item, ...arrow);
                  }}
                  onFocus={() => setSelectedKey(item.key)}
                  {...gripOf(item, false)}
                >
                  {item.kind === "ナースステーション" && <MonitorIcon className="size-4 flex-none" aria-hidden />}
                  <span className="truncate">{nameOf(item)}</span>
                </button>
                {isSelected && (
                  <span
                    aria-hidden
                    className="absolute -right-2 -bottom-2 flex size-6 cursor-nwse-resize touch-none items-center justify-center rounded-full bg-primary text-primary-foreground shadow-raised"
                    {...gripOf(item, true)}
                  >
                    <MoveDiagonal2Icon className="size-3.5" />
                  </span>
                )}
              </div>
            );
          })}
        </div>
      </div>

      {selected && (
        <div className="flex flex-wrap items-center gap-3">
          {selected.kind === "病室" ? (
            <span className="font-bold">{nameOf(selected)}</span>
          ) : (
            <Input
              aria-label="場所の名前"
              placeholder={selected.kind === "その他" ? "例：階段、エレベーター、デイルーム" : "ナースステーション"}
              maxLength={MAX_LABEL}
              className="w-72 bg-background"
              value={selected.label ?? ""}
              onChange={(event) => change(selected.key, { label: event.target.value })}
            />
          )}
          <Button
            variant="ghost"
            size="sm"
            onClick={() => edit({ items: plan.items.filter(({ key }) => key !== selected.key) })}
          >
            図から外す
          </Button>
        </div>
      )}

      {problems.messages.length > 0 && (
        <ul role="status" className="text-problem">
          {[...new Set(problems.messages)].map((message) => (
            <li key={message}>{message}</li>
          ))}
        </ul>
      )}
      <Refusal reasons={reasons} />
      <div className="flex flex-wrap gap-2.5">
        <Button disabled={isSending || problems.messages.length > 0} onClick={save}>
          保存
        </Button>
        <Button variant="secondary" onClick={onClose}>
          やめる
        </Button>
        {saved && (
          <Button
            variant="ghost"
            className="ml-auto"
            disabled={isSending}
            onClick={() =>
              submit(async () => {
                await act(DELETE, { wardId, version: saved.version });
                onClose();
              })
            }
          >
            自動の並びに戻す
          </Button>
        )}
      </div>
    </div>
  );
}

const clamp = (value: number, min: number, max: number) => Math.max(min, Math.min(max, value));

function Side({ label, value, onChange }: { label: string; value: number; onChange: (value: number) => void }) {
  return (
    <label className="flex items-center gap-2">
      <span className="text-xs text-muted-foreground">{label}</span>
      <Input
        type="number"
        min={MIN_SIDE}
        max={MAX_SIDE}
        className="w-20 bg-background"
        value={value}
        onChange={(event) => {
          const next = Math.round(Number(event.target.value));
          if (next >= MIN_SIDE && next <= MAX_SIDE) onChange(next);
        }}
      />
    </label>
  );
}
