"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { AccidentDialog } from "@/fake/screens/accidents/dialogs";
import { PatientLayout, withPatient } from "@/fake/screens/layout/patient-layout";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import { ALLERGY_KINDS, type Allergy, type AllergyKind, type Patient } from "@/fake/types";
import { formatDate, formatDateTime, formatShortDate } from "@/lib/format";
import { CautionDialog, type CautionTarget } from "./caution-dialog";
import { allergyState } from "./cautions";
import { PatientDialog } from "@/fake/screens/patient/patient-dialog";
import { ProfileDialog, type ProfileTarget } from "./profile-dialog";
import { PROFILE_FORMS, PROFILE_KINDS } from "./profile-forms";

const periodOf = ({ startDate, endDate }: { startDate: string; endDate?: string }) =>
  `${formatShortDate(startDate)}～${endDate ? formatShortDate(endDate) : ""}`;

/** 直近の件数（BR-033） */
const MAX_CHECKS = 100;
const CHECK_VARIANT = { 一致: "done", 変更あり: "pending", 無効: "problem" } as const;

/** S11 個人（UC-014、UC-017、UC-019～022、UC-074） */
export const ProfileScreen = withPatient(function Profile({ patient }: { patient: Patient }) {
  const { data } = useFakeStore();
  const [isEditing, setIsEditing] = useState(false);
  const [target, setTarget] = useState<ProfileTarget | null>(null);
  const [isAddingAccident, setIsAddingAccident] = useState(false);
  const router = useRouter();

  const today = data.now.slice(0, 10);
  const entries = data.profileEntries
    .filter((e) => e.patientId === patient.id)
    .sort(
      (a, b) =>
        PROFILE_KINDS.findIndex((k) => k === a.kind) - PROFILE_KINDS.findIndex((k) => k === b.kind) ||
        (b.values.startDate ?? "").localeCompare(a.values.startDate ?? ""),
    );
  const insurances = entries.filter((e) => e.kind !== "過去の入院" && e.kind !== "医療区分");
  const priorStays = entries.filter((e) => e.kind === "過去の入院");
  const checks = data.qualificationChecks
    .filter((c) => c.patientId === patient.id)
    .sort((a, b) => b.at.localeCompare(a.at))
    .slice(0, MAX_CHECKS);
  const isActive = (values: Record<string, string>) =>
    (values.startDate ?? "") <= today && (!values.endDate || values.endDate >= today);

  return (
    <PatientLayout
      patient={patient}
      currentTab="個人"
      panel={
        <>
          <h2 className="pl-1 text-[0.8125rem] font-bold">登録する</h2>
          <ActionGroup>
            {PROFILE_KINDS.map((kind) => (
              <ActionItem key={kind} onClick={() => setTarget({ kind })}>
                {kind}
              </ActionItem>
            ))}
          </ActionGroup>
          <ActionGroup>
            <ActionItem onClick={() => setIsAddingAccident(true)}>交通事故</ActionItem>
          </ActionGroup>
        </>
      }
    >
      <Section
        title="基本情報"
        actions={
          <Button variant="secondary" size="sm" onClick={() => setIsEditing(true)}>
            直す
          </Button>
        }
      >
        <dl className="grid grid-cols-[7rem_1fr_7rem_1fr] gap-y-2.5 rounded-lg bg-muted px-5 py-4">
          <Item label="氏名" value={`${patient.name}（${patient.kana}）`} />
          <Item label="生年月日" value={patient.birthDate ? formatDate(patient.birthDate) : "未登録"} />
          <Item label="住所" value={patient.address} />
          <Item label="電話番号" value={patient.phone} />
          <Item label="備考" value={patient.note} />
          <Item label="血液型" value={patient.isBloodTypeConfirmed ? "確定" : "未確定"} />
        </dl>
      </Section>

      <Cautions patientId={patient.id} />

      <Section title="保険と公費" note="今日使えるものには「有効」と出ます">
        <DataTable
          rows={insurances}
          title={(e) => e.kind}
          titleHeader="種類"
          columns={[
            {
              header: "内容",
              width: "w-1/2",
              wrap: true,
              cell: (e) => PROFILE_FORMS[e.kind as keyof typeof PROFILE_FORMS].summary(e.values),
            },
            {
              header: "期間",
              width: "w-44",
              cell: (e) => periodOf({ startDate: e.values.startDate ?? "", endDate: e.values.endDate }),
            },
            {
              header: "状態",
              width: "w-20",
              cell: (e) =>
                isActive(e.values) ? <Badge variant="done">有効</Badge> : <Badge variant="outline">期間外</Badge>,
            },
            {
              header: "操作",
              width: "w-18",
              cell: (e) => (
                <Button variant="ghost" size="xs" onClick={() => setTarget({ kind: e.kind as never, entry: e })}>
                  直す
                </Button>
              ),
            },
          ]}
        />
      </Section>

      <Section title="資格の確認履歴" note={`新しいものから ${MAX_CHECKS} 件まで`}>
        <DataTable
          rows={checks}
          title={(c) => formatDateTime(c.at)}
          titleHeader="確認した日時"
          columns={[
            { header: "結果", width: "w-32", cell: (c) => <Badge variant={CHECK_VARIANT[c.result]}>{c.result}</Badge> },
            { header: "方法", width: "w-48", cell: (c) => c.method },
            { header: "確認した人", width: "w-40", cell: (c) => c.by },
          ]}
          empty="オンライン資格確認の記録はありません。"
        />
      </Section>

      <Section title="過去の入院">
        <DataTable
          rows={priorStays}
          title={(e) => e.values.institution}
          titleHeader="医療機関"
          columns={[
            { header: "傷病名", width: "w-48", cell: (e) => e.values.disease },
            {
              header: "期間",
              width: "w-44",
              cell: (e) => periodOf({ startDate: e.values.startDate, endDate: e.values.endDate }),
            },
            { header: "根拠", width: "w-32", cell: (e) => e.values.basis },
            {
              header: "操作",
              width: "w-18",
              cell: (e) => (
                <Button variant="ghost" size="xs" onClick={() => setTarget({ kind: "過去の入院", entry: e })}>
                  直す
                </Button>
              ),
            },
          ]}
          empty="ほかの医療機関に入院した記録はありません。"
        />
      </Section>

      <PatientDialog key={String(isEditing)} open={isEditing} onOpenChange={setIsEditing} patient={patient} />
      {isAddingAccident && (
        <AccidentDialog
          patientId={patient.id}
          onClose={(id) => {
            setIsAddingAccident(false);
            if (id) router.push(`/patients/${patient.id}/accidents?accident=${id}`);
          }}
        />
      )}
      <ProfileDialog target={target} patient={patient} onClose={() => setTarget(null)} />
    </PatientLayout>
  );
});

