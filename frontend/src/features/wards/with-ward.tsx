"use client";

import { useRouter } from "next/navigation";
import { use } from "react";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { Loaded } from "@/components/loaded";
import { NotFoundMessage } from "@/components/not-found-message";
import type { WardOverviewQuery } from "@/gql/graphql";
import { useNow } from "@/lib/use-now";
import { WardMenu } from "./ward-menu";
import { useWardOverview } from "./ward-status";

const PATHS = { vitals: "vitals", injections: "injections", need: "nursing-need" } as const;

type Overview = WardOverviewQuery["wardOverview"];
export type WardScreenProps = {
  ward: Overview["wards"][number]["ward"];
  now: string;
  /** 左のメニューと、右の操作の欄を付ける */
  layout: (content: React.ReactNode, panel?: React.ReactNode) => React.ReactNode;
};

/** 病棟ごとの作業の画面。左のメニューで病棟を替える */
export function withWard(current: keyof typeof PATHS, Screen: React.ComponentType<WardScreenProps>) {
  return function WardWorkScreen({ params }: { params: Promise<{ wardId: string }> }) {
    const { wardId } = use(params);
    const now = useNow();
    return now && <WardLoader wardId={Number(wardId)} now={now} current={current} Screen={Screen} />;
  };
}

function WardLoader({
  wardId,
  now,
  current,
  Screen,
}: {
  wardId: number;
  now: string;
  current: keyof typeof PATHS;
  Screen: React.ComponentType<WardScreenProps>;
}) {
  const query = useWardOverview(now.slice(0, 10));
  const router = useRouter();
  return (
    <Loaded query={query}>
      {({ wards }) => {
        const ward = wards.find((w) => w.ward.id === wardId)?.ward;
        if (!ward) return <NotFoundMessage message="この病棟は見つかりません。" href="/wards" back="病棟に戻る" />;
        const layout: WardScreenProps["layout"] = (content, panel) => (
          <ListLayout
            title="病棟"
            menu={
              <>
                <WardMenu wardId={wardId} current={current} />
                {wards.map((w) => (
                  <ListMenuItem
                    key={w.ward.id}
                    label={w.ward.name}
                    count={w.occupiedBeds}
                    selected={w.ward.id === wardId}
                    onSelect={() => router.push(`/wards/${w.ward.id}/${PATHS[current]}`)}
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
        return <Screen key={wardId} ward={ward} now={now} layout={layout} />;
      }}
    </Loaded>
  );
}
