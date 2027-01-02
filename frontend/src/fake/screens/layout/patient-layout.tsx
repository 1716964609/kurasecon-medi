"use client";

import { use } from "react";
import { PaneHost } from "@/components/side-pane";
import { FoldedCover } from "@/components/layout/binder";
import { RightSheet } from "@/components/layout/sheets";
import { NotFoundMessage } from "@/components/not-found-message";
import { useFakeStore } from "@/fake/store";
import type { Patient } from "@/fake/types";
import { cn } from "@/lib/utils";
import { PatientBand, type PatientTab } from "./patient-band";

export type PatientParams = { params: Promise<{ patientId: string }> };

/**
 * 患者型の骨組み（screens.md の 2、ui-guidelines.md の 5）。
 * 上に患者の帯とタブ、その下に中身、右に操作を置く。
 */
export function PatientLayout({
  patient,
  currentTab,
  children,
  panel,
}: {
  patient: Patient;
  currentTab: PatientTab;
  children: React.ReactNode;
  panel?: React.ReactNode;
}) {
  const today = useFakeStore().data.now.slice(0, 10);
  return (
    <PaneHost className="flex min-w-0 flex-1">
      {(slot) => (
        <>
          <FoldedCover>
            <PatientBand patient={patient} today={today} currentTab={currentTab} />
            <main className="paper binder-page flex min-h-0 flex-1">
              <div
                className={cn(
                  "scroll-sheet flex min-w-0 flex-1 flex-col gap-6 px-7 py-6 [--sheet-bottom:1.5rem]",
                  panel && "pr-11",
                )}
              >
                {children}
              </div>
            </main>
          </FoldedCover>
          {slot}
          {panel && (
            <RightSheet label="操作" className="-ml-4 w-59">
              {panel}
            </RightSheet>
          )}
        </>
      )}
    </PaneHost>
  );
}

/** URL の番号から患者を探して、画面に渡す */
export function withPatient(Screen: React.ComponentType<{ patient: Patient }>) {
  return function PatientScreen({ params }: PatientParams) {
    const { patientId } = use(params);
    const patient = useFakeStore().data.patients.find((p) => p.id === patientId);
    if (!patient) {
      return <NotFoundMessage message="この患者は見つかりません。" href="/patients" back="患者一覧に戻る" />;
    }
    return <Screen key={patient.id} patient={patient} />;
  };
}
