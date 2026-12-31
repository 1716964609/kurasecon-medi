"use client";

import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { ExcludeFromNursingNeedMutationVariables, NursingNeedBInput } from "@/gql/graphql";
import { formatDate } from "@/lib/format";
import { useAction } from "@/lib/query";
import type { NursingNeedRow } from "./nursing-need-screen";

const ASSESS = graphql(`
  mutation AssessNursingNeed($id: Long!, $date: Date!, $input: NursingNeedBInput!) {
    assessNursingNeed(hospitalizationId: $id, date: $date, input: $input) {
      state
    }
  }
`);

const EXCLUDE = graphql(`
  mutation ExcludeFromNursingNeed($id: Long!, $date: Date!, $reason: NursingNeedAssessmentExcludedReason!) {
    excludeFromNursingNeed(hospitalizationId: $id, date: $date, reason: $reason) {
      state
    }
  }
`);

type Props = { row: NursingNeedRow; date: string; onClose: () => void };

/** B 項目。介助の欄がある項目は、患者の状態と、介助をしたかの両方を入れる */
const ITEMS = [
  { name: "rollingOver", label: "寝返り", options: ["できる", "何かにつかまればできる", "できない"] },
  {
    name: "transfer",
    label: "移乗",
    options: ["自立", "一部介助", "全介助"],
    assisted: "isTransferAssisted",
  },
  { name: "oralCare", label: "口腔清潔", options: ["自立", "要介助"], assisted: "isOralCareAssisted" },
  { name: "eating", label: "食事摂取", options: ["自立", "一部介助", "全介助"], assisted: "isEatingAssisted" },
  {
    name: "dressing",
    label: "衣服の着脱",
    options: ["自立", "一部介助", "全介助"],
    assisted: "isDressingAssisted",
  },
  { name: "followsInstructions", label: "指示が通じる", options: ["はい", "いいえ"] },
  { name: "hasDangerousBehavior", label: "危険行動", options: ["ない", "ある"] },
];

/** B 項目の評価（UC-054 の手順 3）。前回の内容から始める */
export function AssessmentDialog({ row, date, onClose }: Props) {
  const act = useAction();
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="B 項目の評価"
      description={
        <>
          <span className="mr-2 font-bold text-foreground">{row.patient.name}</span>
          {formatDate(date)}　入院 {row.dayNumber}日目。A と C は、オーダーと実施の記録から求めます。
        </>
      }
      fields={ITEMS.flatMap(({ name, label, options, assisted }): FormField[] => [
        // 寝返りだけは一行にして、項目と介助の欄を左右にそろえる
        { name, label, type: "select", options, required: true, width: name === "rollingOver" ? undefined : "half" },
        ...(assisted ? [{ name: assisted, label: `${label}を介助した`, type: "check", width: "half" } as const] : []),
      ])}
      initial={initialOf(row.bDetail)}
      onSave={async (values) => {
        await act(ASSESS, { id: row.hospitalizationId, date, input: toInput(values) });
        onClose();
      }}
    />
  );
}

/** 前回の内容は「移乗：一部介助・介助あり」のような行で届く */
function initialOf(detail: string | null): FormValues {
  const lines = new Map(detail?.split("\n").map((line) => line.split("：") as [string, string]));
  return Object.fromEntries(
    ITEMS.flatMap(({ name, label, assisted }) => {
      const [state = "", help] = lines.get(label)?.split("・") ?? [];
      return [[name, state], ...(assisted ? [[assisted, help === "介助あり" ? YES : ""]] : [])];
    }),
  );
}

const toInput = (values: FormValues): NursingNeedBInput => ({
  rollingOver: values.rollingOver as NursingNeedBInput["rollingOver"],
  transfer: values.transfer as NursingNeedBInput["transfer"],
  isTransferAssisted: values.isTransferAssisted === YES,
  oralCare: values.oralCare as NursingNeedBInput["oralCare"],
  isOralCareAssisted: values.isOralCareAssisted === YES,
  eating: values.eating as NursingNeedBInput["eating"],
  isEatingAssisted: values.isEatingAssisted === YES,
  dressing: values.dressing as NursingNeedBInput["dressing"],
  isDressingAssisted: values.isDressingAssisted === YES,
  followsInstructions: values.followsInstructions === "はい",
  hasDangerousBehavior: values.hasDangerousBehavior === "ある",
});

type Reason = ExcludeFromNursingNeedMutationVariables["reason"];
/** 15 歳未満と産科は、年齢と診療科から自動で決まる */
const REASONS: Reason[] = ["短期滞在手術", "その他"];

/** 評価の対象外にする（A2）。次に B 項目を入力するまで続く */
export function ExclusionDialog({ row, date, onClose }: Props) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="評価の対象外にする"
      description={`${row.patient.name}　次に B 項目を入力するまで続きます。`}
      fields={[{ name: "reason", label: "理由", type: "select", options: REASONS, required: true }]}
      action="対象外にする"
      onSave={async ({ reason }) => {
        await act(EXCLUDE, { id: row.hospitalizationId, date, reason: reason as Reason });
        onClose();
      }}
    />
  );
}
