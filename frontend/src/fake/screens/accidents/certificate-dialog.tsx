"use client";

import { FormDialog, SEPARATOR, type FormField, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { FINDING_COLUMNS, findingError } from "@/features/accidents/forms";
import {
  CERTIFICATE_OUTCOMES,
  type Accident,
  type AccidentCertificate,
  type DisabilityCertificate,
  type DisabilityFinding,
} from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import { daysIn } from "@/fake/cost-calendar";
import { addMonths, daysBetween, formatShortDate } from "@/lib/format";
import { useAccidents } from "./use-accidents";

const lastDayOf = (month: string) => `${month}-${String(daysIn(month)).padStart(2, "0")}`;
const HALF = "half" as const;

/** 事故の分の、入院と通院の日数（BR-331）。同じ日の受診は 1 日と数える */
export function countDays(data: FakeData, accident: Accident, from: string, to: string) {
  const visits = new Set(
    data.sessions
      .filter((s) => s.patientId === accident.patientId)
      .map((s) => ({ on: s.scheduledAt.slice(0, 10), accounting: data.accountings.find((a) => a.sessionId === s.id) }))
      .filter(
        ({ on, accounting }) =>
          on >= from &&
          on <= to &&
          accounting?.units.some((unit) => unit.insurance?.includes(formatShortDate(accident.accidentDate))),
      )
      .map(({ on }) => on),
  );
  const inpatient = data.hospitalizations
    .filter((h) => h.patientId === accident.patientId && h.admittedOn && h.admittedOn >= accident.accidentDate)
    .reduce((sum, h) => {
      const end = [h.dischargedOn ?? data.now.slice(0, 10), to].sort()[0];
      const start = [h.admittedOn!, from].sort()[1];
      return end < start ? sum : sum + daysBetween(start, end) + 1;
    }, 0);
  return { outpatient: visits.size, inpatient };
}

/** 医師だけが確定できる。ほかの職員は、下書きを作って医師に頼む（BR-332） */
const savingField = (isDoctor: boolean): FormField => ({
  name: "saving",
  label: "保存のしかた",
  type: "select",
  options: isDoctor ? ["確定する", "下書きのまま残す"] : ["下書きを保存して、医師に頼む"],
  required: true,
  width: HALF,
});

const outcomeOf = (accident: Accident): AccidentCertificate["outcome"] =>
  accident.status === "治療中" ? "継続" : accident.status === "症状固定" ? "中止" : accident.status;

/** D31 自賠責の診断書（UC-083） */
export function CertificateDialog({
  accident,
  month,
  certificate,
  onClose,
}: {
  accident: Accident;
  month: string;
  /** 前に作ったもの。確定済みなら、新しい版を作る */
  certificate?: AccidentCertificate;
  onClose: () => void;
}) {
  const { data } = useFakeStore();
  const { isDoctor, saveCertificate } = useAccidents();
  const diseases = data.diseases.filter((d) => d.accidentId === accident.id);
  const start = [`${month}-01`, accident.firstVisitOn].sort()[1];
  const end = accident.endedOn?.startsWith(month) ? accident.endedOn : lastDayOf(month);
  const canExtend = !certificate && accident.status !== "治療中";
  const endOf = (v: FormValues) =>
    v.length === "2 か月分" ? lastDayOf(addMonths(`${month}-01`, 1).slice(0, 7)) : (certificate?.periodEnd ?? end);
  const previous = data.accidentCertificates
    .filter((c) => c.accidentId === accident.id && c.status === "確定" && c.periodEnd < start)
    .sort((a, b) => b.periodEnd.localeCompare(a.periodEnd))[0];
  const days = countDays(data, accident, start, end);
  const isRevision = certificate?.status === "確定";

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={isRevision ? "診断書の新しい版" : "自賠責の診断書"}
      description={
        isRevision
          ? "確定した診断書は変えられません。直した内容で新しい版を作り、古い版も残します。"
          : `${formatShortDate(start)}～${formatShortDate(end)}　外来と入院を 1 枚にまとめます。`
      }
      fields={[
        {
          name: "diseases",
          label: "載せる傷病名",
          type: "multi",
          options: diseases.map((d) => d.displayName),
          required: true,
        },
        {
          name: "length",
          label: "対象の期間",
          type: "select",
          options: ["1 か月分", "2 か月分"],
          required: true,
          width: HALF,
          when: () => canExtend,
        },
        { name: "treatmentStartedOn", label: "治療の開始日", type: "date", required: true, width: HALF },
        { name: "inpatientDays", label: "入院の日数", type: "number", unit: "日", required: true, width: HALF },
        { name: "outpatientDays", label: "通院の実日数", type: "number", unit: "日", required: true, width: HALF },
        {
          name: "course",
          label: "症状の経過、治療の内容、今後の見通し",
          type: "textarea",
          required: true,
          maxLength: 2000,
        },
        { name: "findings", label: "主な検査の所見", type: "textarea", maxLength: 2000 },
        { name: "initialConsciousness", label: "初診時の意識障害", required: true, width: HALF },
        { name: "preExisting", label: "前からの病気と障害", required: true, width: HALF },
        { name: "fixation", label: "固定具と期間", width: HALF },
        { name: "attendantReason", label: "付き添いが必要だった理由", width: HALF },
        {
          name: "residualDisability",
          label: "後遺障害の見込み",
          type: "select",
          options: ["なし", "あり", "未定"],
          required: true,
          width: HALF,
        },
        { name: "outcome", label: "転帰", type: "select", options: CERTIFICATE_OUTCOMES, required: true, width: HALF },
        {
          name: "healedOn",
          label: "治癒した日",
          type: "date",
          required: true,
          width: HALF,
          when: (v) => v.outcome === "治癒",
        },
        {
          name: "doctor",
          label: "医師",
          type: "select",
          options: data.doctors,
          required: true,
          width: HALF,
          when: () => !isDoctor,
        },
        savingField(isDoctor),
      ]}
      initial={{
        diseases: (certificate?.diseases.map((d) => d.name) ?? diseases.map((d) => d.displayName)).join(SEPARATOR),
        length: "1 か月分",
        treatmentStartedOn: certificate?.treatmentStartedOn ?? accident.firstVisitOn,
        inpatientDays: String(certificate?.inpatientDays ?? days.inpatient),
        outpatientDays: String(certificate?.outpatientDays ?? days.outpatient),
        course: certificate?.course ?? "",
        findings: certificate?.findings ?? "",
        initialConsciousness: certificate?.initialConsciousness ?? previous?.initialConsciousness ?? "なし",
        preExisting: certificate?.preExisting ?? previous?.preExisting ?? "なし",
        fixation: certificate?.fixation ?? "",
        attendantReason: certificate?.attendantReason ?? "",
        residualDisability: certificate?.residualDisability ?? previous?.residualDisability ?? "未定",
        outcome: certificate?.outcome ?? outcomeOf(accident),
        healedOn: certificate?.healedOn ?? accident.endedOn ?? "",
        doctor: certificate?.doctor ?? data.doctors[1],
        saving: isDoctor ? "確定する" : "下書きを保存して、医師に頼む",
      }}
      validate={(v) => {
        const total = countDays(data, accident, start, endOf(v));
        const limit = daysBetween(start, endOf(v)) + 1;
        const check = (value: string, recorded: number) =>
          Number(value) > limit
            ? `期間の日数（${limit}日）を超えています。`
            : v.saving === "確定する" && recorded > 0 && Number(value) !== recorded
              ? `記録では ${recorded}日です。記録のほうが違うときは、先に記録を直してください。`
              : undefined;
        return {
          inpatientDays: check(v.inpatientDays, total.inpatient),
          outpatientDays: check(v.outpatientDays, total.outpatient),
        };
      }}
      note={() => (
        <div className="flex flex-col gap-2.5">
          {diseases.length === 0 && (
            <Notice tone="problem">
              この事故にひも付いた傷病名がありません。「疾患」の画面で、先に事故を指定してください。
            </Notice>
          )}
          {previous && !certificate && (
            <Notice tone="info" title={`前の診断書（${formatShortDate(previous.periodStart)}～）`}>
              {previous.course}
            </Notice>
          )}
        </div>
      )}
      onSave={(v) => {
        const isConfirmed = v.saving === "確定する";
        saveCertificate(
          {
            accidentId: accident.id,
            periodStart: certificate?.periodStart ?? start,
            periodEnd: endOf(v),
            treatmentStartedOn: v.treatmentStartedOn,
            diseases: v.diseases.split(SEPARATOR).map((name) => ({
              name,
              startedOn: diseases.find((d) => d.displayName === name)?.startDate ?? v.treatmentStartedOn,
            })),
            course: v.course,
            findings: v.findings,
            initialConsciousness: v.initialConsciousness,
            preExisting: v.preExisting,
            residualDisability: v.residualDisability as AccidentCertificate["residualDisability"],
            inpatientDays: Number(v.inpatientDays),
            outpatientDays: Number(v.outpatientDays),
            fixation: v.fixation,
            attendantReason: v.attendantReason,
            outcome: v.outcome as AccidentCertificate["outcome"],
            healedOn: v.healedOn || undefined,
            doctor: isDoctor ? data.currentStaff : v.doctor,
            status: isConfirmed ? "確定" : "下書き",
            confirmedAt: isConfirmed ? data.now : undefined,
          },
          certificate,
        );
        onClose();
      }}
    />
  );
}

