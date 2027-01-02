"use client";

import { useRef } from "react";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { textOrNull } from "@/features/settings/master-values";
import { graphql } from "@/gql";
import type {
  EndAccidentTreatmentMutationVariables,
  PrepareResidualCertificateQuery,
  RecordResidualHandoverMutationVariables,
  ResidualCertificateInput,
  ResidualFindingInput,
} from "@/gql/graphql";
import { formatShortDate, toLocal } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import type { ResidualCertificate, TrafficAccident } from "./accidents";
import { initialSaving, institutionOf, isConfirming, personOf, savingField } from "./certificate-dialog";
import { DisabilitySheet, type DisabilitySheetData } from "./certificate-sheets";
import { FINDING_COLUMNS, findingError } from "./forms";
import { ENDINGS } from "./types";

// 治療の終わりと、後遺障害診断書（UC-089）

const END = graphql(`
  mutation EndAccidentTreatment(
    $accidentId: Long!
    $status: PatientTrafficAccidentStatus!
    $on: Date!
    $changedReason: String
  ) {
    endAccidentTreatment(accidentId: $accidentId, status: $status, on: $on, changedReason: $changedReason) {
      notices
    }
  }
`);

const RESUME = graphql(`
  mutation ResumeAccidentTreatment($accidentId: Long!, $reason: String!) {
    resumeAccidentTreatment(accidentId: $accidentId, reason: $reason) {
      notices
    }
  }
`);

const PREPARE = graphql(`
  query PrepareResidualCertificate($accidentId: Long!) {
    prepareResidualCertificate(accidentId: $accidentId) {
      certificate {
        id
        status
        occupation
        diseaseNames
        inpatientDays
        outpatientActualDays
        preExisting
        subjectiveSymptoms
        objectiveFindings
        prospect
        symptomFixedOn
      }
      findings {
        ...FindingFields
      }
      accidentDate
      recorded {
        inpatientFrom
        inpatientTo
        outpatientFrom
        outpatientTo
      }
    }
  }
`);

const SAVE = graphql(`
  mutation SaveResidualCertificate($accidentId: Long!, $id: Long, $input: ResidualCertificateInput!) {
    saveResidualCertificate(accidentId: $accidentId, id: $id, input: $input) {
      certificate {
        id
      }
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmResidualCertificate($id: Long!) {
    confirmResidualCertificate(id: $id) {
      certificate {
        id
      }
    }
  }
`);

const HAND_OVER = graphql(`
  mutation RecordResidualHandover(
    $id: Long!
    $to: ResidualDisabilityCertificateHandedTo!
    $on: Date!
    $accidentInsurerId: Long
  ) {
    recordResidualCertificateHandover(id: $id, to: $to, on: $on, accidentInsurerId: $accidentInsurerId) {
      certificate {
        id
      }
    }
  }
`);

const DOCUMENT = graphql(`
  query ResidualCertificateDocument($id: Long!) {
    residualCertificate(id: $id) {
      accidentDate
      patientName
      patientBirthDate
      patientAddress
      institutionName
      institutionAddress
      institutionPhoneNumber
      certificate {
        ...ResidualCertificateFields
      }
    }
  }
`);

/** 終わりの登録を取り消して、治療中に戻す（BR-360） */
const RESUMED = "治療中";

/** D35 治療の終わり（UC-089 の手順 1）。決めるのは医師だけ */
export function EndingDialog({
  accident,
  today,
  onClose,
}: {
  accident: TrafficAccident["accident"];
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const isChange = accident.status !== RESUMED;
  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title={isChange ? "治療の終わりを直す" : "治療の終わり"}
      description="保険会社が支払いをやめたことは、治療を終える理由になりません。"
      fields={[
        {
          name: "status",
          label: "終わり方",
          type: "select",
          options: [
            ...ENDINGS.map((value) => ({ value, label: value })),
            ...(isChange ? [{ value: RESUMED, label: "治療中に戻す" }] : []),
          ],
          required: true,
          width: "half",
        },
        {
          name: "endedOn",
          label: "日付",
          type: "date",
          required: true,
          width: "half",
          when: ({ status }) => status !== RESUMED,
        },
        { name: "reason", label: "直した理由", required: true, maxLength: 300, when: () => isChange },
      ]}
      initial={{ status: isChange ? accident.status : "", endedOn: accident.endedOn ?? today }}
      validate={({ status, endedOn }) => ({
        endedOn:
          status === RESUMED
            ? undefined
            : endedOn < accident.firstVisitOn
              ? "初診日より前にはできません。"
              : endedOn > today
                ? "未来の日付は選べません。"
                : undefined,
      })}
      note={({ status }) =>
        status === RESUMED ? (
          <Notice tone="info">終わりと一緒に付けた傷病名の転帰を消します。会計の確認も、示し直します。</Notice>
        ) : status === "症状固定" ? (
          <Notice tone="info">
            この後の診療は、自賠責では計算しません。後遺障害診断書を作れるようになります。等級は病院では決めません。
          </Notice>
        ) : (
          status && <Notice tone="info">この事故の続いている傷病名にも、同じ日の転帰を付けます。</Notice>
        )
      }
      action="登録"
      onSave={async ({ status, endedOn, reason }) => {
        await (status === RESUMED
          ? act(RESUME, { accidentId: accident.id, reason })
          : act(END, {
              accidentId: accident.id,
              status: status as EndAccidentTreatmentMutationVariables["status"],
              on: endedOn,
              changedReason: textOrNull(reason),
            }));
        onClose();
      }}
    />
  );
}

