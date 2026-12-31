"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import { PREGNANCIES, PREGNANCY_METHODS, type PregnancyAnswer } from "@/fake/types";
import { formatShortDate } from "@/lib/format";

const LACTATIONS = ["していない", "授乳中"] as const;

/** 新しい順の回答と、今日の回答 */
export function usePregnancyAnswers(patientId: string | undefined) {
  const { data } = useFakeStore();
  const latest = data.pregnancyAnswers.findLast((a) => a.patientId === patientId);
  return { latest, today: latest?.answeredOn === data.now.slice(0, 10) ? latest : undefined };
}

const PREGNANCY_TEXT = { していない: "妊娠していない", 妊娠中: "妊娠中", 可能性がある: "妊娠の可能性がある" };

const describe = (a: PregnancyAnswer) =>
  `${PREGNANCY_TEXT[a.pregnancy]}、${a.isLactating ? "授乳中" : "授乳していない"}（${a.method}）`;

/** 妊娠と授乳の回答。受診のたびに確かめ、前の回答は残す（UC-035 の A5、BR-256） */
export function PregnancyCheck({ patientId }: { patientId: string }) {
  const { data, update } = useFakeStore();
  const { latest, today } = usePregnancyAnswers(patientId);
  const [isEditing, setIsEditing] = useState(false);
  const [pregnancy, setPregnancy] = useState<(typeof PREGNANCIES)[number]>("していない");
  const [lactation, setLactation] = useState<(typeof LACTATIONS)[number]>("していない");
  const [method, setMethod] = useState<(typeof PREGNANCY_METHODS)[number]>("問診票");

  function save() {
    update((d) => ({
      pregnancyAnswers: [
        ...d.pregnancyAnswers,
        {
          id: nextId(d.pregnancyAnswers),
          patientId,
          answeredOn: d.now.slice(0, 10),
          pregnancy,
          isLactating: lactation === "授乳中",
          method,
          by: data.currentStaff,
        },
      ],
    }));
    setIsEditing(false);
  }

  return (
    <div role="group" aria-label="妊娠と授乳" className="flex flex-col gap-2.5 rounded-lg bg-info-soft px-3.5 py-2.5">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5 text-info">
        <p className="text-[0.8125rem]">
          {today
            ? `今日の回答：${describe(today)}`
            : `妊娠と授乳は、今回まだ確かめていません。${latest ? `前回 ${formatShortDate(latest.answeredOn)}：${describe(latest)}` : ""}`}
        </p>
        {!isEditing && (
          <Button type="button" variant="ghost" size="xs" className="ml-auto" onClick={() => setIsEditing(true)}>
            {today ? "入れ直す" : "回答を入れる"}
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
          <Chips label="確かめ方" options={PREGNANCY_METHODS} value={method} onChange={setMethod} />
          <Button type="button" size="sm" className="col-start-2 justify-self-start" onClick={save}>
            回答を残す
          </Button>
        </div>
      )}
    </div>
  );
}
