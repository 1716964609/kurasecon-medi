"use client";

import { useRouter } from "next/navigation";
import { use } from "react";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { NotFoundMessage } from "@/components/not-found-message";
import { useFakeStore } from "@/fake/store";
import type { Ward } from "@/fake/types";
import { inpatientsOf } from "./stay";
import { WardMenu } from "./ward-menu";

type Current = "vitals" | "injections" | "need";
const PATHS = { vitals: "vitals", injections: "injections", need: "nursing-need" } as const;

/** 病棟ごとの作業の画面。左のメニューで病棟を替える */
export function withWard(
  current: Current,
  Screen: React.ComponentType<{
    ward: Ward;
    layout: (content: React.ReactNode, panel?: React.ReactNode) => React.ReactNode;
  }>,
) {
  return function WardWorkScreen({ params }: { params: Promise<{ wardId: string }> }) {
    const { wardId } = use(params);
    const { data } = useFakeStore();
    const router = useRouter();
    const ward = data.wards.find((w) => w.id === wardId);
    if (!ward) return <NotFoundMessage message="この病棟は見つかりません。" href="/wards" back="病棟に戻る" />;

    const layout = (content: React.ReactNode, panel?: React.ReactNode) => (
      <ListLayout
        title="病棟"
        menu={
          <>
            <WardMenu wardId={ward.id} current={current} />
            {data.wards.map((w) => (
              <ListMenuItem
                key={w.id}
                label={w.name}
                count={inpatientsOf(data, w.id).length}
                selected={w.id === ward.id}
                onSelect={() => router.push(`/wards/${w.id}/${PATHS[current]}`)}
              />
            ))}
          </>
        }
        panel={panel}
        panelLabel="選んだ投与"
      >
        {content}
      </ListLayout>
    );
    return <Screen key={ward.id} ward={ward} layout={layout} />;
  };
}
