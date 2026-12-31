"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FormDialog, type FormField } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { CoefficientInput, OfficialExampleInput, VerifyRevisionQuery } from "@/gql/graphql";
import { formatDate, formatDateTime, formatMonth, formatShortDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { decimalText } from "./master-values";
import { DpcImportDialog, NationalImportDialog } from "./national-import-dialogs";
import { EXAMPLE_FIELDS, hasAnswer, toExample } from "./official-example";
import { useCan } from "./permissions";
import { useRevisions, type Revision } from "./revisions";
import { SettingsLayout } from "./settings-layout";

const VERIFY = graphql(`
  query VerifyRevision($id: Long!, $examples: [OfficialExampleInput!]!) {
    verifyRevision(revisionId: $id, examples: $examples) {
      examples
      differences {
        source
        item
        expected
        actual
        basis
      }
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmRevision($id: Long!, $examples: [OfficialExampleInput!]!) {
    confirmRevision(revisionId: $id, examples: $examples) {
      revision {
        id
      }
    }
  }
`);

const TO_RECALCULATE = graphql(`
  query AccountingsToRecalculate($id: Long!) {
    accountingsToRecalculate(revisionId: $id) {
      sessionAccountingId
      costCalendarId
      serviceDate
      yearMonth
    }
  }
`);

const COEFFICIENT = graphql(`
  query HospitalCoefficient($on: Date!) {
    dpcHospitalCoefficient(on: $on) {
      total
      coefficient {
        basic
        function1
        function2
        emergency
        transition
        effectiveFrom
        effectiveTo
      }
    }
  }
`);

const REGISTER_COEFFICIENT = graphql(`
  mutation RegisterDpcHospitalCoefficient($effectiveFrom: Date!, $input: CoefficientInput!) {
    registerDpcHospitalCoefficient(effectiveFrom: $effectiveFrom, input: $input) {
      total
    }
  }
`);

type Dialog = "取り込み" | "DPC" | "確定";

/** S30 国のマスター（UC-004、UC-008、UC-009） */
export function NationalMastersScreen() {
  const { query, revisions, labelOf } = useRevisions();
  const canEdit = useCan("マスター編集");
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [imported, setImported] = useState<string | null>(null);
  const close = () => setDialog(null);
  const revision = revisions.find(({ id }) => id === selectedId) ?? revisions.at(0);

  return (
    <SettingsLayout current="国のマスター">
      <ScreenTitle title="国のマスター">
        <Button variant="secondary" disabled={!canEdit} onClick={() => setDialog("DPC")}>
          DPC を取り込む
        </Button>
        <Button disabled={!canEdit} onClick={() => setDialog("取り込み")}>
          国のファイルを取り込む
        </Button>
      </ScreenTitle>
      {!canEdit && (
        <Notice tone="info" className="mb-4">
          見るだけです。変えるには「マスター編集」の権限が要ります。
        </Notice>
      )}
      {imported && (
        <Notice tone="done" className="mb-4">
          {imported}
        </Notice>
      )}
      <Loaded query={query}>
        {() => (
          <div className="flex flex-col gap-7">
            {revision && (
              <Chips
                label="版"
                options={revisions.map(labelOf)}
                value={labelOf(revision)}
                onChange={(label) => setSelectedId(revisions.find((r) => labelOf(r) === label)!.id)}
              />
            )}
            {revision ? (
              <RevisionSection key={revision.id} revision={revision} canEdit={canEdit} />
            ) : (
              <p className="text-muted-foreground">
                まだ、版がありません。国のファイルを取り込むと、一つの版になります。
              </p>
            )}
            <CoefficientSection canEdit={canEdit} />
          </div>
        )}
      </Loaded>
      {dialog === "取り込み" && (
        <NationalImportDialog
          onImported={(id) => {
            setSelectedId(id);
            setImported("「準備中」の版として登録しました。公式の計算例と照合して、確定してください。");
          }}
          onClose={close}
        />
      )}
      {dialog === "DPC" && <DpcImportDialog onImported={setImported} onClose={close} />}
    </SettingsLayout>
  );
}

/** 版の状態。「準備中」なら、公式の計算例と照合して確定する（UC-009） */
function RevisionSection({ revision, canEdit }: { revision: Revision; canEdit: boolean }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [examples, setExamples] = useState<OfficialExampleInput[]>([]);
  const [result, setResult] = useState<VerifyRevisionQuery["verifyRevision"] | null>(null);
  const [dialog, setDialog] = useState<"計算例" | "確定" | null>(null);
  const isDraft = revision.status === "準備中";
  const isMatched = result !== null && result.differences.length === 0;
  const change = (next: OfficialExampleInput[]) => {
    setExamples(next);
    setResult(null);
  };

  return (
    <>
      <div className="flex items-center gap-3">
        <Badge variant={isDraft ? "pending" : "done"}>{revision.status}</Badge>
        <span>{formatDate(revision.effectiveFrom)} の診療から使う</span>
        {revision.confirmedAt && (
          <span className="text-xs text-muted-foreground">{formatDateTime(revision.confirmedAt)} に確定</span>
        )}
        {isDraft && (
          <Button className="ml-auto" disabled={!canEdit || !isMatched} onClick={() => setDialog("確定")}>
            この版を確定する
          </Button>
        )}
      </div>
      {isDraft && (
        <Section
          title="公式の計算例との照合"
          note="1 円でも違えば、確定できません"
          actions={
            <>
              <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => setDialog("計算例")}>
                計算例を足す
              </Button>
              <Button
                size="sm"
                disabled={!canEdit || isSending || examples.length === 0}
                onClick={() =>
                  submit(async () => setResult((await act(VERIFY, { id: revision.id, examples }, [])).verifyRevision))
                }
              >
                照合する
              </Button>
            </>
          }
        >
          <DataTable
            rows={examples.map((example, index) => ({ id: String(index), example }))}
            title={({ example }) => example.source}
            titleHeader="計算例"
            empty="計算例を足して、照合してください。"
            columns={[
              { header: "種類", width: "w-32", cell: ({ example }) => example.kind },
              {
                header: "公式の答え",
                width: "w-1/4",
                wrap: true,
                cell: ({ example }) => example.expected.map(({ item, amount }) => `${item} ${amount}`).join("、"),
              },
              {
                header: "結果",
                width: "w-1/3",
                wrap: true,
                cell: ({ example }) => <Outcome source={example.source} result={result} />,
              },
              {
                header: "操作",
                width: "w-16",
                cell: ({ id }) => (
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-muted-foreground"
                    onClick={() => change(examples.filter((_, index) => String(index) !== id))}
                  >
                    消す
                  </Button>
                ),
              },
            ]}
          />
          <Refusal reasons={reasons} />
        </Section>
      )}
      {!isDraft && <Recalculations revisionId={revision.id} />}

      {dialog === "計算例" && (
        <FormDialog
          open
          wide
          onOpenChange={() => setDialog(null)}
          title="公式の計算例を足す"
          description="厚生労働省の事務連絡などにある、答えの分かる計算例です。"
          fields={EXAMPLE_FIELDS}
          validate={(values) => ({
            kind: hasAnswer(values) ? undefined : "公式の答えを、一つ以上入れてください。",
            source: examples.some(({ source }) => source === values.source)
              ? "同じ出典の計算例があります。"
              : undefined,
          })}
          action="足す"
          onSave={(values) => {
            change([...examples, toExample(values)]);
            setDialog(null);
          }}
        />
      )}
      <ConfirmDialog
        open={dialog === "確定"}
        onOpenChange={() => setDialog(null)}
        title="この版を確定しますか"
        description={`${formatDate(revision.effectiveFrom)} の診療から、この版で計算します。それより前の診療には、前の版を使います。`}
        action="確定する"
        onConfirm={() => act(CONFIRM, { id: revision.id, examples })}
      />
    </>
  );
}

