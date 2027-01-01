"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { langOf, JAPANESE } from "@/features/languages/language";
import { BilingualText, PatientView } from "@/features/languages/patient-view";
import { useCan } from "@/features/settings/permissions";
import { SettingsLayout } from "@/features/settings/settings-layout";
import { graphql } from "@/gql";
import { formatPeriod } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useMe, useStaffName } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { useExplanationForms, type ExplanationForm } from "./explanation";
import { FormEditor } from "./form-editor";

const APPROVE = graphql(`
  mutation ApproveExplanationForm($id: Long!) {
    approveExplanationForm(id: $id) {
      ...ExplanationFormFields
    }
  }
`);

const DELETE = graphql(`
  mutation DeleteExplanationForm($id: Long!) {
    deleteExplanationForm(id: $id)
  }
`);

const STATE_VARIANT = { 承認待ち: "pending", 開始前: "info", 使用中: "done", 終了: "outline" } as const;
const TEXT_VARIANT = { 下書き: "pending", 承認済: "done", 日本語と不一致: "problem" } as const;

/** S47 説明文書（UC-102） */
export function ExplanationFormsScreen() {
  const query = useExplanationForms();
  const canEdit = useCan("マスター編集");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [editing, setEditing] = useState<ExplanationForm | "新規" | null>(null);

  return (
    <SettingsLayout current="説明文書">
      <ScreenTitle title="説明文書" note="患者に見せる説明を、言語と版ごとに登録します">
        <Button className="font-bold" disabled={!canEdit} onClick={() => setEditing("新規")}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          文書を追加
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {({ explanationForms }) => {
          const selected = explanationForms.find(({ form }) => String(form.id) === selectedId) ?? explanationForms[0];
          return (
            <div className="flex flex-col gap-8">
              <DataTable
                rows={explanationForms.map((view) => ({ ...view, id: String(view.form.id) }))}
                title={({ form }) => form.name}
                detail={({ form }) => `第 ${form.version} 版`}
                selectedId={selected && String(selected.form.id)}
                onSelect={setSelectedId}
                empty="説明文書はまだありません。"
                columns={[
                  {
                    header: "大事な説明",
                    width: "w-28",
                    cell: ({ form }) => form.isImportant && <Badge variant="accent">大事な説明</Badge>,
                  },
                  {
                    header: "言語",
                    width: "w-1/4",
                    wrap: true,
                    cell: ({ texts }) => texts.map(({ language }) => language).join("、"),
                  },
                  { header: "期間", width: "w-40", cell: ({ form }) => formatPeriod(form.validFrom, form.validTo) },
                  { header: "使った記録", width: "w-24", align: "right", cell: ({ usedCount }) => `${usedCount} 件` },
                  {
                    header: "状態",
                    width: "w-24",
                    cell: ({ state }) => <Badge variant={STATE_VARIANT[state]}>{state}</Badge>,
                  },
                ]}
              />
              {selected && (
                <FormDetail
                  key={selected.form.id}
                  view={selected}
                  canEdit={canEdit}
                  onEdit={() => setEditing(selected)}
                />
              )}
            </div>
          );
        }}
      </Loaded>
      {editing && (
        <FormEditor
          view={editing === "新規" ? undefined : editing}
          onClose={(id) => {
            setEditing(null);
            if (id) setSelectedId(String(id));
          }}
        />
      )}
    </SettingsLayout>
  );
}

function FormDetail({ view, canEdit, onEdit }: { view: ExplanationForm; canEdit: boolean; onEdit: () => void }) {
  const act = useAction();
  const me = useMe()?.staff;
  const staffName = useStaffName();
  const { isSending, reasons, submit } = useSubmit();
  const [showing, setShowing] = useState<string | null>(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const { form, texts, state, problems } = view;
  const isWaiting = state === "承認待ち";
  const japanese = texts.find(({ language }) => language === JAPANESE);
  const shown = texts.find(({ language }) => language === showing);

  return (
    <Section
      title={`${form.name}（第 ${form.version} 版）`}
      note={`登録 ${staffName(form.registeredBy)}${form.approvedBy ? `　承認 ${staffName(form.approvedBy)}` : ""}`}
      actions={
        <>
          {isWaiting && (
            <Button variant="ghost" size="sm" disabled={!canEdit} onClick={() => setIsDeleting(true)}>
              消す
            </Button>
          )}
          <Button variant="secondary" size="sm" disabled={!canEdit} onClick={onEdit}>
            {isWaiting ? "直す" : "次の版を作る"}
          </Button>
          {isWaiting && me?.role === "医師" && (
            <Button
              size="sm"
              disabled={isSending || me.id === form.registeredBy}
              title={me.id === form.registeredBy ? "登録した人は、承認できません" : undefined}
              onClick={() => submit(() => act(APPROVE, { id: form.id }))}
            >
              承認する
            </Button>
          )}
        </>
      }
    >
      <Refusal reasons={reasons} />
      {isWaiting && (
        <Notice tone="pending">
          承認されるまで、患者には見せられません。登録した人とは別の医師が、内容を確かめて承認します。
        </Notice>
      )}
      {problems.map((problem) => (
        <Notice key={problem} tone="problem">
          {problem}
        </Notice>
      ))}
      {form.questions && (
        <div className="rounded-lg bg-muted px-5 py-4">
          <h3 className="mb-1 font-bold">理解を確かめる質問</h3>
          <ul className="list-disc pl-5">
            {form.questions.split("\n").map((question) => (
              <li key={question}>{question}</li>
            ))}
          </ul>
        </div>
      )}
      <div className="grid gap-4 xl:grid-cols-2">
        {texts.map((text) => (
          <article key={text.id} className="flex flex-col gap-2 rounded-lg bg-muted px-5 py-4">
            <header className="flex items-center gap-2">
              <h3 className="font-bold">{text.language}</h3>
              <Badge variant={TEXT_VARIANT[text.status]}>{text.status}</Badge>
              <span className="text-xs text-muted-foreground">{text.origin}</span>
              {text.language !== JAPANESE && (
                <Button variant="ghost" size="xs" className="ml-auto" onClick={() => setShowing(text.language)}>
                  見え方を確かめる
                </Button>
              )}
            </header>
            <p lang={langOf(text.language)} className="whitespace-pre-wrap">
              {text.content}
            </p>
            {text.backTranslation && (
              <p className="border-t pt-2 text-xs whitespace-pre-wrap text-muted-foreground">
                逆翻訳：{text.backTranslation}
              </p>
            )}
            {text.origin === "機械翻訳" && form.isImportant && (
              <p className="text-xs text-pending">機械翻訳なので、大事な説明には使えません。</p>
            )}
          </article>
        ))}
      </div>
      {shown && japanese && (
        <PatientView title={{ text: form.name }} onClose={() => setShowing(null)}>
          <BilingualText japanese={japanese.content} translation={shown.content} language={shown.language} />
        </PatientView>
      )}
      <ConfirmDialog
        open={isDeleting}
        onOpenChange={setIsDeleting}
        title="この版を消しますか"
        description="承認待ちの版だけを消します。元に戻せません。"
        action="消す"
        onConfirm={() => act(DELETE, { id: form.id })}
      />
    </Section>
  );
}
