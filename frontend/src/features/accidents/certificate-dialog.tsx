"use client";

import { useRef, useState } from "react";
import { FormDialog, SEPARATOR, type FormField } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { useDiseases } from "@/features/diseases/disease";
import { textOrNull } from "@/features/settings/master-values";
import { graphql } from "@/gql";
import type {
  AccidentCertificateInput,
  CertificateDocumentFieldsFragment,
  PrepareAccidentCertificateQuery,
} from "@/gql/graphql";
import { addDays, addMonths, daysBetween, formatPeriod, formatShortDate, toLocal } from "@/lib/format";
import { useDoctors } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import type { Certificate, TrafficAccident } from "./accidents";
import { CertificateSheet, type CertificateSheetData } from "./certificate-sheets";
import { CERTIFICATE_OUTCOMES } from "./types";

const PREPARE = graphql(`
  query PrepareAccidentCertificate($accidentId: Long!, $from: Date!, $to: Date!) {
    prepareAccidentCertificate(accidentId: $accidentId, from: $from, to: $to) {
      certificate {
        id
        status
        doctorId
        periodStart
        periodEnd
        treatmentStartedOn
        inpatientDays
        outpatientActualDays
        course
        findings
        initialConsciousness
        preExisting
        fixationKind
        fixationFrom
        fixationTo
        attendantReason
        attendantFrom
        attendantTo
        residualDisability
        outcome
        healedOn
      }
      diseases {
        patientDiseaseId
      }
      previous {
        certificate {
          periodStart
          course
        }
      }
      recorded {
        inpatientDays
        outpatientActualDays
        inpatientFrom
        inpatientTo
        outpatientFrom
        outpatientTo
      }
    }
  }
`);

const SAVE = graphql(`
  mutation SaveAccidentCertificate($accidentId: Long!, $id: Long, $input: AccidentCertificateInput!) {
    saveAccidentCertificate(accidentId: $accidentId, id: $id, input: $input) {
      certificate {
        id
      }
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmAccidentCertificate($id: Long!) {
    confirmAccidentCertificate(id: $id) {
      certificate {
        id
      }
    }
  }
`);

const DOCUMENT = graphql(`
  query AccidentCertificateDocument($id: Long!) {
    accidentCertificate(id: $id) {
      ...CertificateDocumentFields
    }
  }
`);

graphql(`
  fragment CertificateDocumentFields on AccidentCertificateDocument {
    patientName
    patientBirthDate
    patientAddress
    institutionName
    institutionAddress
    institutionPhoneNumber
    certificate {
      ...CertificateFields
    }
  }
`);

/** 医師だけが確定できる。ほかの職員は、下書きを作って医師に頼む（BR-332） */
const CONFIRMED = "確定する";
export const savingField = (isDoctor: boolean, width: FormField["width"] = "half"): FormField => ({
  name: "saving",
  label: "保存のしかた",
  type: "select",
  options: isDoctor ? [CONFIRMED, "下書きのまま残す"] : ["下書きを保存して、医師に頼む"],
  required: true,
  width,
});
export const isConfirming = (saving: string | undefined) => saving === CONFIRMED;
export const initialSaving = (isDoctor: boolean) => (isDoctor ? CONFIRMED : "下書きを保存して、医師に頼む");

const lastDayOf = (month: string) => addDays(addMonths(`${month}-01`, 1), -1);

type Props = {
  accident: TrafficAccident["accident"];
  /** 診断書の初日の月 */
  month: string;
  today: string;
  isDoctor: boolean;
  onClose: () => void;
};