/** D36 後遺障害診断書（UC-089 の手順 3～7）。書くのも確定するのも医師 */
export function ResidualDialog({ accidentId, onClose }: { accidentId: number; onClose: () => void }) {
  const { data } = useData(PREPARE, { accidentId });
  return data && <ResidualForm accidentId={accidentId} draft={data.prepareResidualCertificate} onClose={onClose} />;
}

/** 下書きでは空でもよいが、確定するときには要る欄 */
const CONFIRMED_TEXTS = ["subjectiveSymptoms", "objectiveFindings", "prospect"];
const ANGLES = ["passiveRight", "passiveLeft", "activeRight", "activeLeft"] as const;

function ResidualForm({
  accidentId,
  draft: { certificate, findings, accidentDate, recorded },
  onClose,
}: {
  accidentId: number;
  draft: PrepareResidualCertificateQuery["prepareResidualCertificate"];
  onClose: () => void;
}) {
  const act = useAction();
  /** 保存した下書き。確定で断られて、もう一度保存するときに使う */
  const savedId = useRef(certificate.id || null);
  const isRevision = certificate.status === "確定";

  return (
    <FormDialog
      open
      wide
      onOpenChange={onClose}
      title={isRevision ? "後遺障害診断書の新しい版" : "後遺障害診断書"}
      description={`受傷日 ${formatShortDate(accidentDate)}　症状固定日 ${formatShortDate(certificate.symptomFixedOn)}　等級は書きません。`}
      fields={[
        { name: "diseaseNames", label: "傷病名", required: true, maxLength: 1000 },
        { name: "occupation", label: "職業", maxLength: 100, width: "third" },
        { name: "inpatientDays", label: "自院の入院", type: "number", unit: "日", required: true, width: "third" },
        {
          name: "outpatientDays",
          label: "自院の通院の実日数",
          type: "number",
          unit: "日",
          required: true,
          width: "third",
        },
        { name: "preExisting", label: "前からあった障害", required: true, maxLength: 1000 },
        { name: "subjectiveSymptoms", label: "自覚症状", type: "textarea", maxLength: 2000 },
        { name: "objectiveFindings", label: "他覚的な所見と検査の結果", type: "textarea", maxLength: 2000 },
        { name: "findings", label: "部位ごとの所見", type: "rows", columns: FINDING_COLUMNS },
        { name: "prospect", label: "今後の見通し", type: "textarea", maxLength: 1000 },
        savingField(true),
      ]}
      initial={{
        diseaseNames: certificate.diseaseNames,
        occupation: certificate.occupation ?? "",
        inpatientDays: String(certificate.inpatientDays),
        outpatientDays: String(certificate.outpatientActualDays),
        preExisting: certificate.preExisting,
        subjectiveSymptoms: certificate.subjectiveSymptoms,
        objectiveFindings: certificate.objectiveFindings,
        prospect: certificate.prospect,
        findings:
          findings.length > 0
            ? JSON.stringify(
                findings.map((finding) =>
                  Object.fromEntries(Object.entries(finding).map(([key, value]) => [key, String(value ?? "")])),
                ),
              )
            : "",
        saving: initialSaving(true),
      }}
      validate={(v) =>
        isConfirming(v.saving)
          ? {
              ...Object.fromEntries(
                CONFIRMED_TEXTS.map((name) => [name, v[name] ? undefined : "確定するには、書いてください。"]),
              ),
              findings: v.findings ? findingError(JSON.parse(v.findings)) : undefined,
            }
          : {}
      }
      onSave={async (v) => {
        const [hasStay, hasVisit] = [Number(v.inpatientDays) > 0, Number(v.outpatientDays) > 0];
        const input: ResidualCertificateInput = {
          occupation: textOrNull(v.occupation),
          diseaseNames: v.diseaseNames,
          inpatientDays: Number(v.inpatientDays),
          inpatientFrom: hasStay ? recorded.inpatientFrom : null,
          inpatientTo: hasStay ? recorded.inpatientTo : null,
          outpatientActualDays: Number(v.outpatientDays),
          outpatientFrom: hasVisit ? recorded.outpatientFrom : null,
          outpatientTo: hasVisit ? recorded.outpatientTo : null,
          preExisting: v.preExisting,
          subjectiveSymptoms: v.subjectiveSymptoms,
          objectiveFindings: v.objectiveFindings,
          prospect: v.prospect,
          findings: v.findings ? (JSON.parse(v.findings) as FormValues[]).map(toFinding) : [],
        };
        const { saveResidualCertificate } = await act(SAVE, { accidentId, id: savedId.current, input });
        savedId.current = saveResidualCertificate.certificate.id;
        if (isConfirming(v.saving)) await act(CONFIRM, { id: savedId.current });
        onClose();
      }}
    />
  );
}

