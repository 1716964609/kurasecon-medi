"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import type { ScoreTableRevision } from "@/fake/types";
import { formatDate, formatDateTime } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { SettingsLayout } from "./settings-layout";
import { useCanEditMasters } from "./use-master";

const FILE_KINDS = ["点数", "医薬品", "器材", "病名", "コメント", "DPC の分類と定義"];
const COEFFICIENTS = [
  { name: "base", label: "基礎係数" },
  { name: "functionI", label: "機能評価係数Ⅰの合計" },
  { name: "functionII", label: "機能評価係数Ⅱ" },
  { name: "emergency", label: "救急補正係数" },
  { name: "transitional", label: "激変緩和係数" },
];

type Dialog = "版" | "取り込み" | "係数" | "確定";

/** S30 国のマスター（UC-004、UC-008、UC-009） */
export function NationalMastersScreen() {
  const { data, update } = useFakeStore();
  const canEdit = useCanEditMasters();
  const [selectedId, setSelectedId] = useState(data.revisions[0].id);
  const [dialog, setDialog] = useState<Dialog | null>(null);

  const revisions = [...data.revisions].sort((a, b) => b.effectiveOn.localeCompare(a.effectiveOn));
  const revision = revisions.find((r) => r.id === selectedId) ?? revisions[0];
  const isDraft = revision.status === "準備中";
  const issues = revision.imports.flatMap((i) =>
    i.issues.map((issue) => ({ ...issue, id: `${i.id}-${issue.code}`, importId: i.id, kind: i.kind })),
  );
  // 1 円でも違えば異常とみなす（BR-015）
  const mismatched = revision.examples.filter((e) => e.expected !== e.actual);
  const canFinalize = isDraft && issues.length === 0 && mismatched.length === 0 && revision.examples.length > 0;
  const total = COEFFICIENTS.reduce((sum, { name }) => sum + Number(revision.coefficients?.[name] ?? 0), 0);

  function change(values: Partial<ScoreTableRevision>) {
    update((d) => ({ revisions: d.revisions.map((r) => (r.id === revision.id ? { ...r, ...values } : r)) }));
  }

  return (
    <SettingsLayout current="国のマスター">
      <ScreenTitle title="国のマスター" note="ファイルの中身と計算例は見本です">
        <Button variant="secondary" disabled={!canEdit} onClick={() => setDialog("版")}>
          版を足す
        </Button>
        <Button disabled={!canEdit || !canFinalize} onClick={() => setDialog("確定")}>
          この版を確定
        </Button>
      </ScreenTitle>
      <div className="mb-5">
        <Chips
          label="版"
          options={revisions.map((r) => r.name)}
          value={revision.name}
          onChange={(name) => setSelectedId(revisions.find((r) => r.name === name)!.id)}
        />
      </div>

      <div className="flex flex-col gap-7">
        <div className="flex items-center gap-3">
          <Badge variant={isDraft ? "pending" : "done"}>{revision.status}</Badge>
          <span>{formatDate(revision.effectiveOn)} の診療から使う</span>
          {revision.finalizedAt && (
            <span className="text-xs text-muted-foreground">{formatDateTime(revision.finalizedAt)} に確定</span>
          )}
        </div>
        {isDraft && !canFinalize && (
          <Notice tone="problem" title="まだ確定できません">
            {[
              issues.length > 0 && `取り込んだ内容に、${issues.length} 件の誤りがあります。`,
              mismatched.length > 0 && `公式の計算例と、${mismatched.length} 件の差があります。`,
              revision.examples.length === 0 && "公式の計算例と、まだ照合していません。",
            ]
              .filter(Boolean)
              .join("")}
          </Notice>
        )}

        <Section
          title="取り込んだファイル"
          actions={
            isDraft && (
              <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => setDialog("取り込み")}>
                ファイルを取り込む
              </Button>
            )
          }
        >
          <DataTable
            rows={revision.imports}
            title={(i) => i.kind}
            titleHeader="種類"
            detail={(i) => i.fileName}
            columns={[
              { header: "取り込んだ日時", width: "w-44", cell: (i) => formatDateTime(i.importedAt) },
              { header: "新しい", width: "w-20", align: "right", cell: (i) => i.added },
              { header: "変わった", width: "w-20", align: "right", cell: (i) => i.changed },
              { header: "廃止", width: "w-20", align: "right", cell: (i) => i.removed },
              {
                header: "検査",
                width: "w-28",
                cell: (i) =>
                  i.issues.length > 0 ? (
                    <Badge variant="problem">誤り {i.issues.length}</Badge>
                  ) : (
                    <Badge variant="done">問題なし</Badge>
                  ),
              },
            ]}
            empty="まだ取り込んでいません。"
          />
          {issues.map((issue) => (
            <Notice
              key={issue.id}
              tone="problem"
              title={`${issue.kind}　${issue.code}`}
              action={isDraft && canEdit ? "直したファイルに替える" : undefined}
              onAction={() =>
                change({
                  imports: revision.imports.map((i) =>
                    i.id === issue.importId ? { ...i, importedAt: data.now, issues: [] } : i,
                  ),
                })
              }
            >
              {issue.reason}
            </Notice>
          ))}
        </Section>

        <Section title="前の版との違い" note="一部だけを出しています">
          <DataTable
            rows={revision.imports.flatMap((i) =>
              i.differences.map((d) => ({ ...d, id: `${i.id}-${d.name}`, kind: i.kind })),
            )}
            title={(d) => d.name}
            columns={[
              { header: "種類", width: "w-28", cell: (d) => d.kind },
              { header: "前", width: "w-28", align: "right", cell: (d) => d.before },
              { header: "後", width: "w-28", align: "right", cell: (d) => <strong>{d.after}</strong> },
            ]}
            empty="違いはありません。"
          />
        </Section>

        <Section
          title="公式の計算例との照合"
          note="1 円でも違えば、異常とみなします"
          actions={
            isDraft && (
              <Button
                variant="secondary"
                size="sm"
                disabled={!canEdit}
                // 見本では、ルールを直したことにして、答えを合わせる
                onClick={() =>
                  change({
                    examples: (revision.examples.length > 0
                      ? revision.examples
                      : [
                          {
                            id: "1",
                            name: "例 1　内服薬 1 日 2 錠、30 日、3 割",
                            expected: 430,
                            actual: 430,
                            rule: "BR-160",
                          },
                        ]
                    ).map((e) => ({ ...e, actual: e.expected })),
                  })
                }
              >
                もう一度計算する
              </Button>
            )
          }
        >
          <DataTable
            rows={revision.examples}
            title={(e) => e.name}
            titleHeader="計算例"
            columns={[
              { header: "公式の答え", width: "w-28", align: "right", cell: (e) => formatYen(e.expected) },
              { header: "計算した額", width: "w-28", align: "right", cell: (e) => formatYen(e.actual) },
              {
                header: "結果",
                width: "w-32",
                cell: (e) =>
                  e.expected === e.actual ? (
                    <Badge variant="done">一致</Badge>
                  ) : (
                    <Badge variant="problem">差 {formatYen(e.actual - e.expected)}</Badge>
                  ),
              },
              { header: "使ったルール", width: "w-28", cell: (e) => e.rule },
            ]}
            empty="まだ照合していません。"
          />
        </Section>

        <Section
          title="DPC の自院の係数"
          actions={
            <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => setDialog("係数")}>
              直す
            </Button>
          }
        >
          <dl className="flex flex-wrap gap-x-10 gap-y-3 rounded-lg bg-muted px-5 py-4">
            {COEFFICIENTS.map(({ name, label }) => (
              <div key={name}>
                <dt className="text-xs text-muted-foreground">{label}</dt>
                <dd className="text-base">{revision.coefficients?.[name] ?? "―"}</dd>
              </div>
            ))}
            <div>
              <dt className="text-xs text-muted-foreground">合計</dt>
              <dd className="text-base font-bold">{total.toFixed(4)}</dd>
            </div>
          </dl>
        </Section>
      </div>

      <FormDialog
        open={dialog === "版"}
        onOpenChange={(open) => !open && setDialog(null)}
        title="版を足す"
        fields={[
          { name: "name", label: "名称", placeholder: "例：令和 9 年 6 月の改定", required: true },
          { name: "effectiveOn", label: "適用開始日", type: "date", required: true },
        ]}
        validate={({ effectiveOn }) => ({
          effectiveOn: data.revisions.some((r) => r.effectiveOn === effectiveOn)
            ? "同じ日から使う版が、もうあります。"
            : undefined,
        })}
        onSave={({ name, effectiveOn }) => {
          const id = nextId(data.revisions);
          update((d) => ({
            revisions: [...d.revisions, { id, name, effectiveOn, status: "準備中", imports: [], examples: [] }],
          }));
          setSelectedId(id);
          setDialog(null);
        }}
      />
      <FormDialog
        open={dialog === "取り込み"}
        onOpenChange={(open) => !open && setDialog(null)}
        title="ファイルを取り込む"
        description="コードと期間の重複や抜けを検査します。見本では、ファイルを選ばずに取り込んだことにします。"
        fields={[{ name: "kind", label: "種類", type: "select", options: FILE_KINDS, required: true }]}
        action="取り込む"
        onSave={({ kind }) => {
          change({
            imports: [
              ...revision.imports.filter((i) => i.kind !== kind),
              {
                id: nextId(revision.imports),
                kind,
                fileName: `sample-${FILE_KINDS.indexOf(kind) + 1}.csv`,
                importedAt: data.now,
                added: 0,
                changed: 0,
                removed: 0,
                differences: [],
                issues: [],
              },
            ],
          });
          setDialog(null);
        }}
      />
      <FormDialog
        key={revision.id}
        open={dialog === "係数"}
        onOpenChange={(open) => !open && setDialog(null)}
        title="自院の係数を直す"
        fields={COEFFICIENTS.map((c) => ({ ...c, type: "number" as const, required: true, width: "half" as const }))}
        initial={revision.coefficients}
        onSave={(coefficients) => {
          change({ coefficients });
          setDialog(null);
        }}
      />
      <ConfirmDialog
        open={dialog === "確定"}
        onOpenChange={(open) => !open && setDialog(null)}
        title="この版を確定しますか"
        description={`${formatDate(revision.effectiveOn)} の診療から、この版で計算します。それより前の診療には、前の版を使います。`}
        action="確定する"
        onConfirm={() => change({ status: "確定", finalizedAt: data.now })}
      />
    </SettingsLayout>
  );
}
