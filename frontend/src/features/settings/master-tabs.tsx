"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { SettingsLayout } from "./settings-layout";

/** 一つの設定の中で、いくつかのマスターを切り替える画面 */
export function MasterTabs({
  current,
  tabs,
  label = "マスターの種類",
}: {
  current: string;
  tabs: Record<string, React.ComponentType>;
  label?: string;
}) {
  const names = Object.keys(tabs);
  const [name, setName] = useState(names[0]);
  const Tab = tabs[name];
  return (
    <SettingsLayout current={current}>
      {names.length > 1 && (
        <div className="mb-5">
          <Chips label={label} options={names} value={name} onChange={setName} />
        </div>
      )}
      <Tab key={name} />
    </SettingsLayout>
  );
}
