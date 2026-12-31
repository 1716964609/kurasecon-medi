import { callBackend, readSession } from "@/bff/backend";
import { refuseCrossSite, respond } from "@/bff/respond";
import type { Session } from "@/bff/session";
import { graphql } from "@/gql";
import type { LoginMutation } from "@/gql/graphql";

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

const LOGOUT = graphql(`
  mutation Logout($refreshToken: String!) {
    logout(refreshToken: $refreshToken)
  }
`);

/** UC-003 の手順 1、2：ログインする。所属が一つなら、その医療機関を選んだことにする */
export async function POST(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const { email, password, otp } = await request.json();
  const { data, errors } = await callBackend<LoginMutation>(
    { query: LOGIN.toString(), variables: { email, password, otp } },
    null,
  );
  if (!data?.login) return respond({ errors });

  const { accessToken, refreshToken, medicalInstitutions: institutions } = data.login;
  const session: Session = {
    accessToken,
    refreshToken,
    institutions,
    ...(institutions.length === 1 && { institutionId: institutions[0].id }),
  };
  return respond({ data: { needsInstitution: session.institutionId === undefined } }, session);
}

/** UC-003 の手順 3：医療機関を選ぶ */
export async function PUT(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const { institutionId } = await request.json();
  const session = await readSession();
  if (!session) {
    return respond({ errors: [{ message: "ログインが必要です", extensions: { code: "UNAUTHENTICATED" } }] });
  }
  if (!session.institutions.some((institution) => institution.id === institutionId)) {
    return respond({
      errors: [{ message: "この医療機関には所属していません", extensions: { code: "FORBIDDEN" } }],
    });
  }
  return respond({ data: { needsInstitution: false } }, { ...session, institutionId });
}

/** ログアウトする（UC-003 の A5）。バックエンドにつながらなくても、この端末の cookie は消す */
export async function DELETE(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const session = await readSession();
  if (session) {
    await callBackend({ query: LOGOUT.toString(), variables: { refreshToken: session.refreshToken } }, null);
  }
  return respond({ data: {} }, null);
}
