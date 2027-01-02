"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { SessionStatusBadge } from "@/components/session-status-badge";
import type { Patient, Session } from "@/fake/types";
import { CautionBadges } from "@/fake/screens/patient/cautions";
import { insuranceLabel } from "@/features/patient/insurance-label";
import { formatAge, formatTime } from "@/lib/format";
import { claimWriting } from "./claim-writing";

/** 右の操作欄。一覧で選んだ受付への操作を並べる。 */
export function SessionPanel({
  session,
  patient,
  today,
  onCheckQualification,
  onOpenQualification,
  onDeclare,
  onStartConsultation,
  onEdit,
  onCancel,
}: {
  session?: Session;
  patient?: Patient;
  today: string;
  onCheckQualification: (session: Session) => void;
  onOpenQualification: () => void;
  onDeclare: () => void;
  onStartConsultation: (session: Session) => void;
  onEdit: () => void;
  onCancel: (session: Session) => void;
}) {
  const router = useRouter();
  const [isCancelling, setIsCancelling] = useState(false);

  if (!session || !patient) {
    return <EmptyPanel>一覧から患者を選ぶと、ここに操作が出ます。</EmptyPanel>;
  }

  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}　{formatAge(patient.birthDate, today)} {patient.sex}
        </p>
        <div className="mt-2 flex flex-wrap gap-1 empty:hidden">
          <CautionBadges patientId={patient.id} />
        </div>
        <div className="mt-2 flex items-center gap-2">
          <SessionStatusBadge status={session.status} />
          <span className="text-xs text-muted-foreground">
            {formatTime(session.scheduledAt)}　{session.visitPurpose}
          </span>
        </div>
        {session.patientMemo && <p className="mt-3 rounded-lg bg-paper px-3 py-2">{session.patientMemo}</p>}
      </div>

      <QualificationNotice
        session={session}
        patient={patient}
        onCheck={() => onCheckQualification(session)}
        onOpen={onOpenQualification}
        onDeclare={onDeclare}
      />

      <ActionGroup>
        <ActionItem
          onClick={() => {
            // 開くと「診察中」になる（UC-027 の手順 2）
            if (session.status === "受付") onStartConsultation(session);
            router.push(`/sessions/${session.id}`);
          }}
        >
          カルテを開く
        </ActionItem>
        <ActionItem
          disabled={session.status === "受付" || session.status === "診察中"}
          title={session.status === "会計待" || session.status === "会計済" ? undefined : "診察が終わると開けます"}
          onClick={() => router.push(`/billing/outpatient/${session.id}`)}
        >
          会計を開く
        </ActionItem>
      </ActionGroup>
      <ActionGroup>
        <ActionItem onClick={onEdit}>受付の内容を直す</ActionItem>
        {session.qualification.state === "一致" && (
          <ActionItem onClick={() => onCheckQualification(session)}>資格を確認し直す</ActionItem>
        )}
      </ActionGroup>
      {session.status === "受付" && (
        <ActionGroup>
          <ActionItem onClick={() => setIsCancelling(true)}>受付を取り消す</ActionItem>
        </ActionGroup>
      )}

      <ConfirmDialog
        open={isCancelling}
        onOpenChange={setIsCancelling}
        title="受付を取り消しますか"
        description={`${patient.name} さんの ${formatTime(session.scheduledAt)} ${session.visitPurpose} の受付を削除します。元に戻せません。`}
        action="受付を取り消す"
        onConfirm={() => onCancel(session)}
      />
    </>
  );
}

function QualificationNotice({
  session,
  patient,
  onCheck,
  onOpen,
  onDeclare,
}: {
  session: Session;
  patient: Patient;
  onCheck: () => void;
  onOpen: () => void;
  onDeclare: () => void;
}) {
  const { qualification } = session;
  switch (qualification.state) {
    case "一致":
      return null;
    case "変更あり":
      return (
        <Notice tone="problem" title="保険が登録と違います" action="違いを確かめる" onAction={onOpen}>
          登録：{insuranceLabel(patient.insurance)}
          <br />
          照会：{insuranceLabel(qualification.checked)}
        </Notice>
      );
    case "無効":
      return (
        <Notice tone="problem" title="資格を失っています" action="もう一度確認する" onAction={onCheck}>
          新しい保険を患者に確認してください。
        </Notice>
      );
    case "応答なし":
      return (
        <>
          <Notice tone="pending" title="資格を確認できません" action="もう一度確認する" onAction={onCheck}>
            オンライン資格確認から応答がありませんでした。
          </Notice>
          <ActionGroup>
            <ActionItem onClick={onDeclare}>資格情報がないまま受け付ける</ActionItem>
          </ActionGroup>
        </>
      );
    case "資格未確認": {
      const { known } = qualification.declaration;
      const { insurerNumber, number, remarks, missing } = claimWriting(qualification.declaration, patient);
      return (
        <>
          <Notice tone="pending" title="資格は未確認です" action="もう一度確認する" onAction={onCheck}>
            {known === "現在の資格" ? "変更がないことを確かめました。" : "申立書を受け取りました。"}
            通常の割合で会計します。
          </Notice>
          {known !== "現在の資格" && (
            <Notice tone="info" title="月末までに分からないときの請求">
              保険者番号 {insurerNumber}
              <br />
              番号 {number}
              <br />
              摘要欄 {remarks.join("、")}
              {missing.length > 0 && <p className="mt-1 font-bold">まだ入っていないもの：{missing.join("、")}</p>}
            </Notice>
          )}
          <ActionGroup>
            <ActionItem onClick={onDeclare}>申立書を直す</ActionItem>
          </ActionGroup>
        </>
      );
    }
    case "未確認":
      return <Notice tone="pending" title="資格をまだ確認していません" action="資格を確認する" onAction={onCheck} />;
  }
}