/** D31 自賠責の診断書（UC-083）。期間を変えると、日数と初期値を数え直す */
export function CertificateDialog(props: Props) {
  const { accident, month } = props;
  const [months, setMonths] = useState(1);
  const to = lastDayOf(addMonths(`${month}-01`, months - 1).slice(0, 7));
  const { data } = useData(PREPARE, { accidentId: accident.id, from: `${month}-01`, to });
  const diseases = useDiseases(accident.patientId).data?.patientDiseases;
  const draft = data?.prepareAccidentCertificate;
  // 期間を変えた直後は、前の期間の内容が残っている
  if (!diseases || !draft || (months === 2 && draft.certificate.periodEnd <= lastDayOf(month))) return null;
  // 治癒が近いときだけ、続いた 2 か月を 1 枚にできる（BR-330）
  const nextMonth = addMonths(`${month}-01`, 1).slice(0, 7);
  const canExtend = draft.certificate.id === 0 && months === 1 && accident.endedOn?.startsWith(nextMonth);
  return (
    <CertificateForm
      key={months}
      {...props}
      draft={draft}
      diseases={diseases
        .map(({ disease }) => disease)
        .filter((disease) => disease.patientTrafficAccidentId === accident.id)}
      onExtend={canExtend ? () => setMonths(2) : undefined}
    />
  );
}

