"use client";

import { useRef, useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { AI_REMAINING, AiNotice, SampleNotice, useAiRemaining } from "@/features/ai/ai-notice";
import { useSavePatientFile } from "@/features/files/patient-files";
import { graphql } from "@/gql";
import type { ForeignMedicineReadingFieldsFragment } from "@/gql/graphql";
import { uploadFile } from "@/lib/api";
import { withoutHeic } from "@/lib/photo";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const READ = graphql(`
  mutation ReadForeignMedicine($storageKey: String!) {
    readForeignMedicine(storageKey: $storageKey) {
      ...ForeignMedicineReadingFields
    }
  }
`);

const SAVE = graphql(`
  mutation SavePatientForeignMedicine($patientId: Long!, $input: PatientForeignMedicineInput!) {
    savePatientForeignMedicine(patientId: $patientId, input: $input) {
      ...PatientForeignMedicineFields
    }
  }
`);

const MARK_UNKNOWN = graphql(`
  mutation MarkForeignMedicineUnknown($id: Long!) {
    markForeignMedicineUnknown(id: $id) {
      ...PatientForeignMedicineFields
    }
  }
`);

type Step =
  | { name: "撮る" }
  | { name: "写真を確かめる"; file: File; url: string }
  | { name: "文字を確かめる"; file: File; reading: ForeignMedicineReadingFieldsFragment }
  | { name: "手で入れる" }
  | { name: "箱がない" };

const RESULT_NOTICES = {
  読めた: { tone: "info", text: "読んだ文字です。箱と見比べて、違うところを直してください。" },
  一部だけ読めた: { tone: "pending", text: "一部だけ読めました。箱を見て、足りない文字を入れてください。" },
  読めない: { tone: "problem", text: "読めませんでした。撮り直すか、箱の文字を手で入れてください。" },
} as const;

/** D41 海外の薬。箱の写真から文字を読む（UC-100 の手順 1～4） */
export function ReadDialog({ patientId, onClose }: { patientId: number; onClose: () => void }) {
  const act = useAction();
  const saveFile = useSavePatientFile();
  const input = useRef<HTMLInputElement>(null);
  const { isSending, reasons, submit } = useSubmit();
  const [step, setStep] = useState<Step>({ name: "撮る" });
  const remaining = useAiRemaining("薬の写真");

  async function save(readText: string, usageByPatient: string, photo?: File) {
    const photoFileId = photo
      ? await saveFile(patientId, photo, { title: "海外の薬の箱", memo: null, patientFileFolderId: null })
      : null;
    const { savePatientForeignMedicine } = await act(SAVE, {
      patientId,
      input: { photoFileId, readText, usageByPatient: usageByPatient || null },
    });
    return savePatientForeignMedicine.record.id;
  }

  if (step.name === "文字を確かめる" || step.name === "手で入れる") {
    const reading = step.name === "文字を確かめる" ? step.reading : null;
    const isSample = Boolean(reading?.madeBy && reading.madeBy !== "本物");
    const notice = reading && !isSample && RESULT_NOTICES[reading.result];
    return (
      <FormDialog
        key={step.name}
        open
        onOpenChange={(open) => !open && onClose()}
        wide
        title="箱の文字を確かめる"
        description="保存すると「確認待ち」になります。次に、患者に確かめてもらいます。"
        fields={[
          {
            name: "readText",
            label: "箱に書かれた文字（1 行目は商品名）",
            type: "textarea",
            required: true,
            maxLength: 2000,
          },
        ]}
        initial={{ readText: reading?.lines.join("\n") ?? "" }}
        note={() => (
          <div className="flex flex-col gap-2.5 empty:hidden">
            {notice && <Notice tone={notice.tone}>{notice.text}</Notice>}
            {reading?.madeBy && (
              <SampleNotice madeBy={reading.madeBy} title="見本の箱の文字です">
                撮った写真とは、関係がありません。
              </SampleNotice>
            )}
            {reading?.known && (
              <Notice tone="info" title="承認番号が同じ薬が、院内の辞書にあります">
                {reading.known.medicine.name}（
                {reading.known.ingredients
                  .map(({ name, strength }) => [name, strength].filter(Boolean).join(" "))
                  .join("、")}
                ）
              </Notice>
            )}
          </div>
        )}
        onSave={async ({ readText }) => {
          await save(readText, "", step.name === "文字を確かめる" ? step.file : undefined);
          onClose();
        }}
      />
    );
  }
  if (step.name === "箱がない") {
    return (
      <FormDialog
        key={step.name}
        open
        onOpenChange={(open) => !open && onClose()}
        title="箱も説明書もない薬"
        description="「成分不明」として登録し、成分の分からない薬があることを医師に示します。"
        fields={[
          { name: "readText", label: "患者から聞いた名前", required: true, maxLength: 300 },
          { name: "usageByPatient", label: "患者が言った、飲み方と目的", type: "textarea", maxLength: 500 },
        ]}
        onSave={async ({ readText, usageByPatient }) => {
          await act(MARK_UNKNOWN, { id: await save(readText, usageByPatient) });
          onClose();
        }}
      />
    );
  }

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>海外の薬を足す</DialogTitle>
          <DialogDescription>
            箱、シート、または説明書の文字を読みます。錠剤の色や形から、薬は当てません。
          </DialogDescription>
        </DialogHeader>
        <input
          ref={input}
          type="file"
          hidden
          accept="image/*"
          capture="environment"
          aria-label="薬の箱の写真"
          onChange={(event) => {
            const file = event.target.files?.[0];
            event.target.value = "";
            if (!file) return;
            submit(async () => {
              const photo = await withoutHeic(file);
              setStep({ name: "写真を確かめる", file: photo, url: URL.createObjectURL(photo) });
            });
          }}
        />
        {step.name === "写真を確かめる" && (
          <>
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img src={step.url} alt="撮った写真" className="max-h-72 rounded-lg object-contain" />
            <AiNotice
              remaining={remaining}
              title="この写真を送ります"
              sends="写真は、文字を読むために"
              caution="患者の氏名や番号が写っているときだけ、撮り直してください。"
              sample="写真の代わりに、見本の箱の文字"
            />
          </>
        )}
        <Refusal reasons={reasons} />
        {step.name === "写真を確かめる" ? (
          <DialogFooter>
            <Button variant="secondary" disabled={isSending} onClick={() => input.current?.click()}>
              撮り直す
            </Button>
            <Button
              disabled={remaining === undefined || isSending}
              onClick={() =>
                submit(async () => {
                  const { key } = await uploadFile(step.file);
                  const { readForeignMedicine: reading } = await act(READ, { storageKey: key }, [AI_REMAINING]);
                  setStep({ name: "文字を確かめる", file: step.file, reading });
                })
              }
            >
              {isSending ? "読んでいます" : remaining ? "写っていないので、文字を読む" : "文字を読む"}
            </Button>
          </DialogFooter>
        ) : (
          <div className="flex flex-col gap-2.5">
            <Button size="lg" disabled={isSending} onClick={() => input.current?.click()}>
              {isSending ? "写真を開いています" : "箱の写真を撮る"}
            </Button>
            <Button variant="secondary" onClick={() => setStep({ name: "手で入れる" })}>
              箱の文字を手で入れる
            </Button>
            <Button variant="ghost" onClick={() => setStep({ name: "箱がない" })}>
              箱も説明書もない
            </Button>
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}
