import { callBackend, readSession } from "@/bff/backend";
import { openSession } from "@/bff/login";
import { refuseCrossSite, respond } from "@/bff/respond";
import { giveVisitorId } from "@/bff/visitor";
import { graphql } from "@/gql";

const LOGOUT = graphql(`
  mutation Logout($refreshToken: String!) {
    logout(refreshToken: $refreshToken)
  }
`);

/** UC-003 の手順 1、2：ログインする */
export async function POST(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const session = await openSession(await request.json());
  if (!("accessToken" in session)) return respond(session);
  return giveVisitorId(respond({ data: { needsInstitution: session.institutionId === undefined } }, session));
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