function CertificateForm({
  accident,
  today,
  isDoctor,
  draft: { certificate, diseases: listed, previous, recorded },
  diseases,
  onExtend,
  onClose,
}: Props & {
  draft: PrepareAccidentCertificateQuery["prepareAccidentCertificate"];
  diseases: { id: number; displayName: string }[];
  onExtend?: () => void;
}) {
  const act = useAction();
  const doctors = useDoctors(today);
  /** 保存した下書き。確定で断られて、もう一度保存するときに使う */
  const savedId = useRef(certificate.id || null);
  const isRevision = certificate.status === "確定";
  const { periodStart } = certificate;
  // 下書きを作ったあとで治療が終わったら、末日をその日にする。月末を待たずに確定できる
  const { endedOn } = accident;
  const isShortened = !isRevision && !!endedOn && endedOn >= periodStart && endedOn < certificate.periodEnd;
  const periodEnd = isShortened ? endedOn : certificate.periodEnd;
  const limit = daysBetween(periodStart, periodEnd) + 1;
  const isEarly = periodEnd > today;
  const text = (name: string, label: string, required: boolean): FormField => ({
    name,
    label,
    type: "textarea",
    required,
    maxLength: 2000,
  });

  return (
    <FormDialog
      open
      wide
      onOpenChange={onClose}
      title={isRevision ? "診断書の新しい版" : "自賠責の診断書"}
      description={
        isRevision
          ? "確定した診断書は変えられません。直した内容で新しい版を作り、古い版も残します。"
          : `${formatPeriod(periodStart, periodEnd)}　外来と入院を 1 枚にまとめます。`
      }
      fields={[
        {
          name: "diseases",
          label: "載せる傷病名",
          type: "multi",
          options: diseases.map(({ id, displayName }) => ({ value: String(id), label: displayName })),
          required: true,
        },
        { name: "treatmentStartedOn", label: "治療の開始日", type: "date", required: true, width: "third" },
        { name: "inpatientDays", label: "入院の日数", type: "number", unit: "日", required: true, width: "third" },
        { name: "outpatientDays", label: "通院の実日数", type: "number", unit: "日", required: true, width: "third" },
        text("course", "症状の経過、治療の内容、今後の見通し", isDoctor),
        text("findings", "主な検査の所見", false),
        { name: "initialConsciousness", label: "初診時の意識障害", required: true, maxLength: 500, width: "half" },
        { name: "preExisting", label: "前からの病気と障害", required: true, maxLength: 500, width: "half" },
        { name: "fixationKind", label: "固定具の種類", maxLength: 100, width: "third" },
        { name: "fixationFrom", label: "固定した初日", type: "date", width: "third", when: (v) => !!v.fixationKind },
        { name: "fixationTo", label: "固定した末日", type: "date", width: "third", when: (v) => !!v.fixationKind },
        { name: "attendantReason", label: "付き添いが必要だった理由", maxLength: 500, width: "third" },
        {
          name: "attendantFrom",
          label: "付き添いの初日",
          type: "date",
          width: "third",
          when: (v) => !!v.attendantReason,
        },
        {
          name: "attendantTo",
          label: "付き添いの末日",
          type: "date",
          width: "third",
          when: (v) => !!v.attendantReason,
        },
        {
          name: "residualDisability",
          label: "後遺障害の見込み",
          type: "select",
          options: ["なし", "あり", "未定"],
          required: true,
          width: "half",
        },
        {
          name: "outcome",
          label: "転帰",
          type: "select",
          options: CERTIFICATE_OUTCOMES,
          required: true,
          width: "half",
        },
        {
          name: "healedOn",
          label: "治癒した日、または治癒の見込みの日",
          type: "date",
          width: "half",
          when: (v) => v.outcome === "治癒" || v.outcome === "継続",
        },
        {
          name: "doctorId",
          label: "確定する医師",
          type: "select",
          options: doctors,
          required: true,
          width: "half",
          when: () => !isDoctor,
        },
        savingField(isDoctor),
      ]}
      initial={{
        diseases: listed.map(({ patientDiseaseId }) => patientDiseaseId).join(SEPARATOR),
        treatmentStartedOn: certificate.treatmentStartedOn,
        inpatientDays: String(certificate.inpatientDays),
        outpatientDays: String(certificate.outpatientActualDays),
        course: certificate.course,
        findings: certificate.findings ?? "",
        initialConsciousness: certificate.initialConsciousness,
        preExisting: certificate.preExisting,
        fixationKind: certificate.fixationKind ?? "",
        fixationFrom: certificate.fixationFrom ?? "",
        fixationTo: certificate.fixationTo ?? "",
        attendantReason: certificate.attendantReason ?? "",
        attendantFrom: certificate.attendantFrom ?? "",
        attendantTo: certificate.attendantTo ?? "",
        residualDisability: certificate.residualDisability,
        outcome: certificate.outcome,
        healedOn: certificate.healedOn ?? "",
        doctorId: String(certificate.doctorId || ""),
        saving: isEarly && isDoctor ? "下書きのまま残す" : initialSaving(isDoctor),
      }}
      validate={(v) => {
        const check = (value: string, days: number) =>
          Number(value) > limit
            ? `期間の日数（${limit}日）を超えています。`
            : isConfirming(v.saving) && Number(value) !== days
              ? `記録では ${days}日です。記録のほうが違うときは、先に記録を直してください。`
              : undefined;
        return {
          inpatientDays: check(v.inpatientDays, recorded.inpatientDays),
          outpatientDays: check(v.outpatientDays, recorded.outpatientActualDays),
          healedOn: v.outcome === "治癒" && !v.healedOn ? "治癒した日を入れてください。" : undefined,
          saving:
            isConfirming(v.saving) && isEarly
              ? `期間の末日（${formatShortDate(periodEnd)}）が来てから、確定してください。治療が終わったときは、先に「治療の終わり」を登録してください。`
              : undefined,
        };
      }}
      note={() => (
        <div className="flex flex-col gap-2.5">
          {diseases.length === 0 && (
            <Notice tone="problem">
              この事故にひも付いた傷病名がありません。「疾患」の画面で、先に事故を指定してください。
            </Notice>
          )}
          {onExtend && (
            <Notice tone="info" title="次の月で治療が終わっています" action="2 か月分にする" onAction={onExtend}>
              次の月と合わせて、1 枚にできます。書いた内容は、初めからになります。
            </Notice>
          )}
          {previous && certificate.id === 0 && (
            <Notice tone="info" title={`前の診断書（${formatShortDate(previous.certificate.periodStart)}～）`}>
              {previous.certificate.course}
            </Notice>
          )}
        </div>
      )}
      onSave={async (v) => {
        const period = (name: string, isUsed: unknown) => (isUsed ? textOrNull(v[name]) : null);
        const [hasStay, hasVisit] = [Number(v.inpatientDays) > 0, Number(v.outpatientDays) > 0];
        const input: AccidentCertificateInput = {
          periodStart,
          periodEnd,
          treatmentStartedOn: v.treatmentStartedOn,
          patientDiseaseIds: v.diseases.split(SEPARATOR).filter(Boolean).map(Number),
          inpatientDays: Number(v.inpatientDays),
          inpatientFrom: hasStay ? recorded.inpatientFrom : null,
          inpatientTo: hasStay ? recorded.inpatientTo : null,
          outpatientActualDays: Number(v.outpatientDays),
          outpatientFrom: hasVisit ? recorded.outpatientFrom : null,
          outpatientTo: hasVisit ? recorded.outpatientTo : null,
          course: v.course,
          findings: textOrNull(v.findings),
          initialConsciousness: v.initialConsciousness,
          preExisting: v.preExisting,
          fixationKind: textOrNull(v.fixationKind),
          fixationFrom: period("fixationFrom", v.fixationKind),
          fixationTo: period("fixationTo", v.fixationKind),
          attendantReason: textOrNull(v.attendantReason),
          attendantFrom: period("attendantFrom", v.attendantReason),
          attendantTo: period("attendantTo", v.attendantReason),
          residualDisability: v.residualDisability as AccidentCertificateInput["residualDisability"],
          outcome: v.outcome as AccidentCertificateInput["outcome"],
          healedOn: v.outcome === "治癒" || v.outcome === "継続" ? textOrNull(v.healedOn) : null,
          doctorId: isDoctor ? null : Number(v.doctorId),
        };
        const { saveAccidentCertificate } = await act(SAVE, { accidentId: accident.id, id: savedId.current, input });
        savedId.current = saveAccidentCertificate.certificate.id;
        if (isConfirming(v.saving)) await act(CONFIRM, { id: savedId.current });
        onClose();
      }}
    />
  );
}

