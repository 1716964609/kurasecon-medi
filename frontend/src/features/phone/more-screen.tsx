"use client";

import { BookOpenIcon, LogOutIcon, MonitorIcon, RefreshCwIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { logout } from "@/lib/api";
import { openFresh } from "@/lib/navigation";
import { rememberView } from "@/lib/phone";
import { useMe } from "@/lib/use-me";
import { Card, PhonePage } from "./phone-page";

/** 職員の確認、画面の大きさの切り替え、ログアウト */
export function MoreScreen() {
  const me = useMe();
  return (
    <PhonePage title={<h1>その他</h1>}>
      {me && (
        <Card>
          <p className="text-lg font-bold">{me.staff.name}</p>
          <p className="text-[0.8125rem] text-muted-foreground">
            {me.medicalInstitution.name}　{me.staff.occupation ?? me.staff.role}
          </p>
        </Card>
      )}
      <Card>
        <div className="-mx-2 flex flex-col divide-y [&_[data-slot=button]]:h-13 [&_[data-slot=button]]:justify-start [&_[data-slot=button]]:gap-3 [&_[data-slot=button]]:px-2 [&_[data-slot=button]]:text-base [&_[data-slot=button]]:font-normal [&_svg]:size-5 [&_svg]:text-primary">
          <Button
            variant="ghost"
            onClick={() => {
              rememberView("desktop");
              openFresh("/home");
            }}
          >
            <MonitorIcon aria-hidden />
            パソコン向けの画面で開く
          </Button>
          <Button variant="ghost" onClick={() => openFresh("/institutions")}>
            <RefreshCwIcon aria-hidden />
            医療機関を選び直す
          </Button>
          <Button variant="ghost" onClick={() => openFresh("/help")}>
            <BookOpenIcon aria-hidden />
            使い方を読む
          </Button>
          <Button
            variant="ghost"
            onClick={async () => {
              await logout();
              openFresh("/login");
            }}
          >
            <LogOutIcon aria-hidden />
            ログアウト
          </Button>
        </div>
      </Card>
      <p className="px-1 text-xs leading-relaxed text-muted-foreground">
        ここにあるのは、立ったまま、歩きながらする仕事だけです。オーダーを出すこと、会計、レセプト、設定は、パソコンかタブレットで開いてください。
      </p>
    </PhonePage>
  );
}
