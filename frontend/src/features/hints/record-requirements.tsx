"use client";

import { useState } from "react";
import type { FormValues } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { MasterSection } from "@/features/settings/master-section";
import { useProcedureNames } from "@/features/settings/national-names";
import { readOnlyReason } from "@/features/settings/revision-picker";
import type { Revision } from "@/features/settings/revisions";
import { graphql } from "@/gql";
import type { RecordRequirementInput } from "@/gql/graphql";
import { useAction, useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { RESPONSIBLE_ROLES } from "./hint";

const REQUIREMENTS = graphql(`
  query RecordRequirements($revisionId: Long!) {
    recordRequirements(scoreTableRevisionId: $revisionId) {
      id
      calculationRuleId
      role
      name
      keywords
      recordKind
      responsibleRole
      source
    }
  }
`);

const RULES = graphql(`
  query RulesForRequirements($revisionId: Long!) {
    calculationRules(scoreTableRevisionId: $revisionId) {
      id
      ruleType
      medicalProcedureMasterId
      needsRecord
      needsDocument
      source
    }
  }
`);

const SAVE = graphql(`
  mutation SaveRecordRequirement($id: Long, $input: RecordRequirementInput!) {
    saveRecordRequirement(id: $id, input: $input) {
      id
    }
  }
`);

const REMOVE = graphql(`
  mutation RemoveRecordRequirement($id: Long!) {
    removeRecordRequirement(id: $id)
  }
`);

const TRY = graphql(`
  query TryRecordKeywords($keywords: String!, $text: String!) {
    tryRecordKeywords(keywords: $keywords, text: $text) {
      missing
      warnings
      found {
        keyword
        start
        end
      }
    }
  }
`);

const ROLES = ["必要な記載", "行ったことを示す語句"] as const satisfies RecordRequirementInput["role"][];
const RECORD_KINDS = [
  "診療録",
  "看護記録",
  "リハビリ記録",
  "手術記録",
  "すべて",
] as const satisfies RecordRequirementInput["recordKind"][];

/** 算定に必要な記載と、行ったことを示す語句（UC-093） */
export function RecordRequirementSection({ revision }: { revision: Revision }) {
  const act = useAction();
  const query = useData(REQUIREMENTS, { revisionId: revision.id });
  const rows = query.data?.recordRequirements ?? [];
  // 2 万件を超えるので、一覧とは別に読み、一覧を待たせない
  const rules = useData(RULES, { revisionId: revision.id }).data?.calculationRules ?? [];
  const procedures = useProcedureNames(rules.map((rule) => rule.medicalProcedureMasterId));
  const ruleOf = (id: number) => rules.find((rule) => rule.id === id);
  const nameOfRule = (id: number) => {
    const rule = ruleOf(id);
    return rule ? procedures.nameOf(rule.medicalProcedureMasterId) : "―";
  };
  // 必要な記載は、記載か文書の要るルールにだけ、語句は加算のルールにだけ登録できる
  const optionsOf = (accepts: (rule: (typeof rules)[number]) => boolean) =>
    rules.filter(accepts).map((rule) => ({
      value: String(rule.id),
      label: [procedures.nameOf(rule.medicalProcedureMasterId), rule.ruleType, rule.source].filter(Boolean).join("　"),
    }));
  const toInput = (v: FormValues): RecordRequirementInput => ({
    calculationRuleId: Number(v.role === ROLES[0] ? v.recordRule : v.additionRule),
    role: v.role as RecordRequirementInput["role"],
    name: v.name,
    keywords: v.keywords,
    recordKind: v.recordKind as RecordRequirementInput["recordKind"],
    responsibleRole: v.responsibleRole as RecordRequirementInput["responsibleRole"],
    source: v.source,
  });

  return (
    <MasterSection
      title="必要な記載"
      note="診療録に見つからないときに、診察中に知らせます"
      query={query}
      rows={rows}
      readOnly={readOnlyReason(revision)}
      nameHeader="記載"
      nameOf={(row) => row.name}
      detailOf={(row) => nameOfRule(row.calculationRuleId)}
      searchOf={(row) => [nameOfRule(row.calculationRuleId), row.keywords, row.source]}
      columns={[
        {
          header: "役割",
          width: "w-36",
          cell: ({ role }) => <Badge variant={role === ROLES[0] ? "secondary" : "outline"}>{role}</Badge>,
        },
        { header: "探す語句", width: "w-1/4", wrap: true, cell: ({ keywords }) => keywords.split("\n").join("、") },
        {
          header: "探す記録と書く職種",
          width: "w-36",
          wrap: true,
          cell: ({ recordKind, responsibleRole }) => `${recordKind}　${responsibleRole}`,
        },
        { header: "根拠", width: "w-36", wrap: true, cell: ({ source }) => source },
      ]}
      fields={[
        { name: "role", label: "役割", type: "select", options: ROLES, required: true },
        {
          name: "recordRule",
          label: "算定ルール（記載か文書が必要なもの）",
          type: "search",
          options: optionsOf((rule) => rule.needsRecord || rule.needsDocument),
          required: true,
          when: ({ role }) => role === ROLES[0],
        },
        {
          name: "additionRule",
          label: "算定ルール（自動で足すもの）",
          type: "search",
          options: optionsOf((rule) => rule.ruleType === "加算"),
          required: true,
          when: ({ role }) => role === ROLES[1],
        },
        { name: "name", label: "画面に示す名前", placeholder: "例：治療計画の要点", required: true, maxLength: 200 },
        {
          name: "keywords",
          label: "探す語句（1 行に一つ。どれか一つがあれば見つかったとします）",
          type: "textarea",
          required: true,
          maxLength: 1000,
        },
        {
          name: "recordKind",
          label: "探す記録",
          type: "select",
          options: RECORD_KINDS,
          required: true,
          width: "half",
        },
        {
          name: "responsibleRole",
          label: "書く職種",
          type: "select",
          options: RESPONSIBLE_ROLES,
          required: true,
          width: "half",
        },
        { name: "source", label: "根拠（通知の項目、疑義解釈の問番号）", required: true, maxLength: 500 },
      ]}
      formNote={({ keywords }) => <KeywordTrial keywords={keywords ?? ""} />}
      initial={{ role: ROLES[0], recordKind: "診療録", responsibleRole: "医師" }}
      toValues={({ calculationRuleId, ...row }) => ({
        role: row.role,
        name: row.name,
        keywords: row.keywords,
        recordKind: row.recordKind,
        responsibleRole: row.responsibleRole,
        source: row.source,
        [row.role === ROLES[0] ? "recordRule" : "additionRule"]: String(calculationRuleId),
      })}
      onRegister={(values) => act(SAVE, { id: null, input: toInput(values) })}
      onUpdate={({ id }, values) => act(SAVE, { id, input: toInput(values) })}
      onRemove={({ id }) => act(REMOVE, { id })}
    />
  );
}

/** 登録する前に、文章に当てはめて試す（手順 4・5） */
function KeywordTrial({ keywords }: { keywords: string }) {
  const [text, setText] = useState("");
  const settled = useDebounced(JSON.stringify([keywords, text]));
  const [settledKeywords, settledText] = JSON.parse(settled) as [string, string];
  const trial = useData(
    TRY,
    { keywords: settledKeywords, text: settledText },
    { enabled: settledKeywords.trim() !== "" },
  ).data?.tryRecordKeywords;

  return (
    <div className="flex flex-col gap-2 rounded-lg bg-muted px-3.5 py-3">
      <Label htmlFor="keyword-trial" className="text-xs">
        試す文章（保存しません。患者の情報は入れないでください）
      </Label>
      <Textarea
        id="keyword-trial"
        className="min-h-16 bg-background"
        value={text}
        onChange={(event) => setText(event.target.value)}
      />
      {trial && settledText && trial.found.length > 0 && (
        <p className="text-[0.8125rem] leading-relaxed whitespace-pre-wrap">{highlight(settledText, trial.found)}</p>
      )}
      {trial && settledText && (
        <p className="text-xs text-muted-foreground">
          {trial.found.length > 0 ? "見つかりました。" : "見つかりません。"}
          {trial.missing.length > 0 && `ない語句：${trial.missing.join("、")}`}
        </p>
      )}
      {trial?.warnings.map((warning) => (
        <p key={warning} className="text-xs text-pending">
          {warning}
        </p>
      ))}
    </div>
  );
}

function highlight(text: string, found: { start: number; end: number }[]) {
  const parts: React.ReactNode[] = [];
  let at = 0;
  for (const { start, end } of [...found].sort((a, b) => a.start - b.start)) {
    if (start < at) continue;
    parts.push(
      text.slice(at, start),
      <mark key={start} className="rounded-sm bg-accent px-0.5 text-accent-foreground">
        {text.slice(start, end)}
      </mark>,
    );
    at = end;
  }
  return [...parts, text.slice(at)];
}
