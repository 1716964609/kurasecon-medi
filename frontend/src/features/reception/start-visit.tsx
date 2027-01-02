"use client";

import { useState } from "react";
import { Notice } from "@/components/notice";
import { ReceptionDialog } from "./reception-dialog";

/** 今日の受付がなくて外来の入力ができないときに、次にすることを、その場でできるようにして出す */
export function StartVisit({
  patient,
  now,
  children,
}: {
  patient: { id: number; name: string; patientNumber: string };
  now: string;
  children: React.ReactNode;
}) {
  const [isOpen, setIsOpen] = useState(false);
  return (
    <>
      <Notice tone="pending" title="今日の受付がありません" action="受付を追加" onAction={() => setIsOpen(true)}>
        {children}
      </Notice>
      {isOpen && (
        <ReceptionDialog
          now={now}
          patient={{ id: patient.id, name: patient.name, detail: patient.patientNumber }}
          onClose={() => setIsOpen(false)}
        />
      )}
    </>
  );
}
