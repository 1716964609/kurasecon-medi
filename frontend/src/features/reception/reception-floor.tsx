"use client";

import {
  ArmchairIcon,
  CalculatorIcon,
  ChevronRightIcon,
  ClockIcon,
  DoorOpenIcon,
  IdCardIcon,
  LanguagesIcon,
  StethoscopeIcon,
  TriangleAlertIcon,
  UserRoundIcon,
  type LucideIcon,
} from "lucide-react";
import { Fragment } from "react";
import { usePatientLanguages, type PatientLanguage } from "@/features/languages/language";
import type { SessionRowFragment } from "@/gql/graphql";
import { formatTime, minutesBetween, toLocal } from "@/lib/format";
import { cn } from "@/lib/utils";
import { qualificationState } from "./qualification-state";

/** 患者が今いる場所。受付の状態から決まる */
const PLACES: { status: SessionRowFragment["session"]["status"]; name: string; icon: LucideIcon; width: string }[] = [
  { status: "受付", name: "待合室", icon: ArmchairIcon, width: "flex-[1.15]" },
  { status: "診察中", name: "診察室", icon: StethoscopeIcon, width: "flex-[1.35]" },
  { status: "会計待", name: "会計窓口", icon: CalculatorIcon, width: "flex-1" },
  { status: "会計済", name: "お帰り", icon: DoorOpenIcon, width: "flex-[0.85]" },
];

/** 外来の図。左から右へ、患者が進む順に場所を並べ、いる場所に患者を描く。患者を押すと、右に操作が出る */
export function ReceptionFloor({
  rows,
  now,
  isToday,
  status: chosen,
  selectedId,
  onSelect,
}: {
  rows: SessionRowFragment[];
  now: string;
  isToday: boolean;
  /** 左で選んだ状態。ほかの場所は薄くする。選んでいなければ undefined */
  status?: string;
  selectedId?: number;
  onSelect: (sessionId: string) => void;
}) {
  const languages = usePatientLanguages(rows.map(({ patient }) => patient.id));

  return (
    <div className="flex min-h-120 items-stretch gap-1">
      {PLACES.map(({ status, name, icon: Icon, width }, index) => {
        const here = rows.filter(({ session }) => session.status === status);
        // 診察室は、担当医ごとに分ける
        const rooms =
          status === "診察中"
            ? [...Map.groupBy(here, ({ doctor }) => doctor.name)]
            : ([["", here]] as [string, SessionRowFragment[]][]);
        return (
          <Fragment key={status}>
            {index > 0 && <ChevronRightIcon className="mt-16 size-5 flex-none text-stone/50" aria-hidden />}
            <section
              aria-label={`${name}（${status}）`}
              className={cn(
                "flex min-w-0 flex-col rounded-2xl border-2 border-stone/25 bg-background p-3 transition-opacity",
                width,
                chosen && chosen !== status && "opacity-40",
              )}
            >
              <h3 className="mb-3 flex items-center gap-2 border-b pb-2.5">
                <span className="flex size-8 flex-none items-center justify-center rounded-lg bg-stone text-white">
                  <Icon className="size-4.5" aria-hidden />
                </span>
                <span className="min-w-0">
                  <span className="block truncate leading-tight font-bold">{name}</span>
                  <span className="block text-xs text-muted-foreground">{status}</span>
                </span>
                <span className="ml-auto font-heading text-xl font-semibold">{here.length}</span>
              </h3>
              {rooms.map(([doctor, patients]) => (
                <div key={doctor} className={cn(doctor && "mb-2.5 rounded-xl bg-muted p-2 ring-1 ring-stone/15")}>
                  {doctor && <p className="mb-1.5 px-1 text-xs font-bold text-accent-foreground">{doctor}</p>}
                  <ul className="flex flex-col gap-2">
                    {patients.map((row) => (
                      <li key={row.session.id}>
                        <Visitor
                          row={row}
                          now={now}
                          isToday={isToday}
                          language={languageLabel(languages.get(row.patient.id))}
                          showsDoctor={!doctor}
                          isSelected={row.session.id === selectedId}
                          onClick={() => onSelect(String(row.session.id))}
                        />
                      </li>
                    ))}
                  </ul>
                </div>
              ))}
              {here.length === 0 && <p className="py-6 text-center text-xs text-muted-foreground">だれもいません</p>}
            </section>
          </Fragment>
        );
      })}
    </div>
  );
}

function Visitor({
  row: { session, patient, alerts, visitPurpose, doctor, qualification },
  now,
  isToday,
  language,
  showsDoctor,
  isSelected,
  onClick,
}: {
  row: SessionRowFragment;
  now: string;
  isToday: boolean;
  language?: string;
  showsDoctor: boolean;
  isSelected: boolean;
  onClick: () => void;
}) {
  const wait = isToday && session.status === "受付" ? minutesBetween(toLocal(session.scheduledAt), now) : 0;
  const state = isToday ? qualificationState(qualification, now.slice(0, 10)) : "確認済";
  const warnings = [
    ...alerts.allergyNames.map((name) => `${name}アレルギー`),
    ...(alerts.hasInfection ? ["感染症"] : []),
  ];

  return (
    <button
      type="button"
      aria-pressed={isSelected}
      className={cn(
        "flex w-full items-center gap-2 rounded-xl bg-background py-2 pr-2 pl-2 text-left shadow-raised ring-1 ring-stone/10 outline-none hover:shadow-lg focus-visible:ring-2 focus-visible:ring-ring",
        isSelected && "bg-row-selected ring-3 ring-primary",
      )}
      onClick={onClick}
    >
      <span className="flex size-8 flex-none items-center justify-center rounded-full bg-primary/12 text-primary">
        <UserRoundIcon className="size-5" aria-hidden />
      </span>
      <span className="min-w-0 flex-1">
        {/* 名前を切らないように、目印と待ち時間は下の行の右に置く */}
        <span className="block leading-snug font-bold">{patient.name}</span>
        <span className="flex items-center gap-1 text-xs text-muted-foreground">
          <span className="min-w-0 flex-1 truncate">
            {formatTime(session.scheduledAt)}　{visitPurpose.name}
          </span>
          {warnings.length > 0 && (
            <Mark icon={TriangleAlertIcon} label={warnings.join("、")} className="text-problem" />
          )}
          {language && <Mark icon={LanguagesIcon} label={language} className="text-primary" />}
          {state !== "確認済" && (
            <Mark
              icon={IdCardIcon}
              label={`保険の資格：${state}`}
              className={state === "変更あり" || state === "無効" ? "text-problem" : "text-pending"}
            />
          )}
        </span>
        {(wait > 0 || (showsDoctor && session.status === "受付")) && (
          <span className="flex items-center gap-1 text-xs text-muted-foreground">
            <span className="min-w-0 flex-1 truncate">{showsDoctor && session.status === "受付" && doctor.name}</span>
            {wait > 0 && (
              <span className="flex items-center gap-0.5 font-bold text-pending">
                <ClockIcon className="size-3.5" aria-hidden />
                {wait}分
              </span>
            )}
          </span>
        )}
      </span>
    </button>
  );
}

const languageLabel = (language: PatientLanguage | undefined) =>
  language && [language.spokenLanguage, language.needsInterpreter && "通訳が必要"].filter(Boolean).join("　");

/** 絵だけの目印。言葉は吹き出しと読み上げに出す */
function Mark({ icon: Icon, label, className }: { icon: LucideIcon; label: string; className: string }) {
  return (
    <span title={label}>
      <Icon className={cn("size-4", className)} aria-label={label} />
    </span>
  );
}
