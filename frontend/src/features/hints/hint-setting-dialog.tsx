"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import type { HintSettingInput } from "@/gql/graphql";
import { useAction, useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { RESPONSIBLE_ROLES } from "./hint";
import { SAVE_SETTING, TRY_SETTING } from "./hint-statistic";

type Target = Pick<HintSettingInput, "procedureCode" | "kind"> & { itemName: string };
type Setting = {
  isEnabled: boolean;
  extraKeywords: string | null;
  responsibleRole: HintSettingInput["responsibleRole"];
};

/** 手がかりを、自院に合わせて直す（UC-095 の手順 5～7） */
export function HintSettingDialog({
  target,
  setting,
  onClose,
}: {
  target: Target;
  setting: Setting | null;
  onClose: () => void;
}) {
  const act = useAction();
  const { procedureCode, kind, itemName } = target;
  const toInput = (v: FormValues): HintSettingInput => ({
    procedureCode,
    kind,
    isEnabled: v.isStopped !== YES,
    extraKeywords: v.extraKeywords?.trim() || null,
    responsibleRole: (v.responsibleRole || null) as HintSettingInput["responsibleRole"],
    reason: v.reason ?? "",
  });
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={itemName}
      description={`${kind}の知らせ方を直します。明日の診察から変わります。`}
      fields={[
        { name: "isStopped", label: "この手がかりを止める", type: "check" },
        {
          name: "extraKeywords",
          label: "自院の書き方に合わせて足す語句（1 行に一つ）",
          type: "textarea",
          maxLength: 1000,
          when: ({ isStopped }) => isStopped !== YES,
        },
        {
          name: "responsibleRole",
          label: "知らせる職種を変える",
          type: "select",
          options: RESPONSIBLE_ROLES,
          when: ({ isStopped }) => isStopped !== YES,
        },
        { name: "reason", label: "変える理由", required: true, maxLength: 500 },
      ]}
      initial={{
        isStopped: setting?.isEnabled === false ? YES : "",
        extraKeywords: setting?.extraKeywords ?? "",
        responsibleRole: setting?.responsibleRole ?? "",
      }}
      note={(values) => <Trial input={{ ...toInput(values), reason: "試し" }} />}
      onSave={async (values) => {
        await act(SAVE_SETTING, { input: toInput(values) });
        onClose();
      }}
    />
  );
}

function Trial({ input }: { input: HintSettingInput }) {
  const settled = JSON.parse(useDebounced(JSON.stringify(input), 600)) as HintSettingInput;
  const trial = useData(TRY_SETTING, { input: settled }).data?.tryHintSetting;
  if (!trial) return null;
  return (
    <Notice tone="info">
      この 3 か月に当てはめると、{trial.shownBefore} 件が {trial.shownAfter} 件になります。
    </Notice>
  );
}
