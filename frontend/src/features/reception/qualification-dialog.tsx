"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { TextField } from "@/components/text-field";
import { PatientDialog } from "@/features/patient/patient-dialog";
import { PatientSearch } from "@/features/patient/patient-search";
import { graphql } from "@/gql";
import type { QualificationAnswerFragment } from "@/gql/graphql";
import { formatDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import type { ReceivedPatient } from "./reception-dialog";
import { CARD_KINDS, CARD_OWNER, cardOf, type CardKind } from "./simulated-card";

graphql(`
  fragment QualificationAnswer on QualificationResult {
    message
    check {
      id
      result
      appliedAt
    }
    qualification {
      name
      kana
      birthDate
      sex
      isUncommissioned
    }
    patient {
      id
      name
      patientNumber
    }
    differences {
      item
      registered
      fetched
    }
  }
`);

const PLACE_CARD = graphql(`
  mutation PlaceCard($qualification: QualificationInput!) {
    placeSimulatedCard(qualification: $qualification)
  }
`);

const CHECK_BY_CARD = graphql(`
  mutation CheckByCard {
    checkQualificationByCard {
      ...QualificationAnswer
    }
  }
`);

const CHECK_BY_NUMBER = graphql(`
  mutation CheckByNumber($inquiry: QualificationInquiryInput!) {
    checkQualificationByNumber(inquiry: $inquiry) {
      ...QualificationAnswer
    }
  }
`);

const LINK_CHECK = graphql(`
  mutation LinkCheck($checkId: Long!, $patientId: Long!) {
    linkQualificationCheck(checkId: $checkId, patientId: $patientId) {
      ...QualificationAnswer
    }
  }
`);

const APPLY = graphql(`
  mutation ApplyQualification($checkId: Long!) {
    applyQualification(checkId: $checkId) {
      id
    }
  }
`);

const METHODS = ["マイナンバーカード", "保険証の番号"] as const;

type Props = {
  today: string;
  /** 受付から開いたときの患者 */
  patient?: ReceivedPatient;
  onClose: () => void;
  /** 資格情報がないまま受け付けるとき（UC-017 の A3） */
  onDeclare?: () => void;
  /** 確認した患者の受付を作るとき */
  onReceive?: (patient: ReceivedPatient) => void;
};

/** D03 資格確認（UC-017） */
export function QualificationDialog(props: Props) {
  const [answer, setAnswer] = useState<QualificationAnswerFragment>();
  return (
    <Dialog open onOpenChange={(open) => !open && props.onClose()}>
      <DialogContent className="max-h-[calc(100dvh-4rem)] overflow-y-auto">
        <DialogHeader>
          <DialogTitle>{answer ? "資格確認の結果" : "資格確認"}</DialogTitle>
          <DialogDescription>
            {answer
              ? `${answer.qualification.name}　${formatDate(answer.qualification.birthDate)}生　${answer.qualification.sex}`
              : (props.patient?.name ?? "カードを置いてもらうか、保険証の番号を入れます。")}
          </DialogDescription>
        </DialogHeader>
        {answer ? (
          <Answer answer={answer} {...props} onAnswer={setAnswer} />
        ) : (
          <Inquiry {...props} onAnswer={setAnswer} />
        )}
      </DialogContent>
    </Dialog>
  );
}

function Inquiry({
  today,
  patient: opened,
  onDeclare,
  onAnswer,
}: Props & { onAnswer: (answer: QualificationAnswerFragment) => void }) {
  const act = useAction();
  const { isSending, error, submit } = useSubmit();
  const [method, setMethod] = useState<(typeof METHODS)[number]>("マイナンバーカード");
  const [kind, setKind] = useState<CardKind>("登録どおり");
  const [chosen, setChosen] = useState(opened);
  const [inquiry, setInquiry] = useState({ insurerNumber: "", symbol: "", number: "", birthDate: "" });
  const { data: owner } = useData(CARD_OWNER, { patientId: chosen?.id ?? 0 }, { enabled: !!chosen });
  const card = cardOf(kind, chosen && owner, today);
  const isByCard = method === "マイナンバーカード";

  const send = () =>
    submit(async () => {
      if (isByCard) {
        await act(PLACE_CARD, { qualification: card! });
        onAnswer((await act(CHECK_BY_CARD, {})).checkQualificationByCard);
        return;
      }
      const { insurerNumber, symbol, number, birthDate } = inquiry;
      const sent = { insurerNumber, number, symbol: symbol || null, birthDate: birthDate || null };
      onAnswer((await act(CHECK_BY_NUMBER, { inquiry: sent })).checkQualificationByNumber);
    });

  return (
    <form
      className="flex flex-col gap-4"
      onSubmit={(event) => {
        event.preventDefault();
        send();
      }}
    >
      <Chips label="確認の方法" options={METHODS} value={method} onChange={setMethod} />
      {isByCard ? (
        <div className="flex flex-col gap-3 rounded-lg bg-muted p-3.5">
          <p className="text-xs text-muted-foreground">カードリーダーの代わりに、架空のカードを置きます。</p>
          <Chips
            label="架空のカード"
            options={opened ? CARD_KINDS.slice(0, 3) : CARD_KINDS}
            value={kind}
            onChange={setKind}
          />
          {kind !== "登録のない人" &&
            !opened &&
            (chosen ? (
              <p className="flex items-center justify-between font-bold">
                {chosen.name} のカード
                <Button variant="ghost" size="xs" onClick={() => setChosen(undefined)}>
                  選び直す
                </Button>
              </p>
            ) : (
              <PatientSearch
                label="カードの持ち主"
                onSelect={({ patient }) =>
                  setChosen({ id: patient.id, name: patient.name, detail: patient.patientNumber })
                }
              />
            ))}
          {kind !== "登録のない人" && owner && !card && (
            <Notice tone="pending">生年月日が登録されていないので、カードを作れません。</Notice>
          )}
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-4">
          {(
            [
              ["insurerNumber", "保険者番号"],
              ["symbol", "記号"],
              ["number", "番号"],
              ["birthDate", "生年月日"],
            ] as const
          ).map(([name, label]) => (
            <TextField
              key={name}
              label={label}
              type={name === "birthDate" ? "date" : "text"}
              value={inquiry[name]}
              onChange={(value) => setInquiry({ ...inquiry, [name]: value })}
            />
          ))}
        </div>
      )}
      {error && <Notice tone="problem">{error}</Notice>}
      <DialogFooter>
        {error && onDeclare && (
          <Button variant="secondary" className="mr-auto" onClick={onDeclare}>
            資格情報がないまま受け付ける
          </Button>
        )}
        <Button
          type="submit"
          disabled={isSending || (isByCard ? !card : !inquiry.insurerNumber.trim() || !inquiry.number.trim())}
        >
          {isByCard ? "読み取る" : "照会する"}
        </Button>
      </DialogFooter>
    </form>
  );
}

const TONE = { 一致: "done", 変更あり: "pending", 無効: "problem" } as const;

function Answer({
  answer,
  patient: opened,
  onAnswer,
  onReceive,
  onClose,
}: Props & { answer: QualificationAnswerFragment; onAnswer: (answer: QualificationAnswerFragment) => void }) {
  const act = useAction();
  const { isSending, error, submit } = useSubmit();
  const [isRegistering, setIsRegistering] = useState(false);
  const [isApplied, setIsApplied] = useState(false);
  const { check, qualification, patient, differences, message } = answer;
  const canApply = check.result === "変更あり" && patient && !qualification.isUncommissioned && !isApplied;
  const isOther = opened && patient && patient.id !== opened.id;

  const link = async (patientId: number) =>
    onAnswer((await act(LINK_CHECK, { checkId: check.id, patientId })).linkQualificationCheck);

  return (
    <>
      {isOther && (
        <Notice tone="problem" title="受付の患者と違います">
          このカードは、{patient.name}（{patient.patientNumber}）のものです。
        </Notice>
      )}
      <Notice tone={isApplied ? "done" : qualification.isUncommissioned ? "problem" : TONE[check.result]}>
        {isApplied ? "照会した内容で、保険を更新しました。" : `${message.replace(/（(UC|BR)-\d+）/g, "")}。`}
      </Notice>
      {!isApplied && differences.length > 0 && (
        <Table>
          <TableHeader>
            <TableRow className="hover:bg-transparent">
              <TableHead>違う項目</TableHead>
              <TableHead>登録している内容</TableHead>
              <TableHead>照会した内容</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {differences.map(({ item, registered, fetched }) => (
              <TableRow key={item}>
                <TableCell>{item}</TableCell>
                <TableCell>{registered ?? "―"}</TableCell>
                <TableCell className="font-bold text-problem">{fetched ?? "―"}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      {canApply && (
        <p className="text-muted-foreground">
          更新すると、今の保険は新しい保険の開始日の前日で終わり、照会した内容が登録されます。
        </p>
      )}
      {!patient && (
        <PatientSearch label="関連付ける患者" onSelect={(choice) => submit(() => link(choice.patient.id))} />
      )}
      {error && <Notice tone="problem">{error}</Notice>}
      <DialogFooter>
        {!patient && <Button onClick={() => setIsRegistering(true)}>新しい患者として登録</Button>}
        {patient && onReceive ? (
          <Button
            variant={canApply ? "secondary" : "default"}
            onClick={() => onReceive({ id: patient.id, name: patient.name, detail: patient.patientNumber })}
          >
            {canApply ? "更新しないで受付を作る" : "この患者の受付を作る"}
          </Button>
        ) : (
          patient && (
            <Button variant={canApply ? "secondary" : "default"} onClick={onClose}>
              {canApply ? "更新しない" : "閉じる"}
            </Button>
          )
        )}
        {canApply && (
          <Button
            disabled={isSending}
            onClick={() =>
              submit(async () => {
                await act(APPLY, { checkId: check.id });
                setIsApplied(true);
              })
            }
          >
            照会した内容で更新する
          </Button>
        )}
      </DialogFooter>
      {isRegistering && (
        <PatientDialog
          initial={{ ...qualification, kana: qualification.kana ?? "" }}
          onClose={() => setIsRegistering(false)}
          onSaved={(saved) => link(saved.id)}
        />
      )}
    </>
  );
}