/** D36 後遺障害診断書（UC-089 の手順 3～7） */
export function DisabilityDialog({
  accident,
  certificate,
  onClose,
}: {
  accident: Accident;
  certificate?: DisabilityCertificate;
  onClose: () => void;
}) {
  const { data } = useFakeStore();
  const { isDoctor, saveDisabilityCertificate } = useAccidents();
  const diseases = data.diseases.filter((d) => d.accidentId === accident.id);
  const days = countDays(data, accident, accident.firstVisitOn, accident.endedOn!);
  const isRevision = certificate?.status === "確定";

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={isRevision ? "後遺障害診断書の新しい版" : "後遺障害診断書"}
      description={`受傷日 ${formatShortDate(accident.accidentDate)}　症状固定日 ${formatShortDate(accident.endedOn!)}　等級は書きません。`}
      fields={[
        { name: "diseaseNames", label: "傷病名", required: true, maxLength: 1000 },
        { name: "occupation", label: "職業", width: "third" },
        { name: "inpatientDays", label: "自院の入院", type: "number", unit: "日", required: true, width: "third" },
        { name: "outpatientDays", label: "自院の通院", type: "number", unit: "日", required: true, width: "third" },
        { name: "preExisting", label: "前からあった障害", required: true, maxLength: 1000 },
        { name: "subjectiveSymptoms", label: "自覚症状", type: "textarea", required: true, maxLength: 2000 },
        {
          name: "objectiveFindings",
          label: "他覚的な所見と検査の結果",
          type: "textarea",
          required: true,
          maxLength: 2000,
        },
        { name: "findings", label: "部位ごとの所見", type: "rows", columns: FINDING_COLUMNS },
        { name: "prospect", label: "今後の見通し", type: "textarea", required: true, maxLength: 1000 },
        {
          name: "doctor",
          label: "医師",
          type: "select",
          options: data.doctors,
          required: true,
          width: HALF,
          when: () => !isDoctor,
        },
        savingField(isDoctor),
      ].map((field) =>
        // 下書きは、書きかけでも保存できる
        !isDoctor && ["objectiveFindings", "prospect"].includes(field.name)
          ? ({ ...field, required: false } as FormField)
          : (field as FormField),
      )}
      initial={{
        diseaseNames: certificate?.diseaseNames ?? diseases.map((d) => d.displayName).join("、"),
        occupation: certificate?.occupation ?? "",
        inpatientDays: String(certificate?.inpatientDays ?? days.inpatient),
        outpatientDays: String(certificate?.outpatientDays ?? days.outpatient),
        preExisting: certificate?.preExisting ?? "なし",
        subjectiveSymptoms: certificate?.subjectiveSymptoms ?? "",
        objectiveFindings: certificate?.objectiveFindings ?? "",
        prospect: certificate?.prospect ?? "",
        findings: certificate?.findings.length ? JSON.stringify(certificate.findings) : "",
        doctor: certificate?.doctor ?? data.doctors[1],
        saving: isDoctor ? "確定する" : "下書きを保存して、医師に頼む",
      }}
      validate={(v) => ({
        findings: v.saving === "確定する" && v.findings ? findingError(JSON.parse(v.findings)) : undefined,
      })}
      onSave={(v) => {
        const isConfirmed = v.saving === "確定する";
        saveDisabilityCertificate(
          {
            accidentId: accident.id,
            symptomFixedOn: accident.endedOn!,
            occupation: v.occupation,
            diseaseNames: v.diseaseNames,
            inpatientDays: Number(v.inpatientDays),
            outpatientDays: Number(v.outpatientDays),
            preExisting: v.preExisting,
            subjectiveSymptoms: v.subjectiveSymptoms,
            objectiveFindings: v.objectiveFindings,
            prospect: v.prospect,
            findings: v.findings ? (JSON.parse(v.findings) as DisabilityFinding[]) : [],
            doctor: isDoctor ? data.currentStaff : v.doctor,
            status: isConfirmed ? "確定" : "下書き",
            confirmedAt: isConfirmed ? data.now : undefined,
          },
          certificate,
        );
        onClose();
      }}
    />
  );
}
