"use client";

import { FormDialog, SEPARATOR, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import {
  ACCIDENT_FIELDS,
  consentFields,
  contactFields,
  insurerFields,
  NEW_INSURER,
  validateAccident,
} from "@/features/accidents/forms";
import {
  ENDINGS,
  type Accident,
  type AccidentInsurer,
  type ConsentItem,
  type DisclosureConsent,
  type InsurerContact,
} from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import { useAccidents } from "./use-accidents";

const isWork = (relation: string) => relation === "仕事中" || relation === "通勤中";
/** 空の欄は、登録しない */
const filled = (values: FormValues) => Object.fromEntries(Object.entries(values).filter(([, value]) => value !== ""));

/** その事故に関わる保険会社の選択肢 */
export const insurerOptions = (data: FakeData, accidentId: string) =>
  data.accidentInsurers
    .filter((i) => i.accidentId === accidentId)
    .map((i) => ({
      value: i.id,
      label: `${data.autoInsurers.find((a) => a.id === i.insurerId)?.name}（${i.role}）`,
    }));

/** D26 交通事故の登録（UC-080） */
export function AccidentDialog({
  patientId,
  accident,
  onClose,
}: {
  patientId: string;
  accident?: Accident;
  onClose: (accidentId?: string) => void;
}) {
  const { data } = useFakeStore();
  const { today, addAccident, editAccident } = useAccidents();
  const others = data.accidents.filter((a) => a.patientId === patientId && a.id !== accident?.id);

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={accident ? "交通事故を直す" : "交通事故を登録"}
      description="分からないことは「不明」か空のままで登録し、あとで足せます。加害者の氏名と住所は登録しません。"
      fields={ACCIDENT_FIELDS.map((field) =>
        // 支払方法を決めた後に、労災の対象かどうかを変えると、請求先が合わなくなる
        accident && field.name === "workRelation" && isWork(accident.workRelation)
          ? { ...field, disabled: true }
          : field,
      )}
      initial={
        accident
          ? (Object.fromEntries(Object.entries(accident).map(([key, value]) => [key, value ?? ""])) as FormValues)
          : { accidentDate: today, firstVisitOn: today, policeReport: "不明", counterpart: "不明" }
      }
      validate={(values) => ({
        ...validateAccident(values, today),
        ...(others.some((a) => a.accidentDate === values.accidentDate) && {
          accidentDate: "この日の事故は、登録済みです。",
        }),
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
      onSave={(values) => {
        const next = filled(values) as unknown as Omit<Accident, "id" | "status" | "patientId">;
        if (accident) {
          editAccident(accident.id, next);
          onClose(accident.id);
        } else {
          onClose(addAccident({ ...next, patientId }));
        }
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
  accidentId: string;
  insurer?: AccidentInsurer;
  onClose: () => void;
}) {
  const { data } = useFakeStore();
  const { addInsurer, editInsurer, addAutoInsurer } = useAccidents();
  const others = data.accidentInsurers.filter((i) => i.accidentId === accidentId && i.id !== insurer?.id);
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={insurer ? "保険会社を直す" : "保険会社を足す"}
      description="受付番号と担当者は、分かってから足せます。"
      fields={insurerFields(data.autoInsurers.map((i) => ({ value: i.id, label: i.name })))}
      initial={insurer ? ({ ...insurer } as unknown as FormValues) : { role: "相手の任意保険" }}
      validate={({ insurerId, role }) => ({
        role: others.some((i) => i.insurerId === insurerId && i.role === role)
          ? "同じ会社と役割で、登録済みです。"
          : undefined,
      })}
      onSave={({ insurerId, name, department, address, phone, ...values }) => {
        const id = insurerId === NEW_INSURER.value ? addAutoInsurer({ name, department, address, phone }) : insurerId;
        const next = { ...filled(values), insurerId: id } as Omit<AccidentInsurer, "id" | "accidentId">;
        if (insurer) editInsurer(insurer.id, next);
        else addInsurer({ ...next, accidentId });
        onClose();
      }}
    />
  );
}

export const toConsent = (values: FormValues) => ({
  items: values.consentItems.split(SEPARATOR) as ConsentItem[],
  consentedOn: values.consentedOn,
  signer: values.signer as DisclosureConsent["signer"],
});

/** D29 情報を渡す同意（UC-081 の手順 5） */
export function ConsentDialog({ accidentId, onClose }: { accidentId: string; onClose: () => void }) {
  const { data } = useFakeStore();
  const { today, addConsent } = useAccidents();
  const options = insurerOptions(data, accidentId);
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="情報を渡す同意"
      description="渡す相手と内容ごとに、同意書に署名してもらいます。ここにない相手と内容には使えません。"
      fields={[
        { name: "accidentInsurerId", label: "渡す相手", type: "select", options, required: true },
        ...consentFields(),
        { name: "hasFile", label: "署名した同意書を、患者のファイルに保存した", type: "check" },
      ]}
      initial={{
        accidentInsurerId: options[0]?.value ?? "",
        consentItems: ["診断書", "診療報酬明細書"].join(SEPARATOR),
        consentedOn: today,
        signer: "本人",
      }}
      validate={({ consentedOn, hasFile }) => ({
        consentedOn: consentedOn > today ? "未来の日付は選べません。" : undefined,
        hasFile: hasFile ? undefined : "同意書がないと登録できません。先に保存してください。",
      })}
      note={() => options.length === 0 && <Notice tone="pending">先に、事故に関わる保険会社を足してください。</Notice>}
      onSave={(values) => {
        addConsent({ ...toConsent(values), accidentId, accidentInsurerId: values.accidentInsurerId });
        onClose();
      }}
    />
  );
}

/** D30 保険会社との連絡（UC-081、UC-085） */
export function ContactDialog({ accidentId, onClose }: { accidentId: string; onClose: () => void }) {
  const { data } = useFakeStore();
  const { addContact } = useAccidents();
  const options = insurerOptions(data, accidentId);
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="保険会社との連絡を記録"
      description="記録は書き換えられません。直すときは、新しく書き足します。"
      fields={contactFields(options)}
      initial={{ direction: "受けた", accidentInsurerId: options[0]?.value ?? "", contactedAt: data.now }}
      validate={({ contactedAt }) => ({
        contactedAt: contactedAt > data.now ? "未来の日時は選べません。" : undefined,
      })}
      onSave={(values) => {
        addContact({ ...(filled(values) as unknown as Omit<InsurerContact, "id" | "by" | "accidentId">), accidentId });
        onClose();
      }}
    />
  );
}

/** D35 治療の終わり（UC-089 の手順 1）。決めるのは医師だけ */
export function EndingDialog({ accident, onClose }: { accident: Accident; onClose: () => void }) {
  const { today, endTreatment } = useAccidents();
  const isChange = accident.status !== "治療中";
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={isChange ? "治療の終わりを直す" : "治療の終わり"}
      description="保険会社が支払いをやめたことは、治療を終える理由になりません。"
      fields={[
        { name: "status", label: "終わり方", type: "select", options: ENDINGS, required: true, width: "half" },
        { name: "endedOn", label: "日付", type: "date", required: true, width: "half" },
        { name: "endChangedReason", label: "直した理由", required: true, when: () => isChange },
      ]}
      initial={{ status: isChange ? accident.status : "", endedOn: accident.endedOn ?? today }}
      validate={({ endedOn }) => ({
        endedOn:
          endedOn < accident.firstVisitOn
            ? "初診日より前にはできません。"
            : endedOn > today
              ? "未来の日付は選べません。"
              : undefined,
      })}
      note={({ status }) =>
        status === "症状固定" && (
          <Notice tone="info">
            この後の診療は、自賠責では計算しません。後遺障害診断書を作れるようになります。等級は病院では決めません。
          </Notice>
        )
      }
      action="登録"
      onSave={(values) => {
        endTreatment(accident, {
          status: values.status as (typeof ENDINGS)[number],
          endedOn: values.endedOn,
          ...(isChange && { endChangedReason: values.endChangedReason }),
        });
        onClose();
      }}
    />
  );
}
