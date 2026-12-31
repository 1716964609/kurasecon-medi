"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { insuranceLabel } from "@/features/patient/insurance-label";
import { graphql } from "@/gql";
import type { DeclarationFragment } from "@/gql/graphql";
import { useAction, useData } from "@/lib/query";

const MISSING_QUALIFICATION = graphql(`
  query MissingQualification($patientId: Long!) {
    patient(id: $patientId) {
      patient {
        address
        phoneNumber
      }
    }
    missingQualification(patientId: $patientId) {
      canConfirmOrally
      itemsToConfirm
      registeredInsurances {
        id
        insuranceSystem
        burdenRate
        validFrom
        validTo
      }
    }
  }
`);

const DECLARE = graphql(`
  mutation DeclareQualification($patientId: Long!, $input: QualificationDeclarationInput!) {
    declareQualification(patientId: $patientId, input: $input) {
      id
    }
  }
`);

const UPDATE_DECLARATION = graphql(`
  mutation UpdateDeclaration($id: Long!, $input: QualificationDeclarationInput!) {
    updateQualificationDeclaration(id: $id, input: $input) {
      id
    }
  }
`);

const KINDS = ["社保", "国保", "後期", "その他", "わからない"] as const;

/** 被保険者資格申立書の入力（UC-018） */
export function DeclarationDialog({
  patientId,
  declaration,
  onClose,
}: {
  patientId: number;
  /** 直すときの元の内容 */
  declaration?: DeclarationFragment;
  onClose: () => void;
}) {
  const act = useAction();
  const query = useData(MISSING_QUALIFICATION, { patientId });
  const isWritten = (values: FormValues) => values.isOral !== YES;

  async function save(values: FormValues) {
    const input = {
      isOral: values.isOral === YES,
      content: values.content,
      insuranceKind: KINDS.find((kind) => kind === values.insuranceKind) ?? null,
      insurerName: values.insurerName || null,
      employerName: values.employerName || null,
      address: values.address || null,
      phone: values.phone || null,
      contactedOn: values.contactedOn || null,
    };
    if (declaration) await act(UPDATE_DECLARATION, { id: declaration.id, input });
    else await act(DECLARE, { patientId, input });
    onClose();
  }

  return (
    <Loaded query={query}>
      {({ patient, missingQualification: { canConfirmOrally, itemsToConfirm, registeredInsurances } }) => (
        <FormDialog
          open
          wide
          onOpenChange={(open) => !open && onClose()}
          title={declaration ? "申立書を直す" : "資格情報がないまま受け付ける"}
          description="通常の負担割合で会計し、「資格未確認」の印を付けます。"
          fields={[
            // 以前に来院した患者は、変わりがないと確かめられれば、申立書を省ける（BR-035）
            ...(canConfirmOrally
              ? [
                  {
                    name: "isOral",
                    label: "資格に変更がないことを、口頭で確かめた（申立書は省く）",
                    type: "check" as const,
                  },
                ]
              : []),
            {
              name: "insuranceKind",
              label: "保険の種類",
              type: "select",
              options: KINDS,
              required: true,
              width: "half",
              when: isWritten,
            },
            { name: "insurerName", label: "保険者の名称", width: "half", when: isWritten },
            { name: "employerName", label: "事業所名", width: "half", when: isWritten },
            { name: "phone", label: "連絡先", width: "half", when: isWritten },
            {
              name: "address",
              label: "住所（複数あれば、1 行に一つ）",
              type: "textarea",
              when: isWritten,
            },
            { name: "contactedOn", label: "患者に連絡した日", type: "date", width: "half", when: isWritten },
            { name: "content", label: "申立書に書かれた内容、または確かめた内容", type: "textarea", required: true },
          ]}
          initial={
            declaration
              ? {
                  ...Object.fromEntries(
                    Object.entries(declaration).map(([name, value]) => [name, String(value ?? "")]),
                  ),
                  isOral: declaration.isOral ? YES : "",
                }
              : { address: patient.patient.address ?? "", phone: patient.patient.phoneNumber ?? "" }
          }
          note={() => (
            <Notice tone="info" title="患者に見せてもらうもの">
              スマートフォンの資格情報か、「資格情報のお知らせ」。
              <br />
              確かめること：{itemsToConfirm.join("、")}
              <br />
              登録している保険：
              {registeredInsurances.map(insuranceLabel).join("、") || "ありません"}
            </Notice>
          )}
          action={declaration ? "保存" : "受け付ける"}
          onSave={save}
        />
      )}
    </Loaded>
  );
}
