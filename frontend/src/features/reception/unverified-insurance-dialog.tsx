"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { UnverifiedInsuranceInput } from "@/gql/graphql";
import { useAction } from "@/lib/query";

const REGISTER_UNVERIFIED = graphql(`
  mutation RegisterUnverified($patientId: Long!, $yearMonth: String!, $input: UnverifiedInsuranceInput!) {
    registerUnverifiedInsurance(patientId: $patientId, yearMonth: $yearMonth, input: $input) {
      id
    }
  }
`);

/** 資格が分からないまま請求するための、仮の保険（UC-018 の A1、BR-255） */
export function UnverifiedInsuranceDialog({
  patientId,
  yearMonth,
  isPast,
  onClose,
}: {
  patientId: number;
  yearMonth: string;
  /** 過去の資格だけが分かっている */
  isPast: boolean;
  onClose: () => void;
}) {
  const act = useAction();
  const isUnknown = (values: FormValues) => !isPast || values.isReturned === YES;

  async function save(values: FormValues) {
    const input = {
      isReturned: values.isReturned === YES,
      insuranceSystem: values.insuranceSystem || null,
      relationship: values.relationship || null,
      burdenRate: values.burdenRate ? Number(values.burdenRate) : null,
    } as UnverifiedInsuranceInput;
    await act(REGISTER_UNVERIFIED, { patientId, yearMonth, input });
    onClose();
  }

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="仮の保険を登録"
      description="会計と請求に使います。資格を確認できたら、正しい保険に直します。"
      fields={[
        ...(isPast
          ? [{ name: "isReturned", label: "過去の資格で請求して、返戻になった", type: "check" as const }]
          : []),
        {
          name: "insuranceSystem",
          label: "保険制度",
          type: "select",
          options: ["協会", "組合", "共済", "国保", "後期高齢者"],
          required: true,
          when: isUnknown,
        },
        {
          name: "relationship",
          label: "本人か家族か",
          type: "select",
          options: ["本人", "家族"],
          required: true,
          width: "half",
          when: isUnknown,
        },
        {
          name: "burdenRate",
          label: "負担割合（割）",
          type: "select",
          options: ["1", "2", "3"],
          required: true,
          width: "half",
          when: isUnknown,
        },
      ]}
      action="登録する"
      onSave={save}
    />
  );
}
