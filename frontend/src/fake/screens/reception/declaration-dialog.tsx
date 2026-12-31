"use client";

import { FormDialog, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { KNOWN_QUALIFICATIONS, type Declaration, type Patient } from "@/fake/types";
import { insuranceLabel } from "@/features/patient/insurance-label";

/** 被保険者資格申立書の入力（UC-018） */
export function DeclarationDialog({
  patient,
  declaration,
  onClose,
  onSave,
}: {
  patient: Patient;
  /** 直すときの元の内容 */
  declaration?: Declaration;
  onClose: () => void;
  onSave: (declaration: Declaration) => void;
}) {
  // 以前の資格から変わりがないと確かめられれば、申立書は省ける（BR-035）
  const needsDeclaration = (v: FormValues) => !!v.known && v.known !== "現在の資格";

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={declaration ? "申立書を直す" : "資格情報がないまま受け付ける"}
      description="通常の負担割合で会計し、「資格未確認」の印を付けます。"
      fields={[
        {
          name: "known",
          label: "分かっている資格",
          type: "select",
          options: KNOWN_QUALIFICATIONS,
          required: true,
          width: "half",
        },
        {
          name: "kind",
          label: "保険の種類",
          type: "select",
          options: ["社保", "国保", "後期", "その他", "わからない"],
          required: true,
          width: "half",
          when: needsDeclaration,
        },
        { name: "insurer", label: "保険者の名称", width: "half", when: needsDeclaration },
        { name: "employer", label: "事業所名", width: "half", when: needsDeclaration },
        { name: "address", label: "住所（複数あれば、すべて）", when: needsDeclaration },
        { name: "phone", label: "連絡先", width: "half", when: needsDeclaration },
        { name: "contactedOn", label: "患者に連絡した日", type: "date", width: "half", when: needsDeclaration },
      ]}
      initial={{
        address: patient.address ?? "",
        phone: patient.phone ?? "",
        ...declaration,
      }}
      note={({ known }) => (
        <Notice tone="info" title="患者に見せてもらうもの">
          スマートフォンの資格情報か、「資格情報のお知らせ」。登録している保険は、{insuranceLabel(patient.insurance)}
          です。
          {known === "現在の資格" && "変更がないことを口頭で確かめられれば、申立書は要りません。"}
        </Notice>
      )}
      action={declaration ? "保存" : "受け付ける"}
      onSave={({ known, kind, insurer, employer, address, phone, contactedOn }) =>
        onSave({ known: known as Declaration["known"], kind, insurer, employer, address, phone, contactedOn })
      }
    />
  );
}
