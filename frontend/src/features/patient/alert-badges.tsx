"use client";

import { ShieldAlertIcon } from "lucide-react";
import { useState } from "react";
import { Badge } from "@/components/ui/badge";
import { graphql } from "@/gql";
import type { PatientAlertsFragment } from "@/gql/graphql";
import { useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";

graphql(`
  fragment PatientAlerts on PatientAlerts {
    allergyNames
    hasInfection
  }
`);

const INFECTIONS = graphql(`
  query PatientInfections($patientId: Long!) {
    patientPrecautions(patientId: $patientId) {
      infections {
        id
        name
        isSuspected
        startedOn
        endedOn
      }
    }
  }
`);

/** 氏名の横に出す注意事項。感染症は、周りの人に見えないように、押したときだけ病名を出す（BR-223） */
export function AlertBadges({ patientId, alerts }: { patientId: number; alerts: PatientAlertsFragment }) {
  const [showsInfections, setShowsInfections] = useState(false);
  return (
    <>
      {alerts.allergyNames.map((name) => (
        <Badge key={name} variant="problem">
          {name}アレルギー
        </Badge>
      ))}
      {alerts.hasInfection && (
        <button
          type="button"
          aria-label="感染症を表示する"
          aria-expanded={showsInfections}
          className="rounded-full outline-none focus-visible:ring-2 focus-visible:ring-ring"
          onClick={(event) => {
            event.stopPropagation();
            setShowsInfections(!showsInfections);
          }}
        >
          <Badge variant="problem">
            <ShieldAlertIcon aria-hidden />
            {showsInfections && <InfectionNames patientId={patientId} />}
          </Badge>
        </button>
      )}
    </>
  );
}

function InfectionNames({ patientId }: { patientId: number }) {
  const today = useNow()?.slice(0, 10) ?? "";
  const { data } = useData(INFECTIONS, { patientId });
  return data?.patientPrecautions.infections
    .filter((infection) => infection.startedOn <= today && (!infection.endedOn || infection.endedOn >= today))
    .map((infection) => (infection.isSuspected ? `${infection.name}の疑い` : infection.name))
    .join("、");
}