function Outcome({ source, result }: { source: string; result: VerifyRevisionQuery["verifyRevision"] | null }) {
  if (!result) return <span className="text-muted-foreground">まだ照合していません</span>;
  const differences = result.differences.filter((difference) => difference.source === source);
  if (differences.length === 0) return <Badge variant="done">一致</Badge>;
  return (
    <ul>
      {differences.map(({ item, actual, basis }) => (
        <li key={item}>
          <Badge variant="problem">違う</Badge> {item}の計算は {actual === null ? "なし" : Number(actual)}
          <span className="block text-xs text-muted-foreground">{basis}</span>
        </li>
      ))}
    </ul>
  );
}

/** 適用日のあとに計算済みの会計。改定の通知が遅れたときに、計算し直す（UC-009 の A2） */
function Recalculations({ revisionId }: { revisionId: number }) {
  const { data } = useData(TO_RECALCULATE, { id: revisionId });
  const targets = data?.accountingsToRecalculate ?? [];
  if (targets.length === 0) return null;
  const months = [...new Set(targets.flatMap(({ yearMonth }) => (yearMonth ? [yearMonth] : [])))].sort();
  const days = [...new Set(targets.flatMap(({ serviceDate }) => (serviceDate ? [serviceDate] : [])))].sort();
  const outpatient = targets.filter(({ sessionAccountingId }) => sessionAccountingId !== null).length;
  return (
    <Section title="計算し直すかを確かめる会計" note="適用開始日のあとに、もう計算してあるもの">
      <dl className="grid grid-cols-[8rem_1fr] gap-y-2 rounded-lg bg-muted px-5 py-4">
        <dt className="text-muted-foreground">外来</dt>
        <dd>
          {outpatient} 件{days.length > 0 && `（${days.map(formatShortDate).join("、")}）`}
        </dd>
        <dt className="text-muted-foreground">入院</dt>
        <dd>
          {targets.length - outpatient} 件{months.length > 0 && `（${months.map(formatMonth).join("、")}）`}
        </dd>
      </dl>
    </Section>
  );
}

