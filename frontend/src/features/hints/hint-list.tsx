"use client";

import { useState } from "react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";
import { HINT_TONES, type HintView } from "./hint";
import { HintDialog } from "./hint-dialog";

/** 開かずに見せる数（NFR-054） */
const VISIBLE = 3;

const DOTS = { problem: "bg-problem", pending: "bg-pending", info: "bg-info" } as const;

/** 手がかりの一覧。重い順に届くので、並べ替えない（BR-407） */
export function HintList({ hints, canReassign }: { hints: HintView[]; canReassign?: boolean }) {
  const [openId, setOpenId] = useState<number | null>(null);
  const [showsAll, setShowsAll] = useState(false);
  const opened = hints.find(({ hint }) => hint.id === openId);
  const visible = showsAll ? hints : hints.slice(0, VISIBLE);

  return (
    <>
      <ul className="divide-y divide-border overflow-hidden rounded-lg bg-background">
        {visible.map((view) => (
          <li key={view.hint.id}>
            <button
              type="button"
              className="flex w-full gap-2.5 px-3 py-2 text-left outline-none hover:bg-secondary focus-visible:bg-secondary"
              onClick={() => setOpenId(view.hint.id)}
            >
              <span
                aria-hidden
                className={cn("mt-1.5 size-2 flex-none rounded-full", DOTS[HINT_TONES[view.hint.severity]])}
              />
              <span className="min-w-0">
                <span className="block text-[0.8125rem] font-medium">{view.itemName ?? view.hint.kind}</span>
                <span className="line-clamp-2 block text-xs text-muted-foreground">{view.hint.message}</span>
              </span>
            </button>
          </li>
        ))}
      </ul>
      {hints.length > VISIBLE && (
        <Button variant="ghost" size="xs" className="self-start" onClick={() => setShowsAll(!showsAll)}>
          {showsAll ? `${VISIBLE} 件だけにする` : `ほか ${hints.length - VISIBLE} 件を見る`}
        </Button>
      )}
      {opened && <HintDialog view={opened} canReassign={canReassign} onClose={() => setOpenId(null)} />}
    </>
  );
}
