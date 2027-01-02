"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import type { Home } from "@/bff/home";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { logout } from "@/lib/api";
import { runBeforeLogout } from "@/lib/before-logout";
import { openFresh } from "@/lib/navigation";
import { PHONE_WIDTH, rememberView } from "@/lib/phone";
import { useCalm } from "@/lib/use-calm";

/** ログイン中の職員。押すと、医療機関の選び直しとログアウトができる */
export function AccountButton({ home, canChangeInstitution }: { home: Home | null; canChangeInstitution: boolean }) {
  const router = useRouter();
  const [isOpen, setIsOpen] = useState(false);
  const [isCalm, setCalm] = useCalm();
  const name = home?.staff.name ?? "確認できません";
  const occupation = home && (home.staff.occupation ?? home.staff.role);

  async function leave() {
    await runBeforeLogout();
    await logout();
    openFresh("/login");
  }

  return (
    <>
      <AccountFace name={name} caption={occupation ?? "未接続"} onClick={() => setIsOpen(true)} />
      <Dialog open={isOpen} onOpenChange={setIsOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{name}</DialogTitle>
            {home && (
              <DialogDescription>
                {home.medicalInstitution.name}　{occupation}
              </DialogDescription>
            )}
          </DialogHeader>
          {!home && (
            <Notice tone="problem">サーバーにつながりません。少し待ってから、画面を開き直してください。</Notice>
          )}
          <label className="flex items-center gap-2">
            <input
              type="checkbox"
              className="size-4.5 accent-primary"
              checked={isCalm}
              onChange={(event) => setCalm(event.target.checked)}
            />
            画面の動きを減らす
          </label>
          {/* スマートフォンで、パソコン向けの画面を開いているとき */}
          {isOpen && window.screen.width < PHONE_WIDTH && (
            <Button
              variant="secondary"
              onClick={() => {
                rememberView("phone");
                openFresh("/home");
              }}
            >
              スマートフォン向けの画面で開く
            </Button>
          )}
          <DialogFooter>
            {canChangeInstitution && (
              <Button variant="secondary" onClick={() => router.push("/institutions")}>
                医療機関を選び直す
              </Button>
            )}
            <Button variant="secondary" onClick={leave}>
              ログアウト
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
}

/** 主メニューに出す丸い印と職種 */
export function AccountFace({ name, caption, onClick }: { name: string; caption?: string; onClick: () => void }) {
  return (
    <button
      type="button"
      aria-label={`ログイン中の職員：${name}`}
      className="flex w-16 flex-col items-center gap-0.5 rounded-lg py-1 text-xs text-stone-foreground outline-none hover:bg-white/12 focus-visible:ring-2 focus-visible:ring-ring"
      onClick={onClick}
    >
      <span className="flex size-8 items-center justify-center rounded-full bg-accent text-sm font-bold text-accent-foreground">
        {name.slice(0, 1)}
      </span>
      <span className="w-full truncate text-center">{caption}</span>
    </button>
  );
}