export function toCertificateSheet({ certificate: c, diseases, doctorName }: Certificate): CertificateSheetData {
  const span = (from: string | null, to: string | null) => (from || to ? `　${formatPeriod(from, to)}` : "");
  return {
    periodStart: c.periodStart,
    periodEnd: c.periodEnd,
    treatmentStartedOn: c.treatmentStartedOn,
    diseases: diseases.map(({ displayName, startedOn }) => ({ name: displayName, startedOn })),
    course: c.course,
    findings: c.findings ?? undefined,
    initialConsciousness: c.initialConsciousness,
    preExisting: c.preExisting,
    residualDisability: c.residualDisability,
    inpatientDays: c.inpatientDays,
    outpatientDays: c.outpatientActualDays,
    fixation: c.fixationKind ? `${c.fixationKind}${span(c.fixationFrom, c.fixationTo)}` : undefined,
    attendantReason: c.attendantReason ? `${c.attendantReason}${span(c.attendantFrom, c.attendantTo)}` : undefined,
    outcome: c.outcome,
    healedOn: c.healedOn ?? undefined,
    doctor: doctorName,
    confirmedAt: c.confirmedAt ? toLocal(c.confirmedAt) : undefined,
  };
}

type Document = CertificateDocumentFieldsFragment;
export const personOf = (d: Pick<Document, "patientName" | "patientBirthDate" | "patientAddress">) => ({
  name: d.patientName,
  birthDate: d.patientBirthDate ?? undefined,
  address: d.patientAddress ?? undefined,
});
export const institutionOf = (
  d: Pick<Document, "institutionName" | "institutionAddress" | "institutionPhoneNumber">,
) => ({ name: d.institutionName, address: d.institutionAddress, phone: d.institutionPhoneNumber });

/** 発行した診断書の 1 枚 */
export const CertificatePage = ({ document }: { document: Document }) => (
  <CertificateSheet
    certificate={toCertificateSheet(document.certificate)}
    patient={personOf(document)}
    institution={institutionOf(document)}
  />
);

/** 確定した診断書のプレビュー。患者に渡す写しなので、同意は確かめない */
export function CertificatePrint({
  id,
  patientNumber,
  onClose,
}: {
  id: number;
  patientNumber: string;
  onClose: () => void;
}) {
  const { data } = useData(DOCUMENT, { id });
  return (
    <PrintDialog
      open={data !== undefined}
      onOpenChange={onClose}
      title="診断書のプレビュー"
      fileName={["診断書", patientNumber]}
    >
      {data && <CertificatePage document={data.accidentCertificate} />}
    </PrintDialog>
  );
}
