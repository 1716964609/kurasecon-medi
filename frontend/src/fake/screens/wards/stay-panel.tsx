"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { Barcode } from "@/components/barcode";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { useFakeStore } from "@/fake/store";
import type { Hospitalization, Patient } from "@/fake/types";
import { formatAge, formatDate, formatShortDate } from "@/lib/format";
import { bedLabel, isInHospital } from "./stay";
import type { StayTarget } from "./stay-dialog";
import { useStays } from "./use-stays";

/** 選んだ患者の、入院と移動と退院の操作（UC-023～026） */
export function StayPanel({
  stay,
  patient,
  onOpen,
}: {
  stay?: Hospitalization;
  patient?: Patient;
  onOpen: (target: StayTarget) => void;
}) {
  const { data } = useFakeStore();
  const { admit, remove, completeMove, removeMove, cancelDischarge } = useStays();
  const router = useRouter();
  const [isRemoving, setIsRemoving] = useState(false);
  const [printing, setPrinting] = useState<"リストバンド" | "ベッドネーム" | null>(null);

  if (!stay || !patient) return <EmptyPanel>一覧から患者を選ぶと、ここに操作が出ます。</EmptyPanel>;

  const today = data.now.slice(0, 10);
  const pendingMoves = stay.moves.filter((move) => !move.isCompleted);

  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}　{formatAge(patient.birthDate, today)} {patient.sex}
        </p>
        <p className="mt-2 text-xs text-muted-foreground">
          {bedLabel(data, stay.roomId, stay.bed)}
          {stay.countedFrom && stay.countedFrom !== stay.admittedOn && (
            <>
              <br />
              起算日 {formatShortDate(stay.countedFrom)}
            </>
          )}
        </p>
      </div>

      {pendingMoves.map((move) => (
        <Notice
          key={move.id}
          tone="info"
          title={`${move.kind}の予定`}
          action="完了"
          onAction={() => completeMove(stay, move)}
        >
          {formatShortDate(move.on)}　
          {move.kind === "転科" ? `${move.department} ${move.doctor}` : bedLabel(data, move.roomId, move.bed)}
          <button type="button" className="ml-2 underline" onClick={() => removeMove(stay, move)}>
            予定を消す
          </button>
        </Notice>
      ))}

      {stay.status === "入院予定" ? (
        <ActionGroup>
          <ActionItem
            disabled={!stay.admittedOn || !stay.roomId}
            title={!stay.admittedOn || !stay.roomId ? "入院日と病床を決めてください" : undefined}
            onClick={() => admit(stay)}
          >
            入院を完了
          </ActionItem>
          <ActionItem onClick={() => setIsRemoving(true)}>入院を取り消す</ActionItem>
        </ActionGroup>
      ) : (
        <ActionGroup>
          <ActionItem onClick={() => router.push(`/patients/${patient.id}/records`)}>記録を開く</ActionItem>
          <ActionItem onClick={() => router.push(`/patients/${patient.id}/orders`)}>オーダーを開く</ActionItem>
          <ActionItem onClick={() => router.push(`/patients/${patient.id}/data`)}>データを開く</ActionItem>
        </ActionGroup>
      )}

      {isInHospital(stay) && (
        <>
          <ActionGroup>
            <ActionItem onClick={() => onOpen({ kind: "転棟・転室", stay })}>転棟、転室</ActionItem>
            <ActionItem onClick={() => onOpen({ kind: "転科", stay })}>転科</ActionItem>
            <ActionItem onClick={() => onOpen({ kind: "他院受診", stay })}>他院受診</ActionItem>
          </ActionGroup>
          <ActionGroup>
            <ActionItem onClick={() => onOpen({ kind: "退院予定", stay })}>
              {stay.status === "退院予定" ? "退院予定を直す" : "退院予定"}
            </ActionItem>
            <ActionItem onClick={() => onOpen({ kind: "退院", stay })}>退院を完了</ActionItem>
          </ActionGroup>
          <ActionGroup>
            <ActionItem onClick={() => setPrinting("リストバンド")}>リストバンドを印刷</ActionItem>
            <ActionItem onClick={() => setPrinting("ベッドネーム")}>ベッドネームを印刷</ActionItem>
          </ActionGroup>
        </>
      )}
      {stay.status === "退院済" && (
        <ActionGroup>
          <ActionItem onClick={() => cancelDischarge(stay)}>退院を取り消す</ActionItem>
        </ActionGroup>
      )}
      {stay.outsideVisits.length > 0 && (
        <div className="px-1 text-xs">
          <p className="font-bold">他院受診</p>
          {stay.outsideVisits.map((visit) => (
            <p key={visit.id} className="text-muted-foreground">
              {formatShortDate(visit.visitedOn)} {visit.institution}
              {visit.reductionRate > 0 && `　−${visit.reductionRate}%`}
            </p>
          ))}
        </div>
      )}

      <ConfirmDialog
        open={isRemoving}
        onOpenChange={setIsRemoving}
        title="入院を取り消しますか"
        description={`${patient.name} さんの入院の登録を消します。元には戻せません。`}
        action="取り消す"
        onConfirm={() => remove(stay.id)}
      />
      <PrintDialog
        open={printing !== null}
        onOpenChange={() => setPrinting(null)}
        title={`${printing ?? ""}のプレビュー`}
        fileName={[printing, patient.patientNumber]}
      >
        <div className="m-auto flex w-full items-center justify-between gap-6 rounded-lg border-2 border-black px-6 py-5">
          <div>
            <p className="text-2xl font-bold">{patient.name} 様</p>
            <p>{patient.kana}</p>
            <p className="mt-2 text-sm">
              {patient.birthDate && formatDate(patient.birthDate)}生　{patient.sex}
            </p>
            {printing === "ベッドネーム" && (
              <p className="text-sm">
                {stay.department}　担当 {stay.doctor}
              </p>
            )}
          </div>
          <Barcode value={patient.patientNumber} />
        </div>
      </PrintDialog>
    </>
  );
}
