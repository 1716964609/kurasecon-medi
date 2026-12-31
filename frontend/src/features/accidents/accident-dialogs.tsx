"use client";

import { FormDialog, SEPARATOR, type FormField, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { PATIENT_COVERAGE } from "@/features/patient/coverage";
import { usePatientFiles } from "@/features/files/patient-files";
import { isYes, textOrNull } from "@/features/settings/master-values";
import { graphql } from "@/gql";
import type { AccidentInsurerInput, DisclosureConsentInput, TrafficAccidentInput } from "@/gql/graphql";
import { formatShortDate, toOffset } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { insurerOptions, type Insurer, type TrafficAccident } from "./accidents";
import { ACCIDENT_FIELDS, consentFields, contactFields, insurerFields, NEW_INSURER, validateAccident } from "./forms";

const REGISTER = graphql(`
  mutation RegisterTrafficAccident(
    $patientId: Long!
    $input: TrafficAccidentInput!
    $accidentInsuranceId: Long
    $acceptsSameDate: Boolean
  ) {
    registerTrafficAccident(
      patientId: $patientId
      input: $input
      accidentInsuranceId: $accidentInsuranceId
      acceptsSameDate: $acceptsSameDate
    ) {
      accident {
        id
      }
    }
  }
`);

const CHANGE = graphql(`
  mutation ChangeTrafficAccident($id: Long!, $input: TrafficAccidentInput!) {
    changeTrafficAccident(id: $id, input: $input) {
      accident {
        id
      }
    }
  }
`);

const AUTO_INSURERS = graphql(`
  query AutoInsurers {
    autoInsurers {
      id
      name
    }
  }
`);

const REGISTER_AUTO_INSURER = graphql(`
  mutation RegisterAutoInsurer($input: AutoInsurerInput!) {
    registerAutoInsurer(input: $input) {
      id
    }
  }
`);

const ADD_INSURER = graphql(`
  mutation AddAccidentInsurer($accidentId: Long!, $input: AccidentInsurerInput!) {
    addAccidentInsurer(accidentId: $accidentId, input: $input) {
      accident {
        id
      }
    }
  }
`);

const CHANGE_INSURER = graphql(`
  mutation ChangeAccidentInsurer($id: Long!, $input: AccidentInsurerInput!) {
    changeAccidentInsurer(id: $id, input: $input) {
      accident {
        id
      }
    }
  }
`);

export const REGISTER_CONSENT = graphql(`
  mutation RegisterDisclosureConsent($accidentId: Long!, $input: DisclosureConsentInput!) {
    registerDisclosureConsent(accidentId: $accidentId, input: $input) {
      accident {
        id
      }
    }
  }
`);

const RECORD_CONTACT = graphql(`
  mutation RecordInsurerContact($accidentId: Long!, $input: InsurerContactInput!) {
    recordInsurerContact(accidentId: $accidentId, input: $input) {
      accident {
        id
      }
    }
  }
`);

/** 使える保険会社と共済組合 */
export const useAutoInsurers = () => useData(AUTO_INSURERS, {}).data?.autoInsurers;

const isWork = (relation: string | undefined) => relation === "仕事中" || relation === "通勤中";

const toAccidentInput = (v: FormValues): TrafficAccidentInput => ({
  accidentDate: v.accidentDate,
  accidentTime: textOrNull(v.accidentTime),
  firstVisitOn: v.firstVisitOn,
  workRelation: v.workRelation as TrafficAccidentInput["workRelation"],
  counterpart: v.counterpart as TrafficAccidentInput["counterpart"],
  situation: textOrNull(v.situation) as TrafficAccidentInput["situation"],
  policeReport: v.policeReport as TrafficAccidentInput["policeReport"],
  place: textOrNull(v.place),
  injuredSite: textOrNull(v.injuredSite),
  previousInstitution: textOrNull(v.previousInstitution),
  previousFirstVisitOn: v.previousInstitution ? textOrNull(v.previousFirstVisitOn) : null,
  memo: textOrNull(v.memo),
});

/** D26 交通事故の登録（UC-080） */
export function AccidentDialog({
  patientId,
  today,
  accidents,
  accident,
  onClose,
}: {
  patientId: number;
  today: string;
  /** この患者の、登録してある事故 */
  accidents: TrafficAccident["accident"][];
  /** 直すとき */
  accident?: TrafficAccident["accident"];
  onClose: (accidentId?: number) => void;
}) {
  const act = useAction();
  const { data } = useData(PATIENT_COVERAGE, { patientId }, { enabled: !accident });
  const workers = data?.patientInsurances.accidentInsurances ?? [];
  const hasSameDate = ({ accidentDate }: FormValues) =>
    !accident && accidents.some((other) => other.accidentDate === accidentDate);

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={accident ? "交通事故を直す" : "交通事故を登録"}
      description="分からないことは「不明」か空のままで登録し、あとで足せます。加害者の氏名と住所は登録しません。"
      fields={[
        ...ACCIDENT_FIELDS,
        {
          name: "accidentInsuranceId",
          label: "労災で診療するときの、労災保険",
          type: "select",
          options: workers.map(({ id, kind, injuredOn, businessName }) => ({
            value: String(id),
            label: [kind, injuredOn && formatShortDate(injuredOn), businessName].filter(Boolean).join("　"),
          })),
          when: (v) => !accident && isWork(v.workRelation) && workers.length > 0,
        },
        { name: "acceptsSameDate", label: "同じ日の、別の事故として登録する", type: "check", when: hasSameDate },
      ]}
      initial={
        accident
          ? Object.fromEntries(Object.entries(accident).map(([key, value]) => [key, String(value ?? "")]))
          : { accidentDate: today, firstVisitOn: today, policeReport: "不明", counterpart: "不明" }
      }
      validate={(v) => ({
        ...validateAccident(v, today),
        acceptsSameDate:
          hasSameDate(v) && !isYes(v.acceptsSameDate)
            ? "この日の事故は登録済みです。同じ事故なら、登録済みのほうを直してください。"
            : undefined,
      })}
      note={({ workRelation, counterpart }) => (
        <div className="flex flex-col gap-2.5">
          {isWork(workRelation) && (
            <Notice tone="pending" title="労災の対象です">
              健康保険は使えません。「個人」の画面で、労災保険も登録してください。労災と自賠責のどちらを先に使うかは、患者が選びます。
            </Notice>
          )}
          {["保険なし", "逃げた", "相手がいない"].includes(counterpart) && (
            <Notice tone="info">
              相手の保険が使えないことがあります。患者自身の人身傷害保険と、健康保険を確かめてください。
            </Notice>
          )}
        </div>
      )}
      onSave={async (v) => {
        const input = toAccidentInput(v);
        if (accident) {
          await act(CHANGE, { id: accident.id, input });
          onClose(accident.id);
          return;
        }
        const { registerTrafficAccident } = await act(REGISTER, {
          patientId,
          input,
          accidentInsuranceId: isWork(v.workRelation) && v.accidentInsuranceId ? Number(v.accidentInsuranceId) : null,
          acceptsSameDate: hasSameDate(v),
        });
        onClose(registerTrafficAccident.accident.id);
      }}
    />
  );
}

