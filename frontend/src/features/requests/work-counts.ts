import { useOpenHints, useHintsStarted } from "@/features/hints/hint";
import { useOpenInquiries } from "@/features/hints/inquiry";
import { graphql } from "@/gql";
import type { OrderKind } from "@/features/orders/order-view";
import { roleOf, type Role } from "@/guide";
import { useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import type { View } from "./request-rows";

const WORK_COUNTS = graphql(`
  query WorkCounts($statuses: [OrderStatus!], $kinds: [OrderKind!], $doctorId: Long, $isDoctor: Boolean!) {
    orderRequests(statuses: $statuses, kinds: $kinds, doctorId: $doctorId) {
      request {
        order {
          id
          status
        }
      }
    }
    confirmationRequests(doctorId: $doctorId, status: "未確認") @include(if: $isDoctor) {
      currentContent
      diseaseName
    }
    accidentCertificatesToConfirm @include(if: $isDoctor) {
      certificate {
        certificate {
          id
        }
      }
    }
  }
`);

/** 受諾して実施する職種と、その種類 */
const ACCEPTED_KINDS: Partial<Record<Role, OrderKind[]>> = {
  看護師: ["輸血"],
  薬剤師: ["処方", "注射"],
  臨床検査技師: ["検体検査", "生体検査"],
  診療放射線技師: ["照射"],
  療法士: ["リハビリ"],
  管理栄養士: ["食事"],
};

export type WorkCounts = Partial<Record<View, number>>;

/**
 * 「オーダー」のうち、自分が処理するものの件数。処理すると減り、見ただけでは減らない。
 * ほかの職種の分は数えない。すべてを数えると、いつも大きな数になって、だれも見なくなる
 */
export function useWorkCounts(today: string): { role: Role | undefined; counts: WorkCounts } {
  const me = useMe();
  const role = roleOf(me?.staff.occupation);
  const isDoctor = role === "医師";
  const kinds = role && ACCEPTED_KINDS[role];
  const usesHints = useHintsStarted(today);

  const orders = useData(
    WORK_COUNTS,
    {
      statuses: isDoctor ? ["未承認", "取消未承認"] : ["未受諾", "取消済"],
      kinds: kinds ?? null,
      doctorId: isDoctor ? me!.staff.id : null,
      isDoctor,
    },
    { enabled: isDoctor || kinds !== undefined, pollSeconds: 30 },
  ).data;
  const hints = useOpenHints(usesHints && (isDoctor || role === "看護師" || role === "療法士")).data;
  const inquiries = useOpenInquiries(usesHints && (isDoctor || role === "医療事務")).data;

  const statuses = (orders?.orderRequests ?? []).map(({ request }) => request.order.status);
  const countOf = (status: (typeof statuses)[number]) => statuses.filter((one) => one === status).length;
  // 医師は自分が聞かれたもの、医事課は返事のあったもの（UC-092）
  const asked = (inquiries?.calculationInquiries ?? []).filter(({ inquiry }) =>
    isDoctor ? inquiry.status === "返事待ち" && inquiry.doctorId === me!.staff.id : inquiry.status === "返事あり",
  );
  const checks = (hints?.openCalculationHints.length ?? 0) + asked.length;

  return {
    role,
    counts: isDoctor
      ? {
          承認待ち:
            statuses.length +
            // 内容がどちらも空なら、変更がもう破棄されている（BR-275）
            (orders?.confirmationRequests ?? []).filter(
              (one) => one.currentContent !== null || one.diseaseName !== null,
            ).length,
          診断書の確定: orders?.accidentCertificatesToConfirm?.length ?? 0,
          算定の確認: checks,
        }
      : { 受諾待ち: countOf("未受諾"), 取消の確認: countOf("取消済"), 算定の確認: checks },
  };
}
