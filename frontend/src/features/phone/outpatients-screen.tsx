"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Loaded } from "@/components/loaded";
import { SessionStatusBadge } from "@/components/session-status-badge";
import { SESSIONS } from "@/features/reception/session-row";
import { formatAge, formatTime, minutesBetween, toLocal } from "@/lib/format";
import { useData } from "@/lib/query";
import { phonePatientUrl } from "@/lib/role-home";
import { useMe } from "@/lib/use-me";
import { PatientCard } from "./patient-card";
import { EmptyCard, PhonePage } from "./phone-page";
import { withNow } from "./with-now";

/** ほかの職員の受付と、診察の進み具合を映す間隔 */
const POLL_SECONDS = 15;

/** 今日、自分が診る外来の患者。待っている人を先に出す。診察の記録は、パソコンで書く */
export const OutpatientsScreen = withNow(function Outpatients({ now, today }) {
  const staffId = useMe()?.staff.id;
  const query = useData(
    SESSIONS,
    { on: today, doctorId: staffId ?? null },
    { enabled: staffId !== undefined, pollSeconds: POLL_SECONDS },
  );
  const [showsAll, setShowsAll] = useState(false);
  const all = (query.data?.sessions ?? []).toSorted((a, b) =>
    a.session.scheduledAt.localeCompare(b.session.scheduledAt),
  );
  const waiting = all.filter(({ session }) => session.status === "受付" || session.status === "診察中");
  const shown = showsAll ? all : waiting;
  const names = [`これから ${query.data ? waiting.length : ""}`, `すべて ${query.data ? all.length : ""}`];

  return (
    <PhonePage title={<h1>今日の外来</h1>}>
      <Chips
        label="出す患者"
        options={names}
        value={names[showsAll ? 1 : 0]}
        onChange={(name) => setShowsAll(name === names[1])}
      />
      <Loaded query={query}>
        {() =>
          shown.length === 0 ? (
            <EmptyCard>{all.length === 0 ? "今日の受付は、まだありません。" : "待っている患者はいません。"}</EmptyCard>
          ) : (
            shown.map(({ session, patient, alerts, visitPurpose }) => {
              const at = toLocal(session.scheduledAt);
              const wait = minutesBetween(at, now);
              return (
                <PatientCard
                  key={session.id}
                  href={phonePatientUrl(patient.id)}
                  patient={patient}
                  alerts={alerts}
                  lead={<span className="w-14 flex-none text-xl font-bold">{formatTime(at)}</span>}
                  detail={`${formatAge(patient.birthDate, today)} ${patient.sex}　${visitPurpose.name}`}
                >
                  <SessionStatusBadge status={session.status} />
                  {session.status === "受付" && wait > 0 && (
                    <span className="text-xs text-muted-foreground">{wait} 分待ち</span>
                  )}
                  {session.patientMemo && <p className="w-full text-[0.8125rem]">{session.patientMemo}</p>}
                </PatientCard>
              );
            })
          )
        }
      </Loaded>
    </PhonePage>
  );
});
