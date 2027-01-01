"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientLayout, withPatient } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { AccidentDialog } from "@/features/accidents/accident-dialogs";
import { usePatientAccidents } from "@/features/accidents/accidents";
import { ForeignMedicinesSection } from "@/features/foreign-medicines/foreign-medicines-section";
import { LanguageSection } from "@/features/languages/language-section";
import { graphql } from "@/gql";
import { formatDate, formatDateTime } from "@/lib/format";
import { useData } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { BurdenRateDialog, OtherPaymentDialog } from "./burden-dialogs";
import { CautionsSection } from "./cautions-section";
import { COVERAGE_KINDS, coverageRows, PATIENT_COVERAGE, type CoverageRow, type CoverageTarget } from "./coverage";
import { CoverageDialog } from "./coverage-dialog";
import { PatientDialog } from "./patient-dialog";
import { PriorStaysSection } from "./prior-stays-section";

const CONFIRMATIONS = graphql(`
  query InsuranceConfirmations($patientId: Long!) {
    insuranceConfirmations(patientId: $patientId) {
      id
      targetKind
      method
      confirmedAt
      confirmedBy
    }
  }
`);

/** S11 個人（UC-014、UC-017、UC-019～022、UC-074） */
export const ProfileScreen = withPatient(function Profile({ patient, now }) {
  const [isEditing, setIsEditing] = useState(false);
  const [adding, setAdding] = useState<CoverageTarget | null>(null);
  const [isAddingAccident, setIsAddingAccident] = useState(false);
  const router = useRouter();
  const accidents = usePatientAccidents(patient.id).data?.patientTrafficAccidents;
  const today = now.slice(0, 10);

  return (
    <PatientLayout
      patientId={patient.id}
      now={now}
      currentTab="個人"
      panel={
        <>
          <h2 className="pl-1 text-[0.8125rem] font-bold">登録する</h2>
          <ActionGroup>
            {COVERAGE_KINDS.map((kind) => (
              <ActionItem key={kind} onClick={() => setAdding({ kind })}>
                {kind}
              </ActionItem>
            ))}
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
          <Item label="住所" value={[patient.postalCode, patient.address].filter(Boolean).join("　")} />
          <Item label="電話番号" value={patient.phoneNumber} />
          <Item label="旧氏名" value={patient.formerName} />
          <Item label="備考" value={[patient.isTest && "練習用の患者", patient.note].filter(Boolean).join("　")} />
        </dl>
      </Section>

      <LanguageSection patientId={patient.id} />
      <CautionsSection patientId={patient.id} today={today} />
      <ForeignMedicinesSection patientId={patient.id} today={today} />
      <CoverageSection patientId={patient.id} today={today} />
      <ConfirmationsSection patientId={patient.id} />
      <PriorStaysSection patientId={patient.id} />

      {isEditing && <PatientDialog patient={patient} onClose={() => setIsEditing(false)} />}
      {isAddingAccident && accidents && (
        <AccidentDialog
          patientId={patient.id}
          today={today}
          accidents={accidents.map(({ accident }) => accident)}
          onClose={(id) => {
            setIsAddingAccident(false);
            if (id) router.push(`/patients/${patient.id}/accidents?accident=${id}`);
          }}
        />
      )}
      {adding && (
        <CoverageDialog target={adding} patientId={patient.id} today={today} onClose={() => setAdding(null)} />
      )}
    </PatientLayout>
  );
});

function Item({ label, value }: { label: string; value: string | null }) {
  return (
    <>
      <dt className="text-muted-foreground">{label}</dt>
      <dd>{value || "―"}</dd>
    </>
  );
}

type Opened = { dialog: "直す" | "割合" | "他院の支払"; target: CoverageTarget };

function CoverageSection({ patientId, today }: { patientId: number; today: string }) {
  const query = useData(PATIENT_COVERAGE, { patientId });
  const [opened, setOpened] = useState<Opened | null>(null);
  const close = () => setOpened(null);

  return (
    <Section title="保険と公費" note="今日使えるものには「有効」と出ます">
      <Loaded query={query}>
        {(data) => (
          <>
            {data.patientInsurances.notices.map((notice) => (
              <Notice key={notice} tone="pending">
                {notice}
              </Notice>
            ))}
            {data.patientLimits.isBurdenZero && <Notice tone="info">今日の自己負担は、0 円として計算します。</Notice>}
            <DataTable
              rows={coverageRows(data, today)}
              title={(row) => row.target.kind}
              titleHeader="種類"
              empty="保険の登録はありません。自費として計算します。"
              columns={[
                {
                  header: "内容",
                  width: "w-2/5",
                  wrap: true,
                  cell: (row) => (
                    <>
                      {row.summary}
                      {row.warnings.map((warning) => (
                        <p key={warning} className="text-xs text-pending">
                          {warning}
                        </p>
                      ))}
                    </>
                  ),
                },
                { header: "期間", width: "w-40", cell: (row) => row.period },
                {
                  header: "状態",
                  width: "w-20",
                  cell: (row) =>
                    row.isActive ? <Badge variant="done">有効</Badge> : <Badge variant="outline">期間外</Badge>,
                },
                { header: "操作", width: "w-40", cell: (row) => <RowActions row={row} onOpen={setOpened} /> },
              ]}
            />
            {data.insuranceCombinations.length > 0 && (
              <p className="flex flex-wrap items-center gap-1.5 text-xs text-muted-foreground">
                会計で選べる組合せ：
                {data.insuranceCombinations.map((combination) => (
                  <Badge key={combination.id} variant="secondary">
                    {combination.name}
                  </Badge>
                ))}
              </p>
            )}
          </>
        )}
      </Loaded>
      {opened?.dialog === "直す" && (
        <CoverageDialog target={opened.target} patientId={patientId} today={today} onClose={close} />
      )}
      {opened?.dialog === "割合" && opened.target.kind === "医療保険" && opened.target.record && (
        <BurdenRateDialog insurance={opened.target.record} today={today} onClose={close} />
      )}
      {opened?.dialog === "他院の支払" && opened.target.kind === "公費" && opened.target.record && (
        <OtherPaymentDialog record={opened.target.record} today={today} onClose={close} />
      )}
    </Section>
  );
}

function RowActions({ row: { target }, onOpen }: { row: CoverageRow; onOpen: (opened: Opened) => void }) {
  const extra =
    target.kind === "医療保険"
      ? ("割合" as const)
      : target.kind === "公費" && target.record?.subsidy.isCeilingManaged
        ? ("他院の支払" as const)
        : null;
  return (
    <>
      <Button variant="ghost" size="xs" onClick={() => onOpen({ dialog: "直す", target })}>
        直す
      </Button>
      {extra && (
        <Button variant="ghost" size="xs" onClick={() => onOpen({ dialog: extra, target })}>
          {extra === "割合" ? "割合を変える" : extra}
        </Button>
      )}
    </>
  );
}

function ConfirmationsSection({ patientId }: { patientId: number }) {
  const query = useData(CONFIRMATIONS, { patientId });
  const nameOf = useStaffName();
  return (
    <Section title="資格の確認履歴" note="新しいものから 100 件まで">
      <Loaded query={query}>
        {({ insuranceConfirmations }) => (
          <DataTable
            rows={insuranceConfirmations.map((confirmation) => ({ ...confirmation, id: String(confirmation.id) }))}
            title={(row) => formatDateTime(row.confirmedAt)}
            titleHeader="確認した日時"
            columns={[
              { header: "対象", width: "w-32", cell: (row) => row.targetKind },
              { header: "方法", width: "w-48", cell: (row) => row.method },
              { header: "確認した人", width: "w-40", cell: (row) => nameOf(row.confirmedBy) },
            ]}
            empty="資格を確認した記録はありません。"
          />
        )}
      </Loaded>
    </Section>
  );
}
