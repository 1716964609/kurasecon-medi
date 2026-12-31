"use client";

import { FormDialog, SEPARATOR, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { consentFields } from "@/features/accidents/forms";
import { END_REASONS, type Accident, type PaymentMethod, type PaymentRoute } from "@/features/accidents/types";
import { useFakeStore } from "@/fake/store";
import { formatShortDate } from "@/lib/format";
import { combinationNameOf, routeOn, routesOf } from "./combination";
import { insurerOptions, toConsent } from "./dialogs";
import { hasConsent, isLive, paidOf } from "./statements";
import { useAccidents } from "./use-accidents";

const isLumpSum = (v: FormValues) => v.method === "一括対応";
const isHealthInsurance = (v: FormValues) => v.method === "健康保険";
const needsInsurer = (v: FormValues) => isLumpSum(v) || (isHealthInsurance(v) && v.copaymentPayer === "保険会社");
/** その支払方法で、保険会社に渡す文書 */
const documentsOf = (v: FormValues) => (isHealthInsurance(v) ? ["診療報酬明細書"] : ["診断書", "診療報酬明細書"]);

/**
 * D27 支払方法を決める（UC-081、UC-087）、D28 支払方法を切り替える（UC-088）。
 * 今の支払方法が「確認中」なら決める、そうでなければ切り替える
 */
export function RouteDialog({ accident, onClose }: { accident: Accident; onClose: () => void }) {
  const { data } = useFakeStore();
  const { today, setRoute, addConsent } = useAccidents();
  const patient = data.patients.find((p) => p.id === accident.patientId)!;
  const routes = routesOf(data, accident.id);
  const current = routes.at(-1)!;
  const isSwitch = current.method !== "確認中";
  const options = insurerOptions(data, accident.id);
  const canUseHealthInsurance = accident.workRelation === "どちらでもない";
  const lacksConsent = (v: FormValues) =>
    needsInsurer(v) && !!v.accidentInsurerId && !hasConsent(data, v.accidentInsurerId, documentsOf(v), today);

  /** 切り替える日から後の、会計と明細書（UC-088 の手順 2） */
  function affected(startDate: string) {
    const from = routeOn(data, accident.id, startDate);
    const name = from && combinationNameOf(patient, accident, from);
    const sessions = data.sessions.filter(
      (s) =>
        s.patientId === patient.id &&
        s.scheduledAt.slice(0, 10) >= startDate &&
        data.accountings.some((a) => a.sessionId === s.id && a.units.some((unit) => unit.insurance === name)),
    );
    const sheets = data.statements.filter(
      (s) => s.accidentId === accident.id && isLive(s) && s.periodEnd >= startDate && s.purpose !== "患者に交付",
    );
    return { sessions, sheets, hasPayment: sheets.some((s) => paidOf(data, s.id) > 0) };
  }

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={isSwitch ? "支払方法を切り替える" : "支払方法を決める"}
      description={
        isSwitch
          ? `今は「${current.method}」です。切り替える日の前日で終え、その日から後の会計を計算し直します。`
          : "だれが、いつから診療費を払うかを登録します。健康保険を使うかどうかは、患者が決めます。"
      }
      fields={[
        {
          name: "method",
          label: "新しい支払方法",
          type: "select",
          options: (["一括対応", "窓口で全額", "健康保険"] as const).filter((m) => !isSwitch || m !== current.method),
          required: true,
          width: "half",
        },
        { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
        {
          name: "reason",
          label: "切り替える理由",
          type: "select",
          options: END_REASONS,
          required: true,
          width: "half",
          when: () => isSwitch,
        },
        { name: "endNote", label: "理由の補足", width: "half", when: () => isSwitch },
        {
          name: "illnessReport",
          label: "第三者行為による傷病届",
          type: "select",
          options: ["未提出", "提出済"],
          required: true,
          width: "half",
          when: isHealthInsurance,
        },
        {
          name: "illnessReportOn",
          label: "届を出した日",
          type: "date",
          required: true,
          width: "half",
          when: (v) => isHealthInsurance(v) && v.illnessReport === "提出済",
        },
        {
          name: "copaymentPayer",
          label: "一部負担金を払う人",
          type: "select",
          options: ["患者", "保険会社"],
          required: true,
          width: "half",
          when: isHealthInsurance,
        },
        {
          name: "accidentInsurerId",
          label: "支払う保険会社",
          type: "select",
          options,
          required: true,
          width: "half",
          when: needsInsurer,
        },
        { name: "coveredRange", label: "保険会社が認めた傷病と部位", width: "half", when: isLumpSum },
        {
          name: "isExplained",
          label: "保険会社が途中でやめることがあり、そのときは患者が払うことになると説明した",
          type: "check",
          when: isLumpSum,
        },
        ...consentFields(lacksConsent),
      ]}
      initial={{
        startDate: isSwitch ? today : current.startDate,
        illnessReport: "未提出",
        copaymentPayer: "患者",
        accidentInsurerId: options[0]?.value ?? "",
        coveredRange: accident.injuredSite ?? "",
        consentItems: ["診断書", "診療報酬明細書"].join(SEPARATOR),
        consentedOn: today,
        signer: "本人",
      }}
      validate={(v) => {
        const { hasPayment } = affected(v.startDate);
        const last = routes.at(-1)!;
        return {
          method:
            isHealthInsurance(v) && !canUseHealthInsurance
              ? accident.workRelation === "不明"
                ? "先に、仕事中か通勤中かを確かめてください。"
                : "仕事中か通勤中の事故なので、健康保険は使えません。"
              : undefined,
          startDate:
            v.startDate < last.startDate
              ? `今の支払方法の開始日（${formatShortDate(last.startDate)}）より前にはできません。`
              : isSwitch && v.startDate === last.startDate && v.reason !== "登録を間違えた"
                ? "今の支払方法の開始日と同じです。登録を間違えたときだけ選べます。"
                : hasPayment
                  ? "この日から後の分に、もう入金があります。入金のない日を選んでください。"
                  : undefined,
          isExplained: isLumpSum(v) && v.isExplained !== YES ? "患者に説明してから登録してください。" : undefined,
          consentItems:
            lacksConsent(v) && !documentsOf(v).every((item) => v.consentItems?.split(SEPARATOR).includes(item))
              ? `${documentsOf(v).join("と")}への同意が要ります。`
              : undefined,
        };
      }}
      note={(v) => (
        <RouteNote
          values={v}
          isSwitch={isSwitch}
          affected={affected(v.startDate ?? today)}
          hasInsurer={options.length > 0}
          lacksConsent={lacksConsent(v)}
        />
      )}
      action={isSwitch ? "切り替える" : "登録"}
      onSave={(v) => {
        if (lacksConsent(v))
          addConsent({ ...toConsent(v), accidentId: accident.id, accidentInsurerId: v.accidentInsurerId });
        const route: Omit<PaymentRoute, "id" | "accidentId"> = {
          method: v.method as PaymentMethod,
          startDate: v.startDate,
          ...(needsInsurer(v) && { accidentInsurerId: v.accidentInsurerId }),
          ...(isLumpSum(v) && {
            coveredRange: v.coveredRange,
            explainedOn: today,
            explainedBy: data.currentStaff,
          }),
          ...(isHealthInsurance(v) && {
            illnessReport: v.illnessReport as PaymentRoute["illnessReport"],
            illnessReportOn: v.illnessReportOn || undefined,
            copaymentPayer: v.copaymentPayer as PaymentRoute["copaymentPayer"],
          }),
        };
        setRoute(
          accident,
          route,
          isSwitch
            ? { endReason: v.reason as PaymentRoute["endReason"], endNote: v.endNote || undefined }
            : { endReason: "決定" },
        );
        onClose();
      }}
    />
  );
}

function RouteNote({
  values,
  isSwitch,
  affected: { sessions, sheets },
  hasInsurer,
  lacksConsent,
}: {
  values: FormValues;
  isSwitch: boolean;
  affected: { sessions: { id: string; scheduledAt: string }[]; sheets: { id: string; periodStart: string }[] };
  hasInsurer: boolean;
  lacksConsent: boolean;
}) {
  return (
    <div className="flex flex-col gap-2.5">
      {needsInsurer(values) && !hasInsurer && (
        <Notice tone="pending">先に、支払う保険会社を事故に足してください。</Notice>
      )}
      {lacksConsent && (
        <Notice tone="pending" title="この会社に文書を渡す同意が、まだありません">
          同意書に署名してもらい、上の三つの欄に入れてください。同意しないときは、この支払方法は選べません。
        </Notice>
      )}
      {values.method === "健康保険" && (
        <Notice tone="info">
          レセプトの特記事項「10 第三」を、開始日の月の 1 日から付けます。自賠責の基準との差額は、患者に請求できません。
        </Notice>
      )}
      {values.method === "窓口で全額" && (
        <Notice tone="info">患者が全額を払い、あとで自分で自賠責に請求します。診断書と明細書を渡します。</Notice>
      )}
      {(isSwitch || sessions.length > 0) && values.method && (
        <div className="rounded-lg bg-muted px-4 py-3">
          <p className="font-bold">計算し直す会計　{sessions.length} 件</p>
          {sessions.length > 0 && (
            <p>
              {sessions
                .map((s) => formatShortDate(s.scheduledAt))
                .sort()
                .join("、")}
            </p>
          )}
          {sheets.length > 0 && (
            <p className="mt-1 text-pending">
              作ってある明細書が {sheets.length} 枚あります。切り替えた後に、新しい版を作ってください。
            </p>
          )}
        </div>
      )}
    </div>
  );
}
