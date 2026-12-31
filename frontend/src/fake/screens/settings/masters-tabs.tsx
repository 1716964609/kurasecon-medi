"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { MasterSection } from "./master-section";
import type { Master } from "./master-types";
import { SettingsLayout } from "./settings-layout";

/** 一つの設定の中で、いくつかのマスターを切り替える画面 */
export function MasterTabsScreen({ current, masters }: { current: string; masters: Master[] }) {
  const [key, setKey] = useState(masters[0].key);
  const master = masters.find((m) => m.key === key)!;

  return (
    <SettingsLayout current={current}>
      {masters.length > 1 && (
        <div className="mb-5">
          <Chips label="マスターの種類" options={masters.map((m) => m.key)} value={key} onChange={setKey} />
        </div>
      )}
      <MasterSection key={key} master={master} />
    </SettingsLayout>
  );
}
