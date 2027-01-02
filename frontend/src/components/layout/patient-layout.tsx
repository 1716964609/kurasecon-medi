"use client";

import { use } from "react";
import { Loaded } from "@/components/loaded";
import { NotFoundMessage } from "@/components/not-found-message";
import { graphql } from "@/gql";
import type { PatientBandQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { cn } from "@/lib/utils";
import { FoldedCover } from "./binder";
import { PatientBand, type PatientTab } from "./patient-band";
import { PaneHost } from "@/components/side-pane";
import { RightSheet } from "./sheets";

const PATIENT_BAND = graphql(`
  query PatientBand($patientId: Long!, $today: Date!) {
    patient(id: $patientId) {
      age
      hasSameName
      alerts {
        ...PatientAlerts
      }
      patient {
        ...PatientBasics
      }
    }
    patientInsurances(patientId: $patientId) {
      current {
        burdenRate
        insurance {
          insuranceSystem
        }
      }
    }
    sessions(on: $today, patientId: $patientId) {
      session {
        id
        status
      }
    }
    patientTrafficAccidents(patientId: $patientId) {
      accident {
        id
      }
    }
  }
`);

export const usePatientBand = (patientId: number, today: string) => useData(PATIENT_BAND, { patientId, today });

/** 画面が患者について受け取るもの。now は日本時間の今 */
export type PatientScreenProps = { patient: PatientBandQuery["patient"]["patient"]; now: string };

/**
 * 患者型の骨組み（screens.md の 2、ui-guidelines.md の 5）。
 * 上に患者の帯とタブ、その下に中身、右に操作を置く。
 */
export function PatientLayout({
  patientId,
  now,
  currentTab,
  children,
  panel,
}: {
  patientId: number;
  now: string;
  currentTab: PatientTab;
  children: React.ReactNode;
  panel?: React.ReactNode;
}) {
  const { data } = usePatientBand(patientId, now.slice(0, 10));
  return (
    <PaneHost className="flex min-w-0 flex-1">
      {(slot) => (
        <>
          <FoldedCover>
            {data && <PatientBand data={data} currentTab={currentTab} />}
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

/** URL の番号の患者を読み、画面に渡す */
export function withPatient(Screen: React.ComponentType<PatientScreenProps>) {
  return function PatientScreen({ params }: { params: Promise<{ patientId: string }> }) {
    const { patientId } = use(params);
    const now = useNow();
    return now && <PatientLoader Screen={Screen} patientId={Number(patientId)} now={now} />;
  };
}

function PatientLoader({
  Screen,
  patientId,
  now,
}: {
  Screen: React.ComponentType<PatientScreenProps>;
  patientId: number;
  now: string;
}) {
  const query = usePatientBand(patientId, now.slice(0, 10));
  if (query.error?.code === "NOT_FOUND" || Number.isNaN(patientId)) {
    return <NotFoundMessage message="この患者は見つかりません。" href="/patients" back="患者一覧に戻る" />;
  }
  return (
    <Loaded query={query}>
      {({ patient: { patient } }) => <Screen key={patient.id} patient={patient} now={now} />}
    </Loaded>
  );
}
