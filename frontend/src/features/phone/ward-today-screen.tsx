"use client";

import { ChevronRightIcon, SearchIcon } from "lucide-react";
import Link from "next/link";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { scheduledTimeOf } from "@/features/administration/administration";
import { isRemaining, useWardInjections } from "@/features/wards/ward-injections";
import { useWardStatus } from "@/features/wards/ward-status";
import { phonePatientUrl } from "@/lib/role-home";
import { describeStay } from "./describe-stay";
import { PatientCard } from "./patient-card";
import { Card, EmptyCard, PhonePage, ROUND_BUTTON } from "./phone-page";
import { inpatientsOf, usePhoneWard, WardSelect } from "./phone-ward";
import { useRecentVitals } from "./vitals";
import { withNow } from "./with-now";

/** 看護師の初めの画面。受け持つ病棟の、今日まだ終わっていないものと、患者の一覧 */
export const WardTodayScreen = withNow(function WardToday({ today }) {
  const { ward } = usePhoneWard(today);
  const query = useWardStatus(today, ward?.id ?? null);
  const inpatients = ward ? inpatientsOf(query.data).filter((one) => one.ward.id === ward.id) : [];
  const injections = useWardInjections(ward?.id, today).data?.filter(isRemaining) ?? [];
  const vitals = useRecentVitals(
    inpatients.map(({ patient }) => patient.id),
    today,
  );
  const notYet = vitals.isLoaded ? inpatients.filter(({ patient }) => !vitals.isDoneToday(patient.id)).length : 0;
  const arrivals = (query.data?.arrivals ?? []).filter(({ plannedOn }) => plannedOn === today);

  return (
    <PhonePage
      title={<WardSelect today={today} />}
      action={
        <Link href="/m/patients" aria-label="患者を探す" className={ROUND_BUTTON}>
          <SearchIcon aria-hidden />
        </Link>
      }
    >
      <Loaded query={query}>
        {() => (
          <>
            {injections.length + notYet > 0 && (
              <Card label="今日やること">
                <nav aria-label="今日やること" className="-mx-1 divide-y">
                  <Todo label="検温" count={notYet} unit="人" href="/m/vitals" />
                  <Todo label="注射の実施" count={injections.length} unit="件" href="/m/injections" />
                </nav>
              </Card>
            )}
            {arrivals.length > 0 && (
              <Card label="今日の入室">
                {arrivals.map(({ patient, toRoom }) => (
                  <p key={patient.id} className="py-1">
                    <span className="font-bold">{patient.name}</span>
                    <span className="ml-2 text-muted-foreground">{toRoom?.name ?? "病室は未定"}</span>
                  </p>
                ))}
              </Card>
            )}
            {inpatients.length === 0 && <EmptyCard>この病棟に入院中の患者はいません。</EmptyCard>}
            {inpatients.map((stay) => (
              <PatientCard
                key={stay.hospitalizationId}
                href={phonePatientUrl(stay.patient.id)}
                patient={stay.patient}
                alerts={stay.alerts}
                detail={describeStay(stay, today)}
              >
                {vitals.isLoaded &&
                  (vitals.isDoneToday(stay.patient.id) ? (
                    <Badge variant="done">検温 済</Badge>
                  ) : (
                    <Badge variant="secondary">検温 まだ</Badge>
                  ))}
                {injections
                  .filter(({ patient }) => patient.id === stay.patient.id)
                  .map(({ id, task, isOverdue }) => (
                    <Badge key={id} variant={isOverdue ? "problem" : "pending"}>
                      {scheduledTimeOf(task)} 注射
                    </Badge>
                  ))}
                {stay.plannedDischargeOn === today && <Badge variant="info">今日 退院</Badge>}
              </PatientCard>
            ))}
          </>
        )}
      </Loaded>
    </PhonePage>
  );
});

function Todo({ label, count, unit, href }: { label: string; count: number; unit: string; href: string }) {
  if (count === 0) return null;
  return (
    <Link
      href={href}
      className="flex h-12 items-center gap-1 rounded-md px-1 text-base outline-none focus-visible:ring-2 focus-visible:ring-ring"
    >
      {label}
      <strong className="ml-auto">
        {count}
        {unit}
      </strong>
      <ChevronRightIcon className="size-5 text-muted-foreground" aria-hidden />
    </Link>
  );
}
