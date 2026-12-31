"use client";

import { useState } from "react";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { PatientPrecautionsQuery } from "@/gql/graphql";
import { formatPeriod, formatShortDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { CautionDialog, type Allergy, type CautionTarget, type Infection } from "./caution-dialog";

export const PATIENT_PRECAUTIONS = graphql(`
  query PatientPrecautions($patientId: Long!) {
    patientPrecautions(patientId: $patientId) {
      allergies {
        id
        category
        name
        medicineCode
        startedOn
        endedOn
      }
      infections {
        id
        name
        isSuspected
        isDisclosed
        startedOn
        endedOn
      }
      statuses {
        category
        isNone
        isUnconfirmed
        lastRecordedBy
        lastRecord {
          id
          kind
          recordedAt
          recordedBy
        }
        active {
          name
        }
      }
    }
  }
`);

const CONFIRM_ALLERGIES = graphql(`
  mutation ConfirmAllergies($patientId: Long!, $category: PatientAllergyCategory!) {
    confirmAllergies(patientId: $patientId, category: $category) {
      statuses {
        category
      }
    }
  }
`);
const CANCEL_CONFIRMATION = graphql(`
  mutation CancelAllergyConfirmation($id: Long!) {
    cancelAllergyConfirmation(id: $id) {
      statuses {
        category
      }
    }
  }
`);

type AllergyStatus = PatientPrecautionsQuery["patientPrecautions"]["statuses"][number];

/** アレルギーと感染症（UC-074） */
export function CautionsSection({ patientId, today }: { patientId: number; today: string }) {
  const query = useData(PATIENT_PRECAUTIONS, { patientId });
  const [target, setTarget] = useState<CautionTarget | null>(null);

  return (
    <Section title="アレルギーと感染症">
      <Loaded query={query}>
        {({ patientPrecautions: { allergies, infections, statuses } }) => (
          <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
            {statuses.map((status) => (
              <AllergyCard
                key={status.category}
                patientId={patientId}
                status={status}
                allergies={allergies.filter((a) => a.category === status.category)}
                onOpen={setTarget}
              />
            ))}
            <InfectionCard infections={infections} onOpen={setTarget} />
          </div>
        )}
      </Loaded>
      {target && <CautionDialog target={target} patientId={patientId} today={today} onClose={() => setTarget(null)} />}
    </Section>
  );
}

function AllergyCard({
  patientId,
  status,
  allergies,
  onOpen,
}: {
  patientId: number;
  status: AllergyStatus;
  allergies: Allergy[];
  onOpen: (target: CautionTarget) => void;
}) {
  const act = useAction();
  const me = useMe();
  const { isSending, error, submit } = useSubmit();
  const { category, isNone, isUnconfirmed, lastRecord: last } = status;

  return (
    <section aria-label={`${category}のアレルギー`} className="flex flex-col gap-2 rounded-lg bg-muted px-4 py-3">
      <div className="flex items-center gap-2">
        <h3 className="font-bold">{category}</h3>
        <Badge variant={isNone ? "secondary" : isUnconfirmed ? "pending" : "problem"}>
          {isNone ? "なし" : isUnconfirmed ? "未確認" : "あり"}
        </Badge>
      </div>
      <ul className="flex flex-col gap-1">
        {allergies.map((allergy) => (
          <li key={allergy.id} className="flex items-center gap-2">
            <span className="font-medium">{allergy.name}</span>
            <span className="text-xs text-muted-foreground">{formatPeriod(allergy.startedOn, allergy.endedOn)}</span>
            <Button
              variant="ghost"
              size="xs"
              className="ml-auto"
              aria-label={`${allergy.name}を直す`}
              onClick={() => onOpen({ type: "アレルギー", record: allergy })}
            >
              直す
            </Button>
          </li>
        ))}
      </ul>
      {last && (
        <p className="text-xs text-muted-foreground">
          {formatShortDate(last.recordedAt)} {status.lastRecordedBy} が{last.kind}
          {last.kind === "確認" && last.recordedBy === me?.staff.id && (
            <Button
              variant="ghost"
              size="xs"
              disabled={isSending}
              onClick={() => submit(() => act(CANCEL_CONFIRMATION, { id: last.id }))}
            >
              確認を取り消す
            </Button>
          )}
        </p>
      )}
      {error && <Notice tone="problem">{error}</Notice>}
      <div className="mt-auto flex flex-wrap gap-1.5 pt-1">
        <Button variant="secondary" size="xs" onClick={() => onOpen({ type: "アレルギー", category })}>
          足す
        </Button>
        <Button
          variant="secondary"
          size="xs"
          disabled={isSending}
          onClick={() => submit(() => act(CONFIRM_ALLERGIES, { patientId, category }))}
        >
          確認日時を記録
        </Button>
      </div>
    </section>
  );
}

function InfectionCard({ infections, onOpen }: { infections: Infection[]; onOpen: (target: CautionTarget) => void }) {
  return (
    <section aria-label="感染症" className="flex flex-col gap-2 rounded-lg bg-muted px-4 py-3">
      <h3 className="font-bold">感染症</h3>
      <ul className="flex flex-col gap-1">
        {infections.map((infection) => (
          <li key={infection.id} className="flex flex-wrap items-center gap-1.5">
            <span className="font-medium">{infection.name}</span>
            {infection.isSuspected && <Badge variant="pending">疑い</Badge>}
            {!infection.isDisclosed && <Badge variant="outline">未告知</Badge>}
            <span className="text-xs text-muted-foreground">
              {formatPeriod(infection.startedOn, infection.endedOn)}
            </span>
            <Button
              variant="ghost"
              size="xs"
              className="ml-auto"
              aria-label={`${infection.name}を直す`}
              onClick={() => onOpen({ type: "感染症", record: infection })}
            >
              直す
            </Button>
          </li>
        ))}
      </ul>
      {infections.length === 0 && <p className="text-muted-foreground">登録はありません。</p>}
      <div className="mt-auto pt-1">
        <Button variant="secondary" size="xs" onClick={() => onOpen({ type: "感染症" })}>
          足す
        </Button>
      </div>
    </section>
  );
}
