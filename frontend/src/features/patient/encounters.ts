import { graphql } from "@/gql";
import { useData } from "@/lib/query";

const ENCOUNTERS = graphql(`
  query Encounters($patientId: Long!, $today: Date!) {
    hospitalizations(patientId: $patientId) {
      hospitalization {
        id
        status
        admittedOn
        dischargedOn
      }
      doctor {
        id
      }
      ward {
        name
      }
    }
    sessions(on: $today, patientId: $patientId) {
      session {
        id
        status
        doctorId
      }
    }
    patientSessions(patientId: $patientId, limit: 1) {
      sessions {
        session {
          id
        }
      }
    }
  }
`);

/** 患者の入院と、外来の受付 */
export function useEncounters(patientId: number, today: string) {
  const { data } = useData(ENCOUNTERS, { patientId, today });
  if (!data) return undefined;
  const stays = data.hospitalizations.filter(({ hospitalization }) => hospitalization.status !== "入院予定");
  return {
    stays,
    activeStay: stays.find(({ hospitalization }) => hospitalization.status !== "退院済"),
    /** 今日の受付 */
    sessions: data.sessions.map(({ session }) => session),
    /** いちばん新しい受付の番号。外来に来たことがなければ空 */
    latestSessionId: data.patientSessions.sessions[0]?.session.id,
  };
}
