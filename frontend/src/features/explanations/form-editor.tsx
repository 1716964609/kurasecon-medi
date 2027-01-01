"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { JAPANESE, LANGUAGE_NAMES } from "@/features/languages/language";
import { paragraphsOf } from "@/features/languages/patient-view";
import { graphql } from "@/gql";
import type { ExplanationFormTextInput } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import type { ExplanationForm } from "./explanation";

const SAVE = graphql(`
  mutation SaveExplanationForm($id: Long, $input: ExplanationFormInput!) {
    saveExplanationForm(id: $id, input: $input) {
      ...ExplanationFormFields
    }
  }
`);

/** BR-477 */
const ORIGINS: ExplanationFormTextInput["origin"][] = ["国の説明資料", "専門家の翻訳", "機械翻訳"];
const MAX_QUESTIONS = 3;

type TextRow = { language?: string; origin?: string; content?: string; backTranslation?: string };

const rowsOf = (value: string | undefined): TextRow[] => (value ? JSON.parse(value) : []);
const linesOf = (value: string | undefined) => (value ?? "").split("\n").filter((line) => line.trim());

/** 説明文書の登録（UC-102 の手順 2～5）。承認した版を直すと、次の版になる */
export function FormEditor({ view, onClose }: { view?: ExplanationForm; onClose: (savedId?: number) => void }) {
  const act = useAction();
  const today = useNow()?.slice(0, 10) ?? "";
  const isNext = view && view.state !== "承認待ち";
  const japanese = view?.texts.find(({ language }) => language === JAPANESE);

  async function save(values: FormValues) {
    const { saveExplanationForm } = await act(SAVE, {
      id: view?.form.id ?? null,
      input: {
        name: values.name,
        isImportant: values.isImportant === YES,
        questions: linesOf(values.questions),
        validFrom: values.validFrom,
        texts: [
          {
            language: JAPANESE,
            content: values.japanese,
            origin: values.japaneseOrigin as ExplanationFormTextInput["origin"],
            backTranslation: null,
          },
          ...rowsOf(values.texts).map((row) => ({
            language: row.language!,
            content: row.content!,
            origin: row.origin as ExplanationFormTextInput["origin"],
            backTranslation: row.backTranslation || null,
          })),
        ],
      },
    });
    onClose(saveExplanationForm.form.id);
  }

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      wide
      title={!view ? "説明文書を追加" : isNext ? `次の版を作る（第 ${view.form.version + 1} 版）` : "説明文書を直す"}
      description={
        isNext ? "いまの版は、使った記録と一緒に残ります。新しい版は、医師が承認してから使えます。" : undefined
      }
      fields={[
        {
          name: "name",
          label: "名前",
          required: true,
          maxLength: 200,
          width: "half",
          placeholder: "例：胃カメラの説明",
        },
        { name: "validFrom", label: "開始日", type: "date", required: true, width: "half" },
        {
          name: "isImportant",
          label: "大事な説明（手術、麻酔、輸血、危険のある検査、入院、保険外の費用）",
          type: "check",
        },
        { name: "japanese", label: "日本語の文（段落は、空の行で分ける）", type: "textarea", required: true },
        {
          name: "japaneseOrigin",
          label: "日本語の文の出どころ",
          type: "select",
          options: ["自院の日本語", "国の説明資料"],
          required: true,
          width: "half",
        },
        {
          name: "texts",
          label: "ほかの言語の文",
          type: "rows",
          columns: [
            { name: "language", label: "言語", type: "select", options: LANGUAGE_NAMES, required: true, width: "half" },
            { name: "origin", label: "出どころ", type: "select", options: ORIGINS, required: true, width: "half" },
            { name: "content", label: "文", type: "textarea", required: true },
            {
              name: "backTranslation",
              label: "逆翻訳した日本語",
              type: "textarea",
              required: true,
              when: ({ origin }) => origin === "機械翻訳",
            },
          ],
        },
        { name: "questions", label: "理解を確かめる質問（1 行に一つ、3 問まで）", type: "textarea" },
      ]}
      initial={{
        name: view?.form.name ?? "",
        validFrom: isNext || !view ? today : view.form.validFrom,
        isImportant: view?.form.isImportant ? YES : "",
        japanese: japanese?.content ?? "",
        japaneseOrigin: japanese?.origin ?? "自院の日本語",
        texts: JSON.stringify(
          (view?.texts ?? [])
            .filter(({ language }) => language !== JAPANESE)
            .map(({ language, origin, content, backTranslation }) => ({
              language,
              origin,
              content,
              backTranslation: backTranslation ?? "",
            })),
        ),
        questions: view?.form.questions ?? "",
      }}
      validate={({ questions, texts }) => {
        const languages = rowsOf(texts).map(({ language }) => language);
        return {
          questions: linesOf(questions).length > MAX_QUESTIONS ? `質問は ${MAX_QUESTIONS} 問までです。` : undefined,
          texts: new Set(languages).size < languages.length ? "同じ言語が二つあります。" : undefined,
        };
      }}
      note={({ japanese: base, texts, isImportant }) => {
        const count = paragraphsOf(base ?? "").length;
        const rows = rowsOf(texts);
        const uneven = rows.filter(
          ({ language, content }) => language && content && paragraphsOf(content).length !== count,
        );
        return (
          <div className="flex flex-col gap-2.5 empty:hidden">
            {uneven.length > 0 && (
              <Notice tone="pending" title="段落の数が、日本語と合いません">
                日本語は {count}、
                {uneven.map(({ language, content }) => `${language}は ${paragraphsOf(content!).length}`).join("、")}{" "}
                です。
              </Notice>
            )}
            {isImportant === YES && rows.some(({ origin }) => origin === "機械翻訳") && (
              <Notice tone="pending">機械翻訳した文は、大事な説明には使えません。</Notice>
            )}
          </div>
        );
      }}
      onSave={save}
    />
  );
}
