"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import type { OtcCheck } from "./otc-similar";

const RECORD = graphql(`
  mutation RecordPregnancyAnswer($patientId: Long!, $input: PregnancyAnswerInput!) {
    recordPregnancyAnswer(patientId: $patientId, input: $input) {
      id
    }
  }
`);

const PREGNANCIES = ["していない", "妊娠中", "可能性がある"] as const;
const LACTATIONS = ["していない", "授乳中"] as const;
const METHODS = ["問診票", "口頭", "母子健康手帳", "診療録"] as const;

const PREGNANCY_TEXT = { していない: "妊娠していない", 妊娠中: "妊娠中", 可能性がある: "妊娠の可能性がある" };

/** 妊娠と授乳の回答。受診のたびに確かめ、前の回答は残す（UC-035 の A5、BR-256） */
export function PregnancyCheck({ patientId, check }: { patientId: number; check: OtcCheck }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [isEditing, setIsEditing] = useState(false);
  const [pregnancy, setPregnancy] = useState<(typeof PREGNANCIES)[number]>("していない");
  const [lactation, setLactation] = useState<(typeof LACTATIONS)[number]>("していない");
  const [method, setMethod] = useState<(typeof METHODS)[number]>("問診票");
  const { pregnancyNotice: notice, pregnancyAnswer: answer } = check;

  return (
    <div role="group" aria-label="妊娠と授乳" className="flex flex-col gap-2.5 rounded-lg bg-info-soft px-3.5 py-2.5">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5 text-info">
        <p className="text-[0.8125rem]">
          {notice
            ? `${notice}。`
            : answer &&
              `今日の回答：${PREGNANCY_TEXT[answer.pregnancy]}、${answer.isLactating ? "授乳中" : "授乳していない"}（${answer.method}）`}
        </p>
        {!isEditing && (
          <Button type="button" variant="ghost" size="xs" className="ml-auto" onClick={() => setIsEditing(true)}>
            {notice ? "回答を入れる" : "入れ直す"}
          </Button>
        )}
      </div>
      {isEditing && (
        <div className="grid grid-cols-[4.5rem_1fr] items-center gap-x-3 gap-y-2">
          <span>妊娠</span>
          <Chips label="妊娠" options={PREGNANCIES} value={pregnancy} onChange={setPregnancy} />
          <span>授乳</span>
          <Chips label="授乳" options={LACTATIONS} value={lactation} onChange={setLactation} />
          <span>確かめ方</span>
          <Chips label="確かめ方" options={METHODS} value={method} onChange={setMethod} />
          <Button
            type="button"
            size="sm"
            className="col-start-2 justify-self-start"
            disabled={isSending}
            onClick={() =>
              submit(async () => {
                await act(RECORD, { patientId, input: { pregnancy, isLactating: lactation === "授乳中", method } });
                setIsEditing(false);
              })
            }
          >
            回答を残す
          </Button>
        </div>
      )}
      <Refusal reasons={reasons} />
    </div>
  );
}
