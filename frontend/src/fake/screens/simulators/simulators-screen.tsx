"use client";

import { Chips } from "@/components/chips";
import { ScreenTitle } from "@/components/layout/screen-title";
import { useFakeStore } from "@/fake/store";
import { SettingsLayout } from "@/fake/screens/settings/settings-layout";

const RESPONSES = ["成功", "失敗", "無応答"] as const;
const SYSTEMS = [
  { name: "カードリーダー", usedIn: "外来受付の「カードで受付」" },
  { name: "資格確認", usedIn: "外来受付の「資格を確認する」。失敗は「無効」、無応答は「応答なし」になります" },
  { name: "HPKI 認証", usedIn: "処方箋の発行。電子を選んだとき" },
  { name: "電子処方箋", usedIn: "処方箋の発行。失敗すると、紙（引換番号なし）に変わります" },
  { name: "自動精算機", usedIn: "請求と領収の「自動精算機に送る」" },
  { name: "オンライン請求", usedIn: "請求ファイルの「提出の結果を確認」" },
];

/** S38 シミュレーター。相手側のシステムの代わりに、応答を選ぶ（C-003） */
export function SimulatorsScreen() {
  const { data, update } = useFakeStore();
  return (
    <SettingsLayout current="シミュレーター">
      <ScreenTitle title="シミュレーター" note="検証用です。外のシステムにはつなぎません" />
      <ul className="flex max-w-3xl flex-col gap-2.5">
        {SYSTEMS.map(({ name, usedIn }) => (
          <li
            key={name}
            className="flex items-center justify-between gap-6 rounded-lg bg-muted px-5 py-4 [&_button]:bg-background [&_button[aria-pressed=true]]:bg-accent"
          >
            <div>
              <h3 className="font-bold">{name}</h3>
              <p className="text-xs text-muted-foreground">{usedIn}</p>
            </div>
            <Chips
              label={`${name}の応答`}
              options={RESPONSES}
              value={data.simulators[name]}
              onChange={(response) => update((d) => ({ simulators: { ...d.simulators, [name]: response } }))}
            />
          </li>
        ))}
      </ul>
    </SettingsLayout>
  );
}
