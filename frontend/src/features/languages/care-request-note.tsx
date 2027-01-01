"use client";

import { Notice } from "@/components/notice";
import { usePatientLanguage } from "./language";

/** 食事を指示するときに出す、本人の希望（UC-042 への追加） */
export function CareRequestNote({ patientId }: { patientId: number }) {
  const request = usePatientLanguage(patientId).data?.patientLanguage.careRequest;
  return (
    request && (
      <Notice tone="pending" title="配慮してほしいこと">
        <span className="whitespace-pre-wrap">{request}</span>
      </Notice>
    )
  );
}
