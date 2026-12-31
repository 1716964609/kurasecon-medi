"use client";

import { ShieldAlertIcon } from "lucide-react";
import { useState } from "react";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import type { AllergyKind } from "@/fake/types";

const isActive = (period: { startDate: string; endDate?: string }, today: string) =>
  period.startDate <= today && (!period.endDate || period.endDate >= today);

export type AllergyState = "あり" | "なし" | "未確認";

/** 登録が 0 件でも、確認の記録がなければ「なし」とは言わない（BR-220） */
export function allergyState(data: FakeData, patientId: string, kind: AllergyKind) {
  const today = data.now.slice(0, 10);
  const substances = data.allergies
    .filter((a) => a.patientId === patientId && a.kind === kind && isActive(a, today))
    .map((a) => a.substance);
  const last = data.allergyConfirmations
    .filter((c) => c.patientId === patientId && c.kind === kind && !c.cancelledAt)
    .sort((a, b) => b.at.localeCompare(a.at) || Number(b.id) - Number(a.id))[0];
  const state: AllergyState = substances.length > 0 ? "あり" : last?.type === "確認" ? "なし" : "未確認";
  return { state, substances, last };
}

/** 氏名の横に出す注意事項。感染症は、周りの人に見えないように、押したときだけ病名を出す（BR-223） */
export function CautionBadges({ patientId }: { patientId: string }) {
  const { data } = useFakeStore();
  const [showsInfections, setShowsInfections] = useState(false);
  const today = data.now.slice(0, 10);
  const allergies = data.allergies.filter((a) => a.patientId === patientId && isActive(a, today));
  const infections = data.infections.filter((i) => i.patientId === patientId && isActive(i, today));

  return (
    <>
      {allergies.map((allergy) => (
        <Badge key={allergy.id} variant="problem">
          {allergy.substance}アレルギー
        </Badge>
      ))}
      {infections.length > 0 && (
        <button
          type="button"
          aria-label="感染症を表示する"
          aria-expanded={showsInfections}
          className="rounded-full outline-none focus-visible:ring-2 focus-visible:ring-ring"
          onClick={(event) => {
            event.stopPropagation();
            setShowsInfections(!showsInfections);
          }}
        >
          <Badge variant="problem">
            <ShieldAlertIcon aria-hidden />
            {showsInfections && infections.map((i) => (i.isSuspected ? `${i.name}の疑い` : i.name)).join("、")}
          </Badge>
        </button>
      )}
    </>
  );
}

/** オーダーの入力に出すアレルギー。薬や食材との照合はしない（BR-224） */
export function AllergyNote({ patientId, kind }: { patientId: string; kind: AllergyKind }) {
  const { data } = useFakeStore();
  const { state, substances } = allergyState(data, patientId, kind);
  if (state === "なし") return <p className="text-muted-foreground">{kind}のアレルギー：なし</p>;
  if (state === "未確認") return <Notice tone="pending">{kind}のアレルギーは、まだ確認していません。</Notice>;
  return (
    <Notice tone="problem">
      <strong>
        {kind}のアレルギー：{substances.join("、")}
      </strong>
    </Notice>
  );
}