const COEFFICIENTS: (FormField & { name: keyof CoefficientInput })[] = [
  { name: "basic", label: "基礎係数" },
  { name: "function1", label: "機能評価係数Ⅰの合計" },
  { name: "function2", label: "機能評価係数Ⅱ" },
  { name: "emergency", label: "救急補正係数" },
  { name: "transition", label: "激変緩和係数" },
];

/** DPC の自院の係数。五つを足したものを使う（BR-014） */
function CoefficientSection({ canEdit }: { canEdit: boolean }) {
  const act = useAction();
  const today = useNow()?.slice(0, 10) ?? "";
  const [chosen, setChosen] = useState("");
  const on = chosen || today;
  const { data } = useData(COEFFICIENT, { on }, { enabled: on !== "" });
  const [isEditing, setIsEditing] = useState(false);
  const view = data?.dpcHospitalCoefficient;
  return (
    <Section
      title="DPC の自院の係数"
      note={view && `${formatDate(view.coefficient.effectiveFrom)} から`}
      actions={
        <>
          <Input
            type="date"
            aria-label="係数を見る日"
            className="h-8 w-38"
            value={on}
            onChange={(event) => setChosen(event.target.value)}
          />
          <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => setIsEditing(true)}>
            新しい係数を入れる
          </Button>
        </>
      }
    >
      {view ? (
        <dl className="flex flex-wrap gap-x-10 gap-y-3 rounded-lg bg-muted px-5 py-4">
          {[
            ...COEFFICIENTS.map(({ name, label }) => ({ label, value: view.coefficient[name] })),
            { label: "合計", value: view.total },
          ].map(({ label, value }) => (
            <div key={label}>
              <dt className="text-xs text-muted-foreground">{label}</dt>
              <dd className="text-base font-medium">{Number(value)}</dd>
            </div>
          ))}
        </dl>
      ) : (
        <p className="rounded-lg bg-muted px-5 py-4 text-muted-foreground">この日に使う係数は、まだありません。</p>
      )}
      {isEditing && (
        <FormDialog
          open
          onOpenChange={setIsEditing}
          title="新しい係数を入れる"
          description="いまの係数は、適用開始日の前日で終わります。"
          fields={[
            { name: "effectiveFrom", label: "適用開始日", type: "date", required: true, width: "half" },
            ...COEFFICIENTS.map((field): FormField => ({ ...field, type: "number", required: true, width: "half" })),
          ]}
          initial={
            view
              ? Object.fromEntries(COEFFICIENTS.map(({ name }) => [name, decimalText(view.coefficient[name])]))
              : undefined
          }
          onSave={async ({ effectiveFrom, ...input }) => {
            await act(REGISTER_COEFFICIENT, { effectiveFrom, input: input as CoefficientInput });
            setIsEditing(false);
          }}
        />
      )}
    </Section>
  );
}
