"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { SessionStatusBadge } from "@/components/session-status-badge";
import { CostEstimateDialog, NearLimitNotice } from "@/features/estimates/cost-estimate-dialog";
import { PatientLanguageBadges } from "@/features/languages/language-badges";
import { AlertBadges } from "@/features/patient/alert-badges";
import { insuranceLabel } from "@/features/patient/insurance-label";
import { graphql } from "@/gql";
import type { DeclarationFragment, QualificationStateQuery, SessionRowFragment } from "@/gql/graphql";
import { formatAge, formatShortDate, formatTime } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { DeclarationDialog } from "./declaration-dialog";
import { QualificationDialog } from "./qualification-dialog";
import { qualificationState } from "./qualification-state";
import { ReceptionDialog } from "./reception-dialog";
import { UnverifiedInsuranceDialog } from "./unverified-insurance-dialog";

const CANCEL_SESSION = graphql(`
  mutation CancelSession($id: Long!) {
    cancelSession(id: $id)
  }
`);

const QUALIFICATION_STATE = graphql(`
  query QualificationState($patientId: Long!, $yearMonth: String!) {
    patientInsurances(patientId: $patientId) {
      current {
        burdenRate
        insurance {
          insuranceSystem
        }
      }
    }
    missingQualification(patientId: $patientId) {
      openDeclarations {
        ...Declaration
      }
    }
    unverifiedClaim(patientId: $patientId, yearMonth: $yearMonth) {
      kind
      insurerNumber
      symbol
      number
      remarks
      missingItems
      insurance {
        id
      }
    }
  }

  fragment Declaration on QualificationDeclaration {
    id
    isOral
    content
    insuranceKind
    insurerName
    employerName
    address
    phone
    contactedOn
    claimInsuranceId
  }
`);

const CONFIRM_MANUALLY = graphql(`
  mutation ConfirmManually($patientId: Long!) {
    confirmInsuranceManually(patientId: $patientId, targetKind: "保険証") {
      id
    }
  }
`);

type Opened = "資格確認" | "申立書" | "仮の保険" | "受付" | "取消" | "見込み";

/** 右の操作欄。一覧で選んだ受付への操作を並べる。 */
export function SessionPanel({
  row,
  now,
  onCancelled,
}: {
  row: SessionRowFragment;
  now: string;
  onCancelled: () => void;
}) {
  const router = useRouter();
  const act = useAction();
  const [opened, setOpened] = useState<Opened | null>(null);
  const { session, patient, alerts, visitPurpose } = row;
  const isToday = session.scheduledAt.startsWith(now.slice(0, 10));
  const isDone = session.status === "会計待" || session.status === "会計済";
  const state = useData(
    QUALIFICATION_STATE,
    { patientId: patient.id, yearMonth: now.slice(0, 7) },
    { enabled: isToday },
  );
  const declaration = state.data?.missingQualification.openDeclarations.at(-1);
  const close = () => setOpened(null);

  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}　{formatAge(patient.birthDate, now)} {patient.sex}
        </p>
        <div className="mt-2 flex flex-wrap gap-1 empty:hidden">
          <AlertBadges patientId={patient.id} alerts={alerts} />
          <PatientLanguageBadges patientId={patient.id} />
        </div>
        <div className="mt-2 flex items-center gap-2">
          <SessionStatusBadge status={session.status} />
          <span className="text-xs text-muted-foreground">
            {formatTime(session.scheduledAt)}　{visitPurpose.name}
          </span>
        </div>
        {session.patientMemo && (
          <p className="mt-3 rounded-lg bg-paper px-3 py-2 whitespace-pre-wrap">{session.patientMemo}</p>
        )}
      </div>

      {isToday && (
        <Loaded query={state}>
          {(data) => <QualificationState data={data} row={row} now={now} onOpen={setOpened} />}
        </Loaded>
      )}

      <NearLimitNotice patientId={patient.id} encounter={{ sessionId: session.id }} />
      <ActionGroup>
        <ActionItem onClick={() => router.push(`/sessions/${session.id}`)}>カルテを開く</ActionItem>
        <ActionItem
          disabled={!isDone}
          title={isDone ? undefined : "診察が終わると開けます"}
          onClick={() => router.push(`/billing/outpatient/${session.id}`)}
        >
          会計を開く
        </ActionItem>
        <ActionItem onClick={() => setOpened("見込み")}>費用の見込み</ActionItem>
      </ActionGroup>
      <ActionGroup>
        <ActionItem onClick={() => setOpened("受付")}>受付の内容を直す</ActionItem>
        {session.status === "受付" && <ActionItem onClick={() => setOpened("取消")}>受付を取り消す</ActionItem>}
      </ActionGroup>

      {opened === "見込み" && (
        <CostEstimateDialog patientId={patient.id} encounter={{ sessionId: session.id }} onClose={close} />
      )}
      {opened === "受付" && <ReceptionDialog now={now} session={row} onClose={close} />}
      {opened === "資格確認" && (
        <QualificationDialog
          today={now.slice(0, 10)}
          patient={{ id: patient.id, name: patient.name, detail: patient.patientNumber }}
          onClose={close}
          onDeclare={() => setOpened("申立書")}
        />
      )}
      {opened === "申立書" && <DeclarationDialog patientId={patient.id} declaration={declaration} onClose={close} />}
      {opened === "仮の保険" && (
        <UnverifiedInsuranceDialog
          patientId={patient.id}
          yearMonth={now.slice(0, 7)}
          isPast={state.data?.unverifiedClaim?.kind === "過去の資格"}
          onClose={close}
        />
      )}
      <ConfirmDialog
        open={opened === "取消"}
        onOpenChange={close}
        title="受付を取り消しますか"
        description={`${patient.name} さんの ${formatTime(session.scheduledAt)} ${visitPurpose.name} の受付を削除します。元に戻せません。`}
        action="受付を取り消す"
        onConfirm={async () => {
          await act(CANCEL_SESSION, { id: session.id });
          onCancelled();
        }}
      />
    </>
  );
}

