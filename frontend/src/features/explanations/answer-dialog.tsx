"use client";

import { useState } from "react";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { useSavePatientFile } from "@/features/files/patient-files";
import { AnswerButtons, BilingualPhrase, BilingualText, PatientView } from "@/features/languages/patient-view";
import { graphql } from "@/gql";
import type { ExplanationAnswerInput } from "@/gql/graphql";
import { formatDateTime, toLocal } from "@/lib/format";
import { useAction } from "@/lib/query";
import type { ExplanationRecord } from "./explanation";
import { SignaturePad, signatureFile, type Stroke } from "./signature-pad";

const SAVE = graphql(`
  mutation SaveExplanation($id: Long!, $input: ExplanationAnswerInput!) {
    saveExplanation(id: $id, input: $input) {
      ...ExplanationRecordFields
    }
  }
`);

const DISCARD = graphql(`
  mutation DiscardExplanation($id: Long!) {
    discardExplanation(id: $id)
  }
`);

const DECISIONS = ["同意する", "同意しない", "考えたい"] as const;
type Decision = (typeof DECISIONS)[number];
const CONFIRMED = "確かめた";

/** D42 説明する（UC-101 の手順 5～8）。文書を見せ、患者の答えを書く */
export function AnswerDialog({
  view,
  onSaved,
  onClose,
}: {
  view: ExplanationRecord;
  /** 下書きに保存して、確かめる画面に進む */
  onSaved: () => void;
  onClose: () => void;
}) {
  const act = useAction();
  const saveFile = useSavePatientFile();
  const [isShowing, setIsShowing] = useState(false);
  const [strokes, setStrokes] = useState<Stroke[]>([]);
  const { record, formName, questions } = view;

  async function save(values: FormValues) {
    const signatureFileId =
      strokes.length > 0
        ? await saveFile(record.patientId, await signatureFile(strokes), {
            title: `署名：${formName}`,
            memo: null,
            patientFileFolderId: null,
          })
        : record.signatureFileId;
    await act(SAVE, {
      id: record.id,
      input: {
        addedText: values.addedText || null,
        patientWords: values.patientWords || null,
        understanding: (values.understanding || null) as ExplanationAnswerInput["understanding"],
        decision: (values.decision || null) as ExplanationAnswerInput["decision"],
        decisionReason: values.decisionReason || null,
        signatureFileId,
      },
    });
    onSaved();
  }

  return (
    <>
      {isShowing && (
        <PatientView title={{ text: formName }} onClose={() => setIsShowing(false)}>
          <BilingualText
            japanese={record.shownJapanese}
            translation={record.shownTranslation}
            language={record.language}
          />
        </PatientView>
      )}
      <FormDialog
        open
        onOpenChange={(open) => !open && onClose()}
        wide
        title={formName}
        description={
          <>
            {formatDateTime(toLocal(record.startedAt))} に開始　{record.listener}　{record.language}　
            {record.interpretation}
            {record.interpreterName && `（${record.interpreterName}）`}
            {record.isLateEntry && (
              <Badge variant="pending" className="ml-2">
                後から記録
              </Badge>
            )}
          </>
        }
        fields={[
          {
            name: "shown",
            label: "説明文書",
            type: "custom",
            render: () => (
              <div className="flex items-center gap-3 rounded-lg bg-muted px-4 py-3">
                <p className="line-clamp-2 flex-1">{record.shownJapanese}</p>
                <Button variant="secondary" onClick={() => setIsShowing(true)}>
                  患者に見せる
                </Button>
              </div>
            ),
          },
          { name: "addedText", label: "文書のほかに話したこと、訳した内容", type: "textarea" },
          {
            name: "patientWords",
            label: "患者の答え（何をするのか、何が心配かを、自分の言葉で話してもらう）",
            type: "textarea",
          },
          {
            name: "understanding",
            label: "理解の確認",
            type: "select",
            options: [CONFIRMED, "確かめられなかった"],
            required: true,
            width: "half",
          },
          {
            name: "decision",
            label: "患者の決めたこと",
            type: "custom",
            width: "half",
            render: ({ value, onChange }) => (
              <DecisionInput
                value={value as Decision | ""}
                language={record.language}
                strokes={strokes}
                formName={formName}
                hasSignature={record.signatureFileId !== null}
                onChange={onChange}
                onSign={setStrokes}
              />
            ),
          },
          {
            name: "decisionReason",
            label: "確かめられなかった理由。同意しない理由と、伝えたほかの方法",
            type: "textarea",
            required: true,
            maxLength: 1000,
            when: ({ understanding, decision }) =>
              understanding === "確かめられなかった" || decision === "同意しない" || decision === "考えたい",
          },
        ]}
        initial={{
          addedText: record.addedText ?? "",
          patientWords: record.patientWords ?? "",
          understanding: record.understanding ?? "",
          decision: record.decision ?? "",
          decisionReason: record.decisionReason ?? "",
        }}
        validate={({ understanding, decision, patientWords }) => ({
          patientWords:
            understanding === CONFIRMED && isOnlyYes(patientWords ?? "")
              ? "「はい」だけでは、理解の確認になりません。患者の言葉か、質問への答えを書いてください。"
              : undefined,
          decision:
            understanding !== CONFIRMED && decision === "同意する"
              ? "理解を確かめられないときは、「同意する」を選べません。"
              : undefined,
        })}
        note={() =>
          questions.length > 0 && (
            <Notice tone="info" title="理解を確かめる質問">
              <ul className="list-disc pl-5">
                {questions.map((question) => (
                  <li key={question}>{question}</li>
                ))}
              </ul>
            </Notice>
          )
        }
        action="内容を確かめる"
        onSave={save}
        onDelete={async () => {
          await act(DISCARD, { id: record.id });
          onClose();
        }}
      />
    </>
  );
}

