"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { nextId, useFakeStore } from "@/fake/store";
import type { ElectronicPrescription, Order, Patient, Prescription } from "@/fake/types";
import { accidentsOn } from "@/fake/screens/accidents/combination";
import { insuranceLabel } from "@/features/patient/insurance-label";
import { formatDate, formatDateTime } from "@/lib/format";
import { amountOf, doseLabel } from "./prescription";

const FORMS = ["電子", "紙（引換番号あり）", "紙（引換番号なし）"] as const;
const PAYMENTS = ["ふだんの保険", "事故の分（自賠責）"] as const;
const STATUS_VARIANT = {
  登録済: "done",
  失敗: "problem",
  取消済: "outline",
  再登録により無効: "outline",
} as const;

/** D10 処方箋の発行（UC-036）。相手側の応答は S38 で選ぶ */
export function IssueDialog({
  order,
  patient,
  onClose,
}: {
  order: (Order & Prescription) | null;
  patient: Patient;
  onClose: () => void;
}) {
  return (
    <Dialog open={order !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-xl">
        {order && <IssueBody key={order.id} order={order} patient={patient} onClose={onClose} />}
      </DialogContent>
    </Dialog>
  );
}

function IssueBody({
  order,
  patient,
  onClose,
}: {
  order: Order & Prescription;
  patient: Patient;
  onClose: () => void;
}) {
  const { data, update } = useFakeStore();
  // 職員が代わりに入力した処方は、電子処方箋にできない（BR-096）
  const isByProxy = data.staffMembers.find((s) => s.name === order.enteredBy)?.role !== "医師";
  const forms = isByProxy ? FORMS.filter((f) => f !== "電子") : FORMS;
  const [form, setForm] = useState<ElectronicPrescription["form"]>(forms[0]);
  const [error, setError] = useState<string | null>(null);
  const [printing, setPrinting] = useState<ElectronicPrescription | null>(null);

  const today = data.now.slice(0, 10);
  // 自賠責で払う処方には、健康保険を使わないことを備考に書く（BR-364）
  const hasLiability = accidentsOn(data, patient.id, today).some(
    ({ route }) => route.method !== "健康保険" && route.method !== "労災",
  );
  const [payment, setPayment] = useState<(typeof PAYMENTS)[number]>(PAYMENTS[0]);
  const isLiability = hasLiability && payment === "事故の分（自賠責）";
  // 印字すると決めたコメントと、後発品に変えられない理由（BR-085、BR-086）
  const remarks = [
    ...(isLiability ? ["自賠責"] : []),
    ...order.rps.flatMap((rp) =>
      rp.items.flatMap((item) =>
        [item.substitutionReason, item.printsComment && item.comment]
          .filter(Boolean)
          .map((text) => `${item.medicine.name}：${text}`),
      ),
    ),
  ];
  const history = data.electronicPrescriptions.filter((p) => p.orderId === order.id);
  const isAuthenticated = data.hpkiAuthenticatedOn === today;
  // 認証が要るのは、電子処方箋を選んだときだけ（BR-093）
  const needsAuthentication = form === "電子" && !isAuthenticated;

  function authenticate() {
    if (data.simulators["HPKI 認証"] === "成功") {
      setError(null);
      update(() => ({ hpkiAuthenticatedOn: today }));
    } else setError("HPKI 認証ができませんでした。カードを確かめて、もう一度試してください。");
  }

  function issue() {
    const usesService = form !== "紙（引換番号なし）";
    const succeeded = !usesService || data.simulators.電子処方箋 === "成功";
    const issued: ElectronicPrescription = {
      id: nextId(data.electronicPrescriptions),
      orderId: order.id,
      form,
      exchangeNumber: usesService && succeeded ? `見本-${order.id.padStart(4, "0")}` : undefined,
      registeredAt: data.now,
      status: succeeded ? "登録済" : "失敗",
    };
    update((d) => ({
      electronicPrescriptions: [
        // 出し直すと、前のものは無効になる（BR-095）
        ...d.electronicPrescriptions.map((p) =>
          succeeded && p.orderId === order.id && p.status === "登録済"
            ? { ...p, status: "再登録により無効" as const }
            : p,
        ),
        issued,
      ],
    }));
    if (succeeded) {
      setError(null);
      setPrinting(issued);
    } else {
      setError("電子処方箋管理サービスに登録できませんでした。やり直すか、紙（引換番号なし）に変えてください。");
      setForm("紙（引換番号なし）");
    }
  }

  return (
    <>
      <DialogHeader>
        <DialogTitle>処方箋の発行</DialogTitle>
        <DialogDescription>
          <span className="mr-3 font-bold text-foreground">{patient.name}</span>
          {patient.patientNumber}
        </DialogDescription>
      </DialogHeader>

      <div className="flex min-h-0 flex-col gap-4 overflow-y-auto">
        <Chips label="発行形態" options={forms} value={form} onChange={setForm} />
        {hasLiability && (
          <div className="flex flex-col gap-2">
            <Chips label="支払い" options={PAYMENTS} value={payment} onChange={setPayment} />
            <p className="text-xs text-muted-foreground">
              治療中の交通事故があります。事故の分なら、健康保険を印刷せず、備考に「自賠責」と書きます。
            </p>
          </div>
        )}
        {isByProxy && (
          <Notice tone="info">{order.enteredBy} さんが代わりに入力した処方なので、電子処方箋にはできません。</Notice>
        )}
        {needsAuthentication && (
          <Notice tone="pending" title="HPKI 認証が必要です" action="認証する" onAction={authenticate}>
            認証は 1 日有効です。
          </Notice>
        )}
        {error && <Notice tone="problem">{error}</Notice>}
        {history.length > 0 && (
          <section aria-label="登録の履歴">
            <h3 className="mb-1 font-bold">登録の履歴</h3>
            <ul className="divide-y border-y">
              {history.map((entry) => (
                <li key={entry.id} className="flex items-center gap-2.5 py-2">
                  <span className="text-xs text-muted-foreground">{formatDateTime(entry.registeredAt)}</span>
                  {entry.form}
                  <Badge variant={STATUS_VARIANT[entry.status]}>{entry.status}</Badge>
                  {entry.status === "登録済" && (
                    <span className="ml-auto flex gap-1">
                      <Button variant="ghost" size="xs" onClick={() => setPrinting(entry)}>
                        印刷
                      </Button>
                      <Button
                        variant="ghost"
                        size="xs"
                        className="text-muted-foreground"
                        onClick={() =>
                          update((d) => ({
                            electronicPrescriptions: d.electronicPrescriptions.map((p) =>
                              p.id === entry.id ? { ...p, status: "取消済" } : p,
                            ),
                          }))
                        }
                      >
                        取り消す
                      </Button>
                    </span>
                  )}
                </li>
              ))}
            </ul>
          </section>
        )}
      </div>

      <DialogFooter>
        <Button variant="secondary" onClick={onClose}>
          閉じる
        </Button>
        <Button disabled={needsAuthentication} onClick={issue}>
          発行する
        </Button>
      </DialogFooter>

      <PrintDialog
        open={printing !== null}
        onOpenChange={(open) => !open && setPrinting(null)}
        title={printing?.form === "電子" ? "処方内容の控え" : "処方箋"}
        fileName={[printing?.form === "電子" ? "処方内容の控え" : "処方箋"]}
      >
        <p className="text-center text-2xl font-bold tracking-widest">
          {printing?.form === "電子" ? "処方内容（控え）" : "処方箋"}
        </p>
        <div className="flex justify-between text-sm">
          <div>
            <p className="text-lg font-bold">{patient.name}</p>
            <p>
              {formatDate(patient.birthDate)}生　{patient.sex}
            </p>
            {order.rps.some((rp) => rp.items.some((item) => item.medicine.isNarcotic)) && <p>{patient.address}</p>}
            {!isLiability && <p>保険　{insuranceLabel(patient.insurance)}</p>}
          </div>
          <div className="text-right">
            <p>交付日　{formatDate(data.now)}</p>
            <p>{data.institution.name}</p>
            <p>医師　{order.enteredBy}</p>
            {/* 麻薬の処方箋には、免許番号と患者の住所を印字する（BR-080） */}
            {order.rps.some((rp) => rp.items.some((item) => item.medicine.isNarcotic)) && (
              <p>麻薬施用者免許　{data.staffMembers.find((s) => s.name === order.enteredBy)?.narcoticLicense}</p>
            )}
          </div>
        </div>
        {printing?.exchangeNumber && (
          <p className="border border-black px-4 py-2 text-center">引換番号　{printing.exchangeNumber}</p>
        )}
        <ol className="flex flex-col gap-4 text-sm">
          {order.rps.map((rp, index) => (
            <li key={index}>
              <p className="font-bold">Rp {index + 1}</p>
              {rp.items.map((item) => (
                <p key={item.medicine.id} className="flex justify-between">
                  <span>
                    {item.medicine.name}
                    {item.genericSubstitution && `　${item.genericSubstitution}：レ`}
                    {item.otcJudgement && `　特別の料金：${item.otcJudgement.result}`}
                  </span>
                  <span>
                    {doseLabel(rp)} {item.dose}
                    {item.medicine.unit}
                  </span>
                </p>
              ))}
              <p>
                {rp.usage?.name}　{amountOf(rp)}
              </p>
            </li>
          ))}
        </ol>
        {order.refillCount && <p className="text-sm">リフィル可　{order.refillCount}回</p>}
        {remarks.length > 0 && (
          <div className="border-t border-black pt-3 text-sm">
            <p className="font-bold">備考</p>
            {remarks.map((remark) => (
              <p key={remark}>{remark}</p>
            ))}
          </div>
        )}
      </PrintDialog>
    </>
  );
}