/** 今日の照会で、そのままにはできない結果が出たとき */
const TITLES: Record<string, string> = {
  変更あり: "登録の保険と違うところがあります",
  無効: "資格を失っています",
};

/** 今日、保険の資格を確かめたか。確かめるまでは琥珀色で知らせる */
function QualificationState({
  data,
  row: { patient, qualification },
  now,
  onOpen,
}: {
  data: QualificationStateQuery;
  row: SessionRowFragment;
  now: string;
  onOpen: (dialog: Opened) => void;
}) {
  const act = useAction();
  const { isSending, error, submit } = useSubmit();
  const declaration = data.missingQualification.openDeclarations.at(-1);
  if (declaration) return <Unverified declaration={declaration} claim={data.unverifiedClaim} onOpen={onOpen} />;

  const { current } = data.patientInsurances;
  const label = current ? insuranceLabel({ ...current.insurance, burdenRate: current.burdenRate }) : "保険の登録なし";
  const state = qualificationState(qualification, now.slice(0, 10));
  const { insuranceConfirmedAt: confirmedAt } = qualification;

  if (state === "確認済") {
    return (
      <>
        <Notice tone="done" title={label}>
          {formatTime(confirmedAt!)} に資格を確認
        </Notice>
        <ActionGroup>
          <ActionItem onClick={() => onOpen("資格確認")}>資格を確認し直す</ActionItem>
        </ActionGroup>
      </>
    );
  }
  return (
    <>
      <Notice
        tone={state === "未確認" ? "pending" : "problem"}
        title={TITLES[state] ?? "資格をまだ確認していません"}
        action={state === "未確認" ? "資格を確認する" : "もう一度確認する"}
        onAction={() => onOpen("資格確認")}
      >
        {label}
        <br />
        {confirmedAt ? `前回の確認 ${formatShortDate(confirmedAt)}` : "これまでの確認の記録はありません"}
      </Notice>
      {error && <Notice tone="problem">{error}</Notice>}
      <ActionGroup>
        <ActionItem
          disabled={isSending || !current}
          onClick={() => submit(() => act(CONFIRM_MANUALLY, { patientId: patient.id }))}
        >
          保険証を目で見て確認した
        </ActionItem>
        <ActionItem onClick={() => onOpen("申立書")}>資格情報がないまま受け付ける</ActionItem>
      </ActionGroup>
    </>
  );
}

/** 申立書で受け付けた患者（UC-018）。月末までに分からないときの、請求の書き方も見せる（BR-255） */
function Unverified({
  declaration,
  claim,
  onOpen,
}: {
  declaration: DeclarationFragment;
  claim: QualificationStateQuery["unverifiedClaim"];
  onOpen: (dialog: Opened) => void;
}) {
  const needsProvisional = claim && claim.kind !== "現在の資格";
  return (
    <>
      <Notice tone="pending" title="資格は未確認です" action="もう一度確認する" onAction={() => onOpen("資格確認")}>
        {declaration.isOral ? "変更がないことを、口頭で確かめました。" : "申立書を受け取りました。"}
        通常の割合で会計します。
      </Notice>
      {needsProvisional && (
        <Notice tone="info" title="月末までに分からないときの請求">
          {claim.kind}
          <br />
          保険者番号 {claim.insurerNumber}
          <br />
          {claim.symbol && `記号 ${claim.symbol}　`}番号 {claim.number}
          <br />
          摘要欄 {claim.remarks.join("、")}
          {claim.missingItems.length > 0 && (
            <p className="mt-1 font-bold">まだ入っていないもの：{claim.missingItems.join("、")}</p>
          )}
        </Notice>
      )}
      <ActionGroup>
        <ActionItem onClick={() => onOpen("申立書")}>申立書を直す</ActionItem>
        {needsProvisional && (
          <ActionItem onClick={() => onOpen("仮の保険")}>
            {declaration.claimInsuranceId === null ? "仮の保険を登録する" : "仮の保険を直す"}
          </ActionItem>
        )}
      </ActionGroup>
    </>
  );
}
