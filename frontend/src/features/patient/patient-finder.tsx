"use client";

import { PlusIcon } from "lucide-react";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { FindButton } from "@/components/layout/main-nav";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { roleOf } from "@/guide";
import { patientUrl } from "@/lib/role-home";
import { useMe } from "@/lib/use-me";
import { PatientDialog } from "./patient-dialog";
import { PatientSearch } from "./patient-search";

/** 主メニューの虫めがね。今日来ていない人も、退院した人も探せる。見つからなければ、ここで登録する（UC-014） */
export function PatientFinder() {
  const router = useRouter();
  const role = roleOf(useMe()?.staff.occupation);
  const [opened, setOpened] = useState<"探す" | "登録" | null>(null);
  const close = () => setOpened(null);

  function open(path: string) {
    close();
    router.push(path);
  }

  useEffect(() => {
    function onKeyDown(event: KeyboardEvent) {
      if (event.key.toLowerCase() !== "k" || !(event.ctrlKey || event.metaKey) || event.isComposing) return;
      // 入力の途中の画面に重ねると、どちらに入れているのか分からなくなる
      if (document.querySelector("[role=dialog], [role=alertdialog]")) return;
      event.preventDefault();
      setOpened("探す");
    }
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  return (
    <>
      <FindButton onClick={() => setOpened("探す")} />
      <Dialog open={opened === "探す"} onOpenChange={(isOpen) => !isOpen && close()}>
        <DialogContent className="sm:max-w-2xl">
          <DialogHeader>
            <DialogTitle>患者を探す</DialogTitle>
            <DialogDescription>登録したすべての患者から探します。Ctrl + K（Mac は ⌘K）でも開けます。</DialogDescription>
          </DialogHeader>
          <PatientSearch autoFocus onSelect={({ patient }) => open(patientUrl(patient.id, role))} />
          <DialogFooter>
            <Button variant="secondary" onClick={() => open("/patients")}>
              患者一覧で見る
            </Button>
            <Button onClick={() => setOpened("登録")}>
              <PlusIcon data-icon="inline-start" aria-hidden />
              患者を登録
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
      {opened === "登録" && (
        <PatientDialog onClose={close} onSaved={(patient) => router.push(`/patients/${patient.id}/profile`)} />
      )}
    </>
  );
}
