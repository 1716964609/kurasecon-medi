import "server-only";
import { graphql } from "@/gql";
import type { LoginMutation } from "@/gql/graphql";
import type { LoginInput } from "@/lib/api";
import { callBackend, type GraphQLResult } from "./backend";
import type { Session } from "./session";

const LOGIN = graphql(`
  mutation Login($email: String!, $password: String!, $otp: String!) {
    login(email: $email, password: $password, otp: $otp) {
      accessToken
      refreshToken
      medicalInstitutions {
        id
        name
      }
    }
  }
`);

/** バックエンドで本人を確かめる。所属が一つなら、その医療機関を選んだことにする */
export async function openSession({ email, password, otp }: LoginInput): Promise<Session | GraphQLResult<never>> {
  const { data, errors } = await callBackend<LoginMutation>(
    { query: LOGIN.toString(), variables: { email, password, otp } },
    null,
  );
  if (!data?.login) return { errors };

  const { accessToken, refreshToken, medicalInstitutions: institutions } = data.login;
  return {
    accessToken,
    refreshToken,
    institutions,
    ...(institutions.length === 1 && { institutionId: institutions[0].id }),
  };
}
