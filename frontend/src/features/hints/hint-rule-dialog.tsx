"use client";

import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { medicineField, procedureField } from "@/features/settings/code-field";
import type { InstitutionHintRuleInput } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { RESPONSIBLE_ROLES } from "./hint";
import { HINT_RULE_DRAFT, SAVE_HINT_RULE, TRY_HINT_RULE, type HintRuleView } from "./hint-rule";

type Origin = { reviewAdjustmentId: number } | { returnReasonId: number };
type Content = Pick<InstitutionHintRuleInput, "requirement" | "message" | "responsibleRole">;

const [PROCEDURE, MEDICINE] = ["診療行為", "医薬品"];

/** 返戻の通知には項目がなく、減点でも国のマスターと結び付かないことがある（Q-437）。そのときだけ、対象を選ぶ */
const TARGET_FIELDS: FormField[] = [
  {
    name: "target",
    label: "対象の種類",
    type: "select",
    options: [PROCEDURE, MEDICINE],
    required: true,
    width: "half",
  },
  procedureField({
    name: "procedureCode",
    label: "対象の行為",
    required: true,
    when: ({ target }) => target === PROCEDURE,
  }),
  medicineField({
    name: "medicineCode",
    label: "対象の薬",
    required: true,
    when: ({ target }) => target === MEDICINE,
  }),
];

/** D39 自院の手がかり。減点または返戻の 1 件から作る（UC-094） */
export function NewHintRuleDialog({ origin, onClose }: { origin: Origin; onClose: () => void }) {
  const draft = useData(HINT_RULE_DRAFT, { reviewAdjustmentId: null, returnReasonId: null, ...origin }).data
    ?.institutionHintRuleDraft;
  if (!draft) return null;
  const { procedureCode, medicineCode, itemName, pastCount, pastPoints, nationalRules } = draft;
  return (
    <RuleForm
      base={{ ...origin, procedureCode, medicineCode }}
      content={draft}
      title={itemName ?? "自院の手がかり"}
      origin={`${draft.origin}　この 1 年に ${pastCount} 件${pastPoints === 0 ? "" : `、${formatNumber(pastPoints)}点`}`}
      note={
        nationalRules.length > 0 && (
          <Notice tone="pending" title="同じ項目の算定ルールが、もうあります">
            「算定ルール」の画面で、必要な記載を登録できないかを先に確かめてください（
            {nationalRules.map(({ ruleType, source }) => [ruleType, source].filter(Boolean).join("　")).join("、")}）。
          </Notice>
        )
      }
      onClose={onClose}
    />
  );
}

/** 下書きを直す。使い始めたものは変えられない */
export function EditHintRuleDialog({ view, onClose }: { view: HintRuleView; onClose: () => void }) {
  const { rule, itemName, origin } = view;
  const { reviewAdjustmentId, returnReasonId, procedureCode, medicineCode } = rule;
  return (
    <RuleForm
      id={rule.id}
      base={{ reviewAdjustmentId, returnReasonId, procedureCode, medicineCode }}
      content={rule}
      title={itemName ?? "自院の手がかり"}
      origin={origin}
      onClose={onClose}
    />
  );
}

function RuleForm({
  id = null,
  base,
  content,
  title,
  origin,
  note,
  onClose,
}: {
  id?: number | null;
  base: Omit<InstitutionHintRuleInput, keyof Content>;
  content: Content;
  title: string;
  origin: string;
  note?: React.ReactNode;
  onClose: () => void;
}) {
  const act = useAction();
  const picksTarget = !base.procedureCode && !base.medicineCode;
  const toInput = (v: FormValues): InstitutionHintRuleInput => ({
    ...base,
    ...(picksTarget && {
      procedureCode: v.target === PROCEDURE ? v.procedureCode || null : null,
      medicineCode: v.target === MEDICINE ? v.medicineCode || null : null,
    }),
    requirement: v.requirement,
    message: v.message,
    responsibleRole: v.responsibleRole as Content["responsibleRole"],
  });
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      wide
      title={`次から知らせる：${title}`}
      description={origin}
      fields={[
        ...(picksTarget ? TARGET_FIELDS : []),
        {
          name: "requirement",
          label: "知らせる条件（名前=値 を 1 行に一つ。すべて満たすときに知らせます）",
          type: "textarea",
          required: true,
          maxLength: 1000,
          placeholder: "例：病名!=架空の高血圧症（この病名がないとき）\n例：入外=外来",
        },
        {
          name: "message",
          label: "知らせる文（起きたことと理由だけを書きます。患者の名前や番号は書きません）",
          type: "textarea",
          required: true,
          maxLength: 300,
        },
        {
          name: "responsibleRole",
          label: "知らせる職種",
          type: "select",
          options: RESPONSIBLE_ROLES,
          required: true,
          width: "half",
        },
      ]}
      initial={{
        target: PROCEDURE,
        requirement: content.requirement,
        message: content.message,
        responsibleRole: content.responsibleRole,
      }}
      note={(values) => (
        <>
          {note}
          <Trial input={toInput(values)} />
        </>
      )}
      action="下書きに保存"
      onSave={async (values) => {
        await act(SAVE_HINT_RULE, { id, input: toInput(values) });
        onClose();
      }}
    />
  );
}

/** この 3 か月の会計に当てはめた結果（手順 4、A2、A3） */
function Trial({ input }: { input: InstitutionHintRuleInput }) {
  const settled = JSON.parse(useDebounced(JSON.stringify(input), 600)) as InstitutionHintRuleInput;
  const isReady = settled.requirement.trim() !== "" && !!(settled.procedureCode || settled.medicineCode);
  const { data, error } = useData(TRY_HINT_RULE, { input: settled }, { enabled: isReady });
  if (error) return <Notice tone="problem">{error.message}</Notice>;
  const trial = data?.tryInstitutionHintRule;
  if (!trial) return null;
  const tone = trial.isTooMany || !trial.includesOriginal ? "pending" : "info";
  return (
    <Notice tone={tone} title={`この 3 か月の会計 ${trial.total} 件のうち、${trial.matched} 件に出ます`}>
      {trial.isTooMany && <p>半分以上に出ます。条件を足して絞ってください。</p>}
      {!trial.includesOriginal && <p>元の減点または返戻の会計には、当てはまりません。条件を確かめてください。</p>}
      {trial.examples.map(({ patient, serviceDate }, index) => (
        <span key={index} className="mr-3 inline-block text-xs">
          {patient.name}（{patient.patientNumber}）{formatShortDate(serviceDate)}
        </span>
      ))}
    </Notice>
  );
}
