"use client";

import type { FormField, FormValues } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { graphql } from "@/gql";
import type { AllOrderCostRulesQuery, OrderCostRuleInput } from "@/gql/graphql";
import { useAction, useData, useDataList } from "@/lib/query";
import { commentField, procedureField } from "./code-field";
import { MasterSection } from "./master-section";
import { textOrNull } from "./master-values";
import { useCommentNames, useProcedureNames } from "./national-names";
import { readOnlyReason } from "./revision-picker";
import type { Revision } from "./revisions";

const RULES = graphql(`
  query AllOrderCostRules($revisionId: Long!) {
    orderCostRules(scoreTableRevisionId: $revisionId) {
      id
      orderKind
      requirement
      role
      quantityBasis
      medicalProcedureMasterId
      commentMasterId
      source
    }
  }
`);

const CONDITIONS = graphql(`
  query OrderCostConditions($kind: OrderCostRuleOrderKind!) {
    orderCostConditions(orderKind: $kind) {
      name
      values
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterOrderCostRule($input: OrderCostRuleInput!) {
    registerOrderCostRule(input: $input) {
      id
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateOrderCostRule($id: Long!, $input: OrderCostRuleInput!) {
    updateOrderCostRule(ruleId: $id, input: $input) {
      id
    }
  }
`);

const DELETE = graphql(`
  mutation DeleteOrderCostRule($id: Long!) {
    deleteOrderCostRule(ruleId: $id)
  }
`);

type Rule = AllOrderCostRulesQuery["orderCostRules"][number];
type Kind = Rule["orderKind"];

const KINDS: Kind[] = ["照射", "輸血", "リハビリ"];
/** オーダーの種類ごとの、費用の中での役割と、数量の求め方（BR-265、BR-269） */
const CHOICES: Record<Kind, { roles: Rule["role"][]; bases: Rule["quantityBasis"][] }> = {
  照射: {
    roles: [
      "透視診断",
      "写真診断",
      "撮影",
      "造影剤注入手技",
      "造影剤使用加算",
      "年齢の加算",
      "電子画像管理加算",
      "コンピューター断層診断",
    ],
    bases: ["1回", "枚数"],
  },
  輸血: { roles: ["輸血料"], bases: ["輸血量の最初の200mL", "輸血量の残り"] },
  リハビリ: { roles: ["リハビリの加算", "起算日のコメント", "状態のコメント"], bases: ["単位数", "1回"] },
};
/** 行為ではなく、選択式コメントを付ける役割 */
const isComment = (v: FormValues) => v.role === "起算日のコメント" || v.role === "状態のコメント";

/** S31 のうち、オーダーの内容と診療行為の対応（UC-005 の A4） */
export function OrderCostRuleSection({ revision }: { revision: Revision }) {
  const query = useData(RULES, { revisionId: revision.id });
  const conditions = useDataList(
    CONDITIONS,
    KINDS.map((kind) => ({ kind })),
  ).data;
  const act = useAction();
  const rows = query.data?.orderCostRules ?? [];
  const procedures = useProcedureNames(rows.map((rule) => rule.medicalProcedureMasterId));
  const comments = useCommentNames(rows.map((rule) => rule.commentMasterId));
  const nameOf = (rule: Rule) =>
    rule.commentMasterId === null
      ? procedures.nameOf(rule.medicalProcedureMasterId)
      : comments.nameOf(rule.commentMasterId);
  const toInput = (v: FormValues): OrderCostRuleInput => ({
    scoreTableRevisionId: revision.id,
    orderKind: v.orderKind as Kind,
    requirement: v.requirement,
    role: v.role as Rule["role"],
    quantityBasis: v.quantityBasis as Rule["quantityBasis"],
    procedureCode: textOrNull(v.procedureCode),
    commentCode: textOrNull(v.commentCode),
    source: v.source,
  });
  return (
    <MasterSection
      title="オーダーとの対応"
      note="どの内容のオーダーなら、どの行為をいくつ算定するか"
      query={query}
      rows={rows}
      readOnly={readOnlyReason(revision)}
      nameHeader="算定する行為"
      nameOf={nameOf}
      searchOf={(rule) => [rule.orderKind, rule.role, rule.requirement, rule.source]}
      columns={[
        { header: "オーダー", width: "w-20", cell: (rule) => <Badge variant="secondary">{rule.orderKind}</Badge> },
        { header: "条件", width: "w-1/4", wrap: true, cell: (rule) => rule.requirement.replaceAll("\n", "、") },
        { header: "役割", width: "w-32", wrap: true, cell: (rule) => rule.role },
        { header: "数量", width: "w-24", wrap: true, cell: (rule) => rule.quantityBasis },
        { header: "根拠", width: "w-24", wrap: true, cell: (rule) => rule.source },
      ]}
      fields={[
        { name: "orderKind", label: "オーダー", type: "select", options: KINDS, required: true },
        ...KINDS.flatMap((kind): FormField[] => {
          const when = (v: FormValues) => v.orderKind === kind;
          return [
            {
              name: "role",
              label: "費用の中での役割",
              type: "select",
              options: CHOICES[kind].roles,
              required: true,
              width: "half",
              when,
            },
            {
              name: "quantityBasis",
              label: "数量の求め方",
              type: "select",
              options: CHOICES[kind].bases,
              required: true,
              width: "half",
              when,
            },
          ];
        }),
        {
          name: "requirement",
          label: "当てはまる条件（名前=値 を 1 行に一つ。すべてを満たすとき）",
          type: "textarea",
          placeholder: "例：撮影の方法=CT",
          required: true,
        },
        {
          ...procedureField({
            name: "procedureCode",
            label: "算定する行為",
            required: true,
            on: revision.effectiveFrom,
            nameOfCode: procedures.nameOfCode,
          }),
          when: (v) => !isComment(v),
        },
        {
          ...commentField({
            name: "commentCode",
            label: "付ける選択式コメント",
            required: true,
            nameOfCode: comments.nameOfCode,
          }),
          when: isComment,
        },
        { name: "source", label: "根拠（区分番号、通知の項目）", required: true },
      ]}
      formNote={(values) => {
        const usable = conditions?.[KINDS.indexOf(values.orderKind as Kind)]?.orderCostConditions;
        return (
          usable && (
            <dl className="grid grid-cols-[10rem_1fr] gap-y-1 rounded-lg bg-muted px-4 py-3 text-xs">
              <dt className="col-span-2 font-bold">条件に使える名前と値</dt>
              {usable.map(({ name, values: allowed }) => (
                <div key={name} className="contents">
                  <dt>{name}</dt>
                  <dd className="text-muted-foreground">{allowed.join("、") || "自由に書ける"}</dd>
                </div>
              ))}
            </dl>
          )
        );
      }}
      toValues={(rule) => ({
        orderKind: rule.orderKind,
        requirement: rule.requirement,
        role: rule.role,
        quantityBasis: rule.quantityBasis,
        procedureCode: procedures.codeOf(rule.medicalProcedureMasterId),
        commentCode: comments.codeOf(rule.commentMasterId),
        source: rule.source,
      })}
      onRegister={(values) => act(REGISTER, { input: toInput(values) })}
      onUpdate={({ id }, values) => act(UPDATE, { id, input: toInput(values) })}
      onRemove={({ id }) => act(DELETE, { id })}
    />
  );
}
