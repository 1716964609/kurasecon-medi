import { callAsStaff } from "@/bff/backend";
import { demoStaffOf } from "@/bff/demo-staff";
import { askHome } from "@/bff/home";
import { NO_STORE, refuseCrossSite, respond } from "@/bff/respond";
import { graphql } from "@/gql";

const VERIFY_DEMO_PERFORMER = graphql(`
  mutation VerifyDemoPerformer($password: String!) {
    verifyPerformer(password: $password)
  }
`);

/** ログイン中の人が、準備した職員かもしれないとき、そのパスワード。同じ職種の、ほかの職員なら、バックエンドが断る */
async function demoPassword() {
  const { result } = await askHome();
  return (await demoStaffOf(result.data?.home.staff.occupation))?.password;
}

/** 注射の実施で、パスワードを入れずに確かめられる職員か */
export async function GET() {
  return Response.json({ isDemo: (await demoPassword()) !== undefined }, { headers: NO_STORE });
}

/** 準備した職員のパスワードは画面に出していないので、代わりに確かめる（UC-049 の手順 2） */
export async function POST(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const password = await demoPassword();
  if (password === undefined) {
    return respond({ errors: [{ message: "パスワードを入れて確かめてください", extensions: { code: "FORBIDDEN" } }] });
  }
  const { result, session } = await callAsStaff({ query: VERIFY_DEMO_PERFORMER.toString(), variables: { password } });
  return respond(result, session);
}