/** 事故に関わる保険会社を足す、または直す（UC-080 の手順 5） */
export function InsurerDialog({
  accidentId,
  insurer,
  onClose,
}: {
  accidentId: number;
  insurer?: Insurer;
  onClose: () => void;
}) {
  const act = useAction();
  const companies = useAutoInsurers();
  if (!companies) return null;
  const current = insurer?.accidentInsurer;
  const options = companies.map(({ id, name }) => ({ value: String(id), label: name }));
  // 使わなくなった会社も、登録してあるものは残す
  if (current && !companies.some(({ id }) => id === current.autoInsurerId))
    options.push({ value: String(current.autoInsurerId), label: insurer.autoInsurer.name });
  return (
    <FormDialog
      open
      wide
      onOpenChange={onClose}
      title={insurer ? "保険会社を直す" : "保険会社を足す"}
      description="受付番号と担当者は、分かってから足せます。"
      fields={insurerFields(options)}
      initial={
        current
          ? {
              insurerId: String(current.autoInsurerId),
              role: current.role,
              claimNumber: current.claimNumber ?? "",
              policyNumber: current.policyNumber ?? "",
              contactPerson: current.contactPerson ?? "",
              contactPhone: current.contactPhone ?? "",
            }
          : { role: "相手の任意保険" }
      }
      onSave={async (v) => {
        const autoInsurerId =
          v.insurerId === NEW_INSURER.value
            ? (
                await act(REGISTER_AUTO_INSURER, {
                  input: {
                    name: v.name,
                    department: textOrNull(v.department),
                    address: textOrNull(v.address),
                    phoneNumber: textOrNull(v.phone),
                  },
                })
              ).registerAutoInsurer.id
            : Number(v.insurerId);
        const input: AccidentInsurerInput = {
          autoInsurerId,
          role: v.role as AccidentInsurerInput["role"],
          claimNumber: textOrNull(v.claimNumber),
          policyNumber: textOrNull(v.policyNumber),
          contactPerson: textOrNull(v.contactPerson),
          contactPhone: textOrNull(v.contactPhone),
        };
        await (current ? act(CHANGE_INSURER, { id: current.id, input }) : act(ADD_INSURER, { accidentId, input }));
        onClose();
      }}
    />
  );
}