/** 「はい」とうなずいただけの答え（BR-471） */
const isOnlyYes = (words: string) => /^(はい|ええ|うん|yes|ok|是|是的|好|好的)?[。.!！\s]*$/i.test(words.trim());

/** 患者に画面を渡して、答えと署名をもらう。自分で書けないときは、職員が選ぶ */
function DecisionInput({
  value,
  language,
  formName,
  strokes,
  hasSignature,
  onChange,
  onSign,
}: {
  value: Decision | "";
  language: string;
  formName: string;
  strokes: Stroke[];
  hasSignature: boolean;
  onChange: (value: string) => void;
  onSign: (strokes: Stroke[]) => void;
}) {
  const [isAsking, setIsAsking] = useState(false);
  return (
    <div className="flex items-center gap-2">
      <span className="flex h-9.5 flex-1 items-center gap-2 rounded-lg bg-muted px-3 font-medium">
        {value || "まだ"}
        {(strokes.length > 0 || hasSignature) && <Badge variant="done">署名あり</Badge>}
      </span>
      <Button variant="secondary" onClick={() => setIsAsking(true)}>
        答えてもらう
      </Button>
      {isAsking && (
        <PatientView title={{ text: formName }} onClose={() => setIsAsking(false)}>
          <AnswerButtons
            label="患者の決めたこと"
            answers={DECISIONS}
            value={value || null}
            language={language}
            onAnswer={onChange}
          />
          <div className="flex flex-col gap-3">
            <BilingualPhrase name="署名" language={language} />
            <SignaturePad strokes={strokes} onChange={onSign} />
          </div>
          <div className="mt-auto flex justify-end gap-3">
            <Button variant="ghost" size="lg" disabled={strokes.length === 0} onClick={() => onSign([])}>
              署名を消す
            </Button>
            <Button size="lg" disabled={!value} onClick={() => setIsAsking(false)}>
              職員に戻す
            </Button>
          </div>
        </PatientView>
      )}
    </div>
  );
}