function Item({ label, value }: { label: string; value?: string }) {
  return (
    <>
      <dt className="text-muted-foreground">{label}</dt>
      <dd>{value || "―"}</dd>
    </>
  );
}

const STATE_VARIANT = { あり: "problem", なし: "secondary", 未確認: "pending" } as const;

/** アレルギーと感染症 */
function Cautions({ patientId }: { patientId: string }) {
  const { data, update } = useFakeStore();
  const [target, setTarget] = useState<CautionTarget | null>(null);
  const allergies = data.allergies.filter((a) => a.patientId === patientId);
  const infections = data.infections.filter((i) => i.patientId === patientId);

  function confirm(kind: AllergyKind) {
    update((d) => ({
      allergyConfirmations: [
        ...d.allergyConfirmations,
        { id: nextId(d.allergyConfirmations), patientId, kind, type: "確認", by: d.currentStaff, at: d.now },
      ],
    }));
  }

  /** 間違えた登録を消す。最後の記録が「変更」になるので、「なし」にはならない（BR-220） */
  function removeAllergy(allergy: Allergy) {
    update((d) => ({
      allergies: d.allergies.filter((a) => a.id !== allergy.id),
      allergyConfirmations: [
        ...d.allergyConfirmations,
        {
          id: nextId(d.allergyConfirmations),
          patientId,
          kind: allergy.kind,
          type: "変更",
          by: d.currentStaff,
          at: d.now,
        },
      ],
    }));
  }

  function cancelConfirmation(id: string) {
    update((d) => ({
      allergyConfirmations: d.allergyConfirmations.map((c) => (c.id === id ? { ...c, cancelledAt: d.now } : c)),
    }));
  }

  return (
    <Section title="アレルギーと感染症">
      <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
        {ALLERGY_KINDS.map((kind) => {
          const { state, last } = allergyState(data, patientId, kind);
          return (
            <section
              key={kind}
              aria-label={`${kind}のアレルギー`}
              className="flex flex-col gap-2 rounded-lg bg-muted px-4 py-3"
            >
              <div className="flex items-center gap-2">
                <h3 className="font-bold">{kind}</h3>
                <Badge variant={STATE_VARIANT[state]}>{state}</Badge>
              </div>
              <ul className="flex flex-col gap-1">
                {allergies
                  .filter((a) => a.kind === kind)
                  .map((a) => (
                    <li key={a.id} className="flex items-center gap-2">
                      <span className="font-medium">{a.substance}</span>
                      <span className="text-xs text-muted-foreground">{periodOf(a)}</span>
                      <Button
                        variant="ghost"
                        size="xs"
                        className="ml-auto"
                        aria-label={`${a.substance}を直す`}
                        onClick={() => setTarget({ type: "アレルギー", record: a })}
                      >
                        直す
                      </Button>
                      <Button
                        variant="ghost"
                        size="xs"
                        className="text-muted-foreground"
                        aria-label={`${a.substance}を消す`}
                        onClick={() => removeAllergy(a)}
                      >
                        消す
                      </Button>
                    </li>
                  ))}
              </ul>
              {last && (
                <p className="text-xs text-muted-foreground">
                  {formatShortDate(last.at)} {last.by} が{last.type}
                  {last.type === "確認" && last.by === data.currentStaff && (
                    <Button variant="ghost" size="xs" onClick={() => cancelConfirmation(last.id)}>
                      確認を取り消す
                    </Button>
                  )}
                </p>
              )}
              <div className="mt-auto flex flex-wrap gap-1.5 pt-1">
                <Button variant="secondary" size="xs" onClick={() => setTarget({ type: "アレルギー", kind })}>
                  足す
                </Button>
                <Button variant="secondary" size="xs" onClick={() => confirm(kind)}>
                  確認日時を記録
                </Button>
              </div>
            </section>
          );
        })}
        <section aria-label="感染症" className="flex flex-col gap-2 rounded-lg bg-muted px-4 py-3">
          <h3 className="font-bold">感染症</h3>
          <ul className="flex flex-col gap-1">
            {infections.map((i) => (
              <li key={i.id} className="flex flex-wrap items-center gap-1.5">
                <span className="font-medium">{i.name}</span>
                {i.isSuspected && <Badge variant="pending">疑い</Badge>}
                {!i.isDisclosed && <Badge variant="outline">未告知</Badge>}
                <span className="text-xs text-muted-foreground">{periodOf(i)}</span>
                <Button
                  variant="ghost"
                  size="xs"
                  className="ml-auto"
                  aria-label={`${i.name}を直す`}
                  onClick={() => setTarget({ type: "感染症", record: i })}
                >
                  直す
                </Button>
                <Button
                  variant="ghost"
                  size="xs"
                  className="text-muted-foreground"
                  aria-label={`${i.name}を消す`}
                  onClick={() => update((d) => ({ infections: d.infections.filter((x) => x.id !== i.id) }))}
                >
                  消す
                </Button>
              </li>
            ))}
          </ul>
          {infections.length === 0 && <p className="text-muted-foreground">登録はありません。</p>}
          <div className="mt-auto pt-1">
            <Button variant="secondary" size="xs" onClick={() => setTarget({ type: "感染症" })}>
              足す
            </Button>
          </div>
        </section>
      </div>
      <CautionDialog target={target} patientId={patientId} onClose={() => setTarget(null)} />
    </Section>
  );
}
