"use client";

import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { RegisterAcceptedStandardMutationVariables, RegisterFacilityTaskMutationVariables } from "@/gql/graphql";
import { useWards } from "@/lib/masters";
import { useAction } from "@/lib/query";
import type { Standard } from "./standards";

const PREPARE = graphql(`
  mutation PrepareFacilityFiling($input: FacilityFilingInput!) {
    prepareFacilityFiling(input: $input) {
      standard {
        id
      }
    }
  }
`);

const REGISTER_ACCEPTED = graphql(`
  mutation RegisterAcceptedStandard($input: AcceptedStandardInput!) {
    registerAcceptedStandard(input: $input) {
      id
    }
  }
`);

const REGISTER_TASK = graphql(`
  mutation RegisterFacilityTask($input: FacilityTaskInput!) {
    registerFacilityTask(input: $input) {
      id
    }
  }
`);

const HOSPITAL = "病院全体";
const TASK_KINDS = ["経過措置の再届出", "８月の定例報告", "変更届", "実績報告"];

/** 届け出る施設基準の内容。準備と、受理済みの登録で共通 */
function useStandardFields(today: string): FormField[] {
  const wards = useWards(today);
  return [
    { name: "name", label: "施設基準の名称", required: true },
    { name: "notation", label: "略称（例：療養１）", required: true, width: "half" },
    {
      name: "ward",
      label: "対象の病棟（選ばなければ、病院全体）",
      type: "select",
      options: wards,
      width: "half",
      placeholder: HOSPITAL,
    },
    { name: "nursingRatio", label: "看護配置（7 対 1 なら 7）", type: "number", width: "half" },
    { name: "needType", label: "看護必要度の評価票", type: "select", options: ["Ⅰ", "Ⅱ"], width: "half" },
    { name: "covered", label: "この届出で算定できる、ほかの区分の略称（「、」で区切る）" },
  ];
}

const toStandard = (values: FormValues) => ({
  name: values.name,
  notation: values.notation,
  wardId: values.ward ? Number(values.ward) : null,
  nursingRatio: values.nursingRatio ? Number(values.nursingRatio) : null,
  nursingNeedType: (values.needType || null) as Standard["nursingNeedType"],
  coveredNotations: values.covered
    .split("、")
    .map((notation) => notation.trim())
    .filter(Boolean),
});

/** これから届け出る施設基準を選ぶ（UC-056 の手順 1） */
export function FilingInputDialog({
  today,
  onSaved,
  onClose,
}: {
  today: string;
  onSaved: (id: number) => void;
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="届出を準備する"
      description="いまの実績を計算し、足りない条件と使う様式を調べます。"
      fields={useStandardFields(today)}
      action="準備を始める"
      onSave={async (values) => {
        const { prepareFacilityFiling } = await act(PREPARE, { input: toStandard(values) });
        onSaved(prepareFacilityFiling.standard.id);
      }}
    />
  );
}

/** このシステムを使う前から受理されている届出を、台帳に入れる */
export function AcceptedDialog({ today, onClose }: { today: string; onClose: () => void }) {
  const act = useAction();
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="受理済みの届出を登録"
      description="このシステムを使う前から受理されている施設基準を、台帳に入れます。"
      fields={[
        ...useStandardFields(today),
        { name: "acceptanceNumber", label: "受理番号", required: true, width: "half" },
        { name: "acceptedOn", label: "受理日", type: "date", required: true, width: "half" },
        { name: "validFrom", label: "算定を始めた日", type: "date", required: true, width: "half" },
        { name: "validTo", label: "終わる日", type: "date", width: "half" },
        { name: "transitionalUntil", label: "経過措置の期限", type: "date", width: "half" },
      ]}
      onSave={async (values) => {
        const input: RegisterAcceptedStandardMutationVariables["input"] = {
          ...toStandard(values),
          acceptanceNumber: values.acceptanceNumber,
          acceptedOn: values.acceptedOn,
          validFrom: values.validFrom,
          validTo: values.validTo || null,
          transitionalUntil: values.transitionalUntil || null,
        };
        await act(REGISTER_ACCEPTED, { input });
        onClose();
      }}
    />
  );
}

/** 再届出や報告の期限を登録する（UC-055） */
export function TaskDialog({
  standards,
  standardId,
  onClose,
}: {
  standards: Standard[];
  standardId?: number;
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="用件を登録"
      description="期限の 30 日前、7 日前、1 日前に知らせます。"
      fields={[
        { name: "kind", label: "種類", type: "select", options: TASK_KINDS, required: true },
        {
          name: "standard",
          label: "施設基準",
          type: "select",
          options: standards.map(({ id, name }) => ({ value: String(id), label: name })),
        },
        { name: "formNumber", label: "様式の番号" },
        { name: "dueOn", label: "提出の期限", type: "date", required: true, width: "half" },
        { name: "graceUntil", label: "猶予される提出日", type: "date", width: "half" },
      ]}
      initial={{ standard: standardId ? String(standardId) : "" }}
      onSave={async (values) => {
        const input: RegisterFacilityTaskMutationVariables["input"] = {
          kind: values.kind as RegisterFacilityTaskMutationVariables["input"]["kind"],
          facilityStandardId: values.standard ? Number(values.standard) : null,
          formNumber: values.formNumber || null,
          dueOn: values.dueOn,
          graceUntil: values.graceUntil || null,
        };
        await act(REGISTER_TASK, { input });
        onClose();
      }}
    />
  );
}
