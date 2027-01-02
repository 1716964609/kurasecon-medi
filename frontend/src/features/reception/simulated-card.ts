import { graphql } from "@/gql";
import type { CardOwnerQuery, QualificationInput } from "@/gql/graphql";

/** カードリーダーの代わりに置く、架空のカード（C-003） */
export const CARD_KINDS = ["登録どおり", "負担割合が違う", "資格を失っている", "登録のない人"] as const;
export type CardKind = (typeof CARD_KINDS)[number];

export const CARD_OWNER = graphql(`
  query CardOwner($patientId: Long!) {
    patient(id: $patientId) {
      patient {
        patientNumber
        name
        kana
        birthDate
        sex
      }
    }
    patientInsurances(patientId: $patientId) {
      current {
        burdenRate
        insurance {
          insuranceSystem
          insurerNumber
          symbol
          number
          relationship
          validFrom
          validTo
        }
      }
    }
  }
`);

const STRANGER: QualificationInput = {
  name: "架空 ひなた",
  kana: "カクウ ヒナタ",
  birthDate: "1988-08-20",
  sex: "男",
  insuranceSystem: "協会",
  insurerNumber: "99999997",
  symbol: "架空",
  number: "8820",
  relationship: "本人",
  burdenRate: 3,
  validFrom: "2026-04-01",
};

/** 保険をまだ登録していない患者には、見本の保険を付ける */
export function cardOf(kind: CardKind, owner: CardOwnerQuery | undefined, today: string): QualificationInput | null {
  if (kind === "登録のない人") return STRANGER;
  if (!owner?.patient.patient.birthDate) return null;
  const { patient } = owner.patient;
  const current = owner.patientInsurances.current;
  const card: QualificationInput = {
    ...STRANGER,
    // 保険の番号は人ごとに違うので、患者番号から作る
    number: patient.patientNumber,
    ...current?.insurance,
    ...(current && { burdenRate: current.burdenRate }),
    patientNumber: patient.patientNumber,
    name: patient.name,
    kana: patient.kana,
    birthDate: patient.birthDate!,
    sex: patient.sex,
  };
  switch (kind) {
    case "登録どおり":
      return card;
    case "負担割合が違う":
      return { ...card, burdenRate: card.burdenRate === 3 ? 2 : 3, validFrom: today, validTo: null };
    case "資格を失っている":
      return { ...card, isValid: false };
  }
}
