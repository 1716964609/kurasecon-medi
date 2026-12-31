"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Notice } from "@/components/notice";
import { SearchList } from "@/components/search-list";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { useFakeStore } from "@/fake/store";
import type { Patient } from "@/fake/types";
import { PatientDialog } from "../patient/patient-dialog";
import { formatDate } from "@/lib/format";

type Card = Pick<Patient, "name" | "kana" | "birthDate" | "sex">;

/** カードリーダーの代わりに選ぶ見本のカード */
const SAMPLE_CARDS: Record<string, Card> = {
  登録のある人: { name: "架空 あおい", kana: "カクウ アオイ", birthDate: "2001-02-14", sex: "女" },
  登録のない人: { name: "仮名 ひなた", kana: "カメイ ヒナタ", birthDate: "1988-08-20", sex: "男" },
};
const CARD_NAMES = Object.keys(SAMPLE_CARDS);

/** D03 のうち、マイナンバーカードでの受付（UC-017 の手順 1～3、A4） */
export function CardDialog({
  open,
  onOpenChange,
  onFound,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onFound: (patient: Patient) => void;
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>カードで受付</DialogTitle>
          <DialogDescription>マイナンバーカードを、カードリーダーに置いてもらいます。</DialogDescription>
        </DialogHeader>
        <CardBody onFound={onFound} />
      </DialogContent>
    </Dialog>
  );
}

function CardBody({ onFound }: { onFound: (patient: Patient) => void }) {
  const { data } = useFakeStore();
  const [cardName, setCardName] = useState(CARD_NAMES[0]);
  const [card, setCard] = useState<Card | null>(null);
  const [error, setError] = useState(false);
  const [isRegistering, setIsRegistering] = useState(false);
  const patient = card && data.patients.find((p) => p.name === card.name && p.birthDate === card.birthDate);

  function read() {
    const succeeded = data.simulators.カードリーダー === "成功";
    setError(!succeeded);
    setCard(succeeded ? SAMPLE_CARDS[cardName] : null);
  }

  if (!card) {
    return (
      <>
        <Chips label="見本のカード" options={CARD_NAMES} value={cardName} onChange={setCardName} />
        {error && (
          <Notice tone="problem" title="カードを読めませんでした">
            もう一度置いてもらうか、保険証の番号で受け付けてください。
          </Notice>
        )}
        <DialogFooter>
          <Button onClick={read}>読み取る</Button>
        </DialogFooter>
      </>
    );
  }
  return (
    <>
      <div className="rounded-lg bg-muted px-4 py-3">
        <p className="text-lg font-bold">{card.name}</p>
        <p className="text-muted-foreground">
          {card.kana}　{formatDate(card.birthDate)}生　{card.sex}
        </p>
      </div>
      {patient ? (
        <>
          <Notice tone="done" title="登録のある患者です">
            患者番号　{patient.patientNumber}
          </Notice>
          <DialogFooter>
            <Button onClick={() => onFound(patient)}>この患者の受付を作る</Button>
          </DialogFooter>
        </>
      ) : (
        <>
          <Notice tone="pending" title="当てはまる患者がいません">
            登録のある患者に関連付けるか、新しい患者として登録してください。
          </Notice>
          <SearchList
            label="関連付ける患者"
            items={data.patients}
            fields={(p) => [p.patientNumber, p.name, p.kana]}
            itemKey={(p) => p.id}
            placeholder="関連付ける患者を探す"
            onSelect={onFound}
          >
            {(p) => (
              <>
                <span className="font-bold">{p.name}</span>
                <span className="text-xs text-muted-foreground">{p.patientNumber}</span>
              </>
            )}
          </SearchList>
          <DialogFooter>
            <Button onClick={() => setIsRegistering(true)}>新しい患者として登録</Button>
          </DialogFooter>
          <PatientDialog open={isRegistering} onOpenChange={setIsRegistering} initial={card} onSaved={onFound} />
        </>
      )}
    </>
  );
}
