import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import { formatYen } from "@/lib/money";
import { useData } from "@/lib/query";

const ROOM_CONSENTS = graphql(`
  query RoomConsents($patientId: Long!) {
    uninsuredConsents(patientId: $patientId) {
      state
      consent {
        roomId
      }
    }
  }
`);

/** 差額のある病室では、同意が要ることを知らせる（UC-057） */
export function RoomChargeNote({
  room,
  patientId,
}: {
  room: { id: number; roomCharge: string | null } | undefined;
  patientId: number | undefined;
}) {
  const charge = Number(room?.roomCharge ?? 0);
  const { data } = useData(ROOM_CONSENTS, { patientId: patientId ?? 0 }, { enabled: charge > 0 && !!patientId });
  if (!room || charge === 0) return null;
  const hasConsent = data?.uninsuredConsents.some(
    ({ state, consent }) => state === "同意済" && consent.roomId === room.id,
  );
  return (
    <Notice tone={hasConsent ? "info" : "pending"}>
      1 日 {formatYen(charge)}（税抜）の差額があります。
      {hasConsent ? "同意書はあります。" : "同意書がないと請求できません。患者の「会計」で同意を登録してください。"}
    </Notice>
  );
}