const toFinding = (row: FormValues): ResidualFindingInput => ({
  kind: row.kind as ResidualFindingInput["kind"],
  site: row.site,
  movement: textOrNull(row.movement ?? ""),
  description: textOrNull(row.description ?? ""),
  ...Object.fromEntries(ANGLES.map((name) => [name, row[name] ? Number(row[name]) : null])),
});

/** 渡した日（UC-089 の手順 8）。患者に渡すときは、同意書がなくてよい（BR-363） */
export function HandoverDialog({
  id,
  accident: { insurers, consents },
  today,
  onClose,
}: {
  id: number;
  accident: TrafficAccident;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const hasConsent = (insurerId: string) =>
    consents.some(
      ({ consent, documents }) =>
        String(consent.trafficAccidentInsurerId) === insurerId &&
        consent.revokedOn === null &&
        documents.includes("後遺障害診断書"),
    );
  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title="後遺障害診断書を渡した日"
      fields={[
        {
          name: "handedTo",
          label: "渡した相手",
          type: "select",
          options: insurers.length > 0 ? ["患者", "保険会社"] : ["患者"],
          required: true,
          width: "half",
        },
        { name: "handedOn", label: "日付", type: "date", required: true, width: "half" },
        {
          name: "insurerId",
          label: "保険会社",
          type: "select",
          options: insurers.map(({ accidentInsurer, autoInsurer }) => ({
            value: String(accidentInsurer.id),
            label: autoInsurer.name,
          })),
          required: true,
          when: (v) => v.handedTo === "保険会社",
        },
      ]}
      initial={{ handedTo: "患者", handedOn: today, insurerId: String(insurers[0]?.accidentInsurer.id ?? "") }}
      validate={({ handedTo, insurerId }) => ({
        insurerId:
          handedTo === "保険会社" && !hasConsent(insurerId)
            ? "後遺障害診断書を渡す同意がありません。先に同意書を登録してください。"
            : undefined,
      })}
      action="登録"
      onSave={async ({ handedTo, handedOn, insurerId }) => {
        await act(HAND_OVER, {
          id,
          to: handedTo as RecordResidualHandoverMutationVariables["to"],
          on: handedOn,
          accidentInsurerId: insurerId ? Number(insurerId) : null,
        });
        onClose();
      }}
    />
  );
}

const toSheet = ({ certificate: c, findings, doctorName }: ResidualCertificate): DisabilitySheetData => ({
  symptomFixedOn: c.symptomFixedOn,
  occupation: c.occupation ?? undefined,
  diseaseNames: c.diseaseNames,
  inpatientDays: c.inpatientDays,
  outpatientDays: c.outpatientActualDays,
  preExisting: c.preExisting,
  subjectiveSymptoms: c.subjectiveSymptoms,
  objectiveFindings: c.objectiveFindings,
  prospect: c.prospect,
  findings: findings.map((finding) => ({
    kind: finding.kind,
    site: finding.site,
    movement: finding.movement ?? undefined,
    description: finding.description ?? undefined,
    ...Object.fromEntries(ANGLES.map((name) => [name, finding[name]?.toString()])),
  })),
  doctor: doctorName,
  confirmedAt: c.confirmedAt ? toLocal(c.confirmedAt) : undefined,
});

/** 確定した後遺障害診断書のプレビュー */
export function ResidualPrint({
  id,
  patientNumber,
  onClose,
}: {
  id: number;
  patientNumber: string;
  onClose: () => void;
}) {
  const document = useData(DOCUMENT, { id }).data?.residualCertificate;
  return (
    <PrintDialog
      open={document !== undefined}
      onOpenChange={onClose}
      title="後遺障害診断書のプレビュー"
      fileName={["後遺障害診断書", patientNumber, document?.certificate.certificate.symptomFixedOn]}
    >
      {document && (
        <DisabilitySheet
          certificate={toSheet(document.certificate)}
          accidentDate={document.accidentDate}
          patient={personOf(document)}
          institution={institutionOf(document)}
        />
      )}
    </PrintDialog>
  );
}
