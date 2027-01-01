import { ScreenTitle } from "@/components/layout/screen-title";
import { SettingsLayout } from "./settings-layout";

/** S47 説明文書。版と承認をサーバーで管理するので、見本では動かない */
export function ExplanationFormsScreen() {
  return (
    <SettingsLayout current="説明文書">
      <ScreenTitle title="説明文書" />
      <p className="px-1 text-muted-foreground">説明文書は、サーバーにつないだときだけ使えます。</p>
    </SettingsLayout>
  );
}
