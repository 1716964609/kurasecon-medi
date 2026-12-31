"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { useFakeStore } from "@/fake/store";
import { cn } from "@/lib/utils";
import { AccountFace } from "@/components/layout/account-button";

/** バックエンドにつながないときの、ログイン中の職員。職種ごとの違いを見るために、ここで切り替えられる */
export function SampleAccountButton() {
  const { data, update } = useFakeStore();
  const router = useRouter();
  const [isOpen, setIsOpen] = useState(false);
  const staff = data.staffMembers.find((s) => s.name === data.currentStaff);

  return (
    <>
      <AccountFace name={data.currentStaff} caption={staff?.jobType} onClick={() => setIsOpen(true)} />
      <Dialog open={isOpen} onOpenChange={setIsOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{data.currentStaff}</DialogTitle>
            <DialogDescription>
              {data.institution.name}　{staff?.jobType}。見本では、ほかの職員に切り替えられます。
            </DialogDescription>
          </DialogHeader>
          <ul className="grid grid-cols-2 gap-2">
            {data.staffMembers
              .filter((s) => !s.leftOn)
              .map((s) => (
                <li key={s.id}>
                  <button
                    type="button"
                    aria-pressed={s.name === data.currentStaff}
                    className={cn(
                      "flex w-full items-baseline justify-between rounded-lg bg-muted px-3.5 py-2 outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
                      s.name === data.currentStaff && "bg-accent font-bold text-accent-foreground hover:bg-accent",
                    )}
                    onClick={() => {
                      update(() => ({ currentStaff: s.name }));
                      setIsOpen(false);
                    }}
                  >
                    {s.name}
                    <span className="text-xs font-normal text-muted-foreground">{s.jobType}</span>
                  </button>
                </li>
              ))}
          </ul>
          <DialogFooter>
            <Button variant="secondary" onClick={() => router.push("/login")}>
              ログアウト
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
}