/** 署名した紙を選ぶ欄。先に患者の「ファイル」に入れておく */
export function useFileField(patientId: number) {
  const files = usePatientFiles(patientId).data?.patientFiles ?? [];
  const options = files
    .toSorted((a, b) => b.uploadedAt.localeCompare(a.uploadedAt))
    .map(({ id, title }) => ({ value: String(id), label: title }));
  return (label: string, when?: FormField["when"]): FormField => ({
    name: "fileId",
    label: `${label}（先に「ファイル」に入れます）`,
    type: "select",
    options,
    required: true,
    when,
  });
}

export const toConsentInput = (v: FormValues): DisclosureConsentInput => ({
  accidentInsurerId: Number(v.accidentInsurerId),
  documents: v.consentItems.split(SEPARATOR) as DisclosureConsentInput["documents"],
  consentedOn: v.consentedOn,
  signer: v.signer as DisclosureConsentInput["signer"],
  patientFileId: Number(v.fileId),
});

/** D29 情報を渡す同意（UC-081 の手順 5） */
export function ConsentDialog({
  accident,
  today,
  onClose,
}: {
  accident: TrafficAccident;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const fileField = useFileField(accident.accident.patientId);
  const options = insurerOptions(accident);
  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title="情報を渡す同意"
      description="渡す相手と内容ごとに、同意書に署名してもらいます。ここにない相手と内容には使えません。"
      fields={[
        { name: "accidentInsurerId", label: "渡す相手", type: "select", options, required: true },
        ...consentFields(),
        fileField("署名した同意書"),
      ]}
      initial={{
        accidentInsurerId: options[0]?.value ?? "",
        consentItems: ["診断書", "診療報酬明細書"].join(SEPARATOR),
        consentedOn: today,
        signer: "本人",
      }}
      validate={({ consentedOn }) => ({
        consentedOn: consentedOn > today ? "未来の日付は選べません。" : undefined,
      })}
      note={() => options.length === 0 && <Notice tone="pending">先に、事故に関わる保険会社を足してください。</Notice>}
      onSave={async (v) => {
        await act(REGISTER_CONSENT, { accidentId: accident.accident.id, input: toConsentInput(v) });
        onClose();
      }}
    />
  );
}

/** D30 保険会社との連絡（UC-081、UC-085） */
export function ContactDialog({
  accidentId,
  insurers,
  now,
  onClose,
}: {
  accidentId: number;
  insurers: { value: string; label: string }[];
  now: string;
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title="保険会社との連絡を記録"
      description="記録は書き換えられません。直すときは、新しく書き足します。"
      fields={contactFields(insurers)}
      initial={{ direction: "受けた", accidentInsurerId: insurers[0]?.value ?? "", contactedAt: now }}
      validate={({ contactedAt }) => ({ contactedAt: contactedAt > now ? "未来の日時は選べません。" : undefined })}
      onSave={async (v) => {
        await act(RECORD_CONTACT, {
          accidentId,
          input: {
            direction: v.direction as "受けた" | "かけた",
            kind: v.kind as Contact["kind"],
            accidentInsurerId: v.accidentInsurerId ? Number(v.accidentInsurerId) : null,
            contactedAt: toOffset(v.contactedAt),
            content: v.content,
          },
        });
        onClose();
      }}
    />
  );
}

type Contact = TrafficAccident["contacts"][number]["contact"];
